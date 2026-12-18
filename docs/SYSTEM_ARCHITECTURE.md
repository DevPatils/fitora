# Fitora — System Architecture

## Architecture status
Approved direction as of 2026-12-18 (see DECISIONS.md for per-ADR status). Validate current package versions, Expo SDK compatibility, Android API/target requirements, and library maintenance before implementation. Record changes in an Architecture Decision Record (ADR).

## V1 high-level components
1. React Native + TypeScript app: screens, navigation, settings, presentation, app orchestration.
2. Kotlin Android tracking module: foreground service, fused location integration, session state machine, native persistence boundary, audio integration where needed.
3. Local database: Kotlin-owned SQLite (ADR-004) — runs, samples, splits, coaching events, active-session recovery row, sync outbox. JS reads via the native module; it never writes run data.
4. Coaching engine and voice: deterministic Kotlin policy inside the service, speaking through Android TextToSpeech with audio focus (ADR-007), so it works with the screen locked and JS suspended.
6. Cloud: Supabase Auth + Postgres with RLS, reached only from the JS layer via the outbox sync worker (ADR-008/010).
5. Optional map renderer: selected after checking licensing, offline behavior, cost, and Expo/native compatibility.

## Native ownership
Kotlin owns:
- Android foreground service lifecycle.
- Location subscription and permission interaction.
- Session state transitions that must survive JS suspension.
- Persistence/recovery for active tracking if required by the selected design.
- Native events and commands exposed through a typed module contract.

React Native owns:
- UI and navigation.
- User settings and presentation state.
- Starting/pausing/resuming/finishing through explicit native commands.
- Observing native session snapshots/events.
- History and summary presentation.

Never depend on a React Native timer or JS process to maintain GPS tracking.

## Session state machine
`idle → starting → running ↔ paused → finishing → completed`
Include explicit `recovering`, `permission_blocked`, and `tracking_degraded` states where useful. Define legal transitions and idempotency. Finishing must be safe if called twice.

## Location processing
- Keep raw timestamp, latitude, longitude, horizontal accuracy, and provider metadata where available.
- Reject impossible coordinates, stale samples, and unacceptable accuracy.
- Use elapsed monotonic time for intervals where possible; handle wall-clock changes.
- Calculate segment distance with a geodesic method and document filtering thresholds.
- Avoid reporting instant pace from tiny/noisy intervals; use a rolling window and expose unavailable/low-confidence states.
- Kilometer splits must be stable and emitted exactly once.
- Preserve raw samples or enough provenance to recompute summaries when algorithms change.

## Coaching architecture
Inputs: smoothed pace, pace trend, distance/time, GPS accuracy/confidence, runner-specific baseline, user preferences, and optional verified sensor data.
Policy: deterministic, local, explainable, cooldown-aware.
Output: structured coaching event with reason, confidence, priority, expiry, and message key.
Suppress when GPS is poor/stale, samples are insufficient, runner is paused, cooldown active, or the event is low confidence.
Do not infer physiological fatigue from GPS pace alone.

## Cloud backend — Supabase (ADR-008, ADR-010)
```
 Kotlin service ──(same txn)──> local SQLite: runs/samples/splits/events + sync_outbox
                                         │  (native module queries, JS foreground only)
 RN app: SyncWorker (online + signed in) ┴──> supabase-js ──HTTPS──> Supabase Postgres (RLS) / Auth
```
- Supabase provides Auth, profiles, preferences, and a replica of completed activities (summary, splits, optional route).
- The tracking path (location callback → filter → state machine → persistence → coaching/voice) never performs network I/O and never waits for auth.
- The JS `SyncWorker` runs when the app is foregrounded, online, and signed in; it drains `sync_outbox` in order, uses idempotent upserts keyed by the device-generated run UUID, retries with exponential backoff, and parks permanent failures for the user to see.
- Conflict rules: completed activities are insert-once/immutable; delete tombstones win; preferences are last-writer-wins by `updated_at`.
- Schema lives in `supabase/migrations`; RLS is tested with pgTAP in `supabase/tests`.
Never send precise route history to an LLM unless a future feature has an explicit user benefit, consent, and minimization strategy.

## AI/ML (later phase)
- Python for offline analysis, feature engineering, model experiments, and evaluation.
- Start with transparent statistics and rule-based personalization.
- Add an ML model only when a measurable task and sufficient data exist.
- Evaluate false intervention rate, missed useful interventions, precision/recall where applicable, latency, battery impact, and user feedback.
- LLM post-run summaries must consume structured facts and return schema-validated output. Validate every numeric claim against source data.

## Observability
Track technical events such as session start/stop, location quality transitions, service restarts, dropped samples, coaching decisions/suppressions, and persistence errors. Minimize personal data. Do not log exact coordinates by default.

## Security and privacy
See `SECURITY_AND_PRIVACY.md`. Secrets stay out of source control. Minimize permissions and collected data.

## Code layout
```
src/app/                 Expo Router routes (thin: compose features)
src/features/<feature>/  screens' building blocks, hooks, feature state
src/design/              tokens, typography, primitives
src/services/tracking/   typed facade over the native module (+ dev fixture adapter)
src/services/cloud/      Supabase client, auth, sync worker (no tracking-path imports)
src/lib/                 pure helpers (formatting, logging, errors)
modules/fitora-tracking/ Kotlin module: service, state machine, location math, db, coaching, voice
supabase/                migrations, pgTAP tests, config
```

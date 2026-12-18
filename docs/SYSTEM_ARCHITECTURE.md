# Fitora — System Architecture

## Architecture status
This is the proposed target architecture. Validate current package versions, Expo SDK compatibility, Android API/target requirements, and library maintenance before implementation. Record changes in an Architecture Decision Record (ADR).

## V1 high-level components
1. React Native + TypeScript app: screens, navigation, settings, presentation, app orchestration.
2. Kotlin Android tracking module: foreground service, fused location integration, session state machine, native persistence boundary, audio integration where needed.
3. Local database: SQLite-backed run/session data. Decide whether persistence is owned by native Kotlin or shared through a supported SQLite library; do not create two competing sources of truth.
4. Coaching engine: deterministic local policy consuming validated, timestamped signals.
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

## Backend (later phase)
Only add when accounts/cloud sync or server-side reporting is scheduled.
Recommended candidate: FastAPI + PostgreSQL. Define API contracts, auth, data ownership, migrations, deletion, rate limits, and privacy before implementation. Backend is not required for offline V1.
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

# Fitora — Roadmap

Status values: `not_started`, `in_progress`, `blocked`, `verified_done`. Do not mark done without evidence. Milestones M1–M8 follow the owner's 2026-12-18 brief; earlier phase numbers map as noted.

## Phase 0 — Product and technical foundation
- [x] verified_done — Validate requirements, list PRD/design gaps (`PHASE0_PLAN.md`, 2026-12-18).
- [x] verified_done — 0.2 Environment: repo at `C:\dev\fitora`, JDK 17, JAVA_HOME/ANDROID_HOME, cmdline-tools (evidence in CURRENT_STATUS).
- [x] verified_done — 0.4 Scratch SDK 58 compatibility spike (C:\dev\fitora-spike: debug APK built; versions in ADR-001 addendum; Room 3/KSP in ADR-004 addendum).
- [ ] in_progress — ADRs 001–010 recorded; owner approval status per ADR in DECISIONS.md (all FLAG addenda approved 2026-12-18; parent ADRs 003/005/006/010 still "proposed").

## M1 — Application foundation (was Phase 1 shell)
- [x] verified_done — Expo SDK 58 app (npm, TS strict, Expo Router, Zustand), feature folders, scripts. Evidence: `npm run typecheck`, `npm run lint`, `npm test` green 2026-12-18.
- [x] verified_done — Error handling (`AppError` + runner-facing copy) and redacting logger with tests; `.env.example` with placeholders only.
- [x] verified_done — `modules/fitora-tracking` typed facade (TS) + Kotlin module; contract test compares Kotlin wire values with the TS types; demo fallback when native is absent.

## M2 — Design system and UI
- [x] verified_done — Tokens with tested contrast (all text pairs ≥ 4.5:1), Barlow type scale, primitives.
- [ ] in_progress — Home, Active Run, Run Summary, History, Settings implemented with loading/empty/error/permission states and render tests on demo data. **Seen and driven on the emulator** (2026-12-18, phone size, real native data); bright-light and device visual review pending.
- [ ] in_progress — Accessibility: labels/roles and hold-to-finish screen-reader fallback in code; TalkBack and large-text checks on device pending. Placeholder brand icons still to replace.

## M3 — Native tracking foundation (was Phase 2)
- [ ] in_progress — FGS (`location` type), permission flow, explicit state machine, filtering (v2: re-anchoring, stale pace), distance, pace window, splits, GPS quality hysteresis: implemented; JVM tests green. **Emulator (not device):** scripted runs track distance/pace/splits with the screen locked; pause excludes distance; GPS off → degraded → recovers; permission revoke → `recovering` → Resume re-asks permission.
- [ ] in_progress — Lifecycle/recovery: checkpointing, restore, sticky-restart policy implemented and JVM-tested. **Emulator:** `am crash` mid-run → sticky restart → auto-resume with notice; force-stop → run recoverable from the app.
- [ ] blocked — Dev build on Galaxy A27; locked-screen ≥ 30 min, process death, permission revoke, GPS off, battery saver (physical). Needs the device connected with USB debugging.

## M4 — Local database
- [x] verified_done — Room 3 chosen by spike; compiles with KSP 2.2.10-2.0.2 in the real repo.
- [ ] in_progress — Schema v1 (runs, samples, splits, coaching events, active_session, sync_outbox, preferences) with transactional writes; **12 instrumented Room tests pass on the emulator**; DB contents checked after emulator runs/deletes. Missing: migration test (no v2 yet), crash-inside-transaction test, device run.

## M5 — Voice and coaching foundation (was Phase 3)
- [ ] in_progress — Deterministic policy (milestones, pace drift, GPS notices) with reason codes, confidence, cooldowns, caps and suppression: implemented + JVM-tested. Kotlin TTS with transient duck-able audio focus implemented. **Emulator:** the 1 km split and GPS notices were spoken with the screen locked (audio focus granted). Music ducking, call interruption and headphones untested (device).

## M6 — Supabase preparation (was Phase 5, now approved)
- [ ] in_progress — Migration `20261218000000_initial_schema.sql` + pgTAP `rls.test.sql` written; **not executed** (owner decision 2026-12-18: no Docker for now).
- [ ] blocked — Auth integration (Supabase Auth confirmed), profile, preferences sync: on hold until the owner says to start; needs project URL + publishable key (owner provides at the end) and the session-storage decision (ADR-008).
- [ ] in_progress — Native outbox + JS sync worker (backoff, classification, payload validation, single-flight) implemented and unit-tested with a fake transport; supabase-js transport not built.
- [ ] blocked — Owner provides project URL + publishable key for remote testing.

## M7 — Product hardening (was Phase 4)
- [ ] Route/charts, deletion and privacy controls, battery profiling, device matrix, crash diagnostics.

## M8 — AI personalization (was Phase 6) and Release (Phase 7)
- [ ] Baselines and replay/evaluation pipeline; optional grounded post-run LLM summary.
- [ ] Play policy (FGS declaration video, data safety), signing, closed testing.

# Fitora — Roadmap

Status values: `not_started`, `in_progress`, `blocked`, `verified_done`. Do not mark done without evidence.

## Phase 0 — Product and technical foundation
- [ ] Validate product requirements and non-goals.
- [ ] Inspect current Expo/RN/Kotlin compatibility and choose SDK/toolchain.
- [ ] Create ADR for Expo/native module and local persistence choice.
- [ ] Establish design tokens and reference board.
- [ ] Create repository, lint/typecheck/test conventions.

Exit gate: product, architecture, toolchain, and design decisions documented.

## Phase 1 — UI foundation
- [ ] Navigation shell and theme tokens.
- [ ] Home screen and first-run/permission states.
- [ ] Active run screen with realistic states.
- [ ] Run summary and history.
- [ ] Settings and accessibility pass.

Exit gate: screens are coherent, interactive, responsive, and reviewed against design system; mock data clearly isolated.

## Phase 2 — Tracking proof of concept
- [ ] Expo development build works on physical Android device.
- [ ] Kotlin module skeleton and typed bridge.
- [ ] Foreground location service.
- [ ] Start/pause/resume/finish state machine.
- [ ] Distance/time/pace calculations and quality state.
- [ ] Persistence and recovery.
- [ ] Locked-screen and background tests.

Exit gate: real device tracking is reliable enough for controlled field testing.

## Phase 3 — Voice and deterministic coaching
- [ ] Audio/TTS behavior and preferences.
- [ ] Exactly-once kilometer milestones.
- [ ] Pace trend features and confidence.
- [ ] Adaptive intervention policy and cooldown.
- [ ] Suppression tests and replay harness.

Exit gate: coaching is useful, restrained, explainable, and does not rely on cloud/LLM.

## Phase 4 — Product hardening
- [ ] History, splits, route, charts.
- [ ] Data deletion and privacy controls.
- [ ] Battery/performance profiling.
- [ ] Device matrix and field testing.
- [ ] Crash diagnostics with data minimization.

## Phase 5 — Backend (only when justified)
- [ ] Define account and sync requirements.
- [ ] API and database ADR.
- [ ] Auth, migrations, sync, conflict handling.
- [ ] Export/deletion and privacy review.

## Phase 6 — AI personalization
- [ ] Runner baseline and trend model.
- [ ] Dataset/replay/evaluation pipeline.
- [ ] Evaluate interventions and personalization.
- [ ] Optional post-run structured LLM explanation.
- [ ] Validate every generated claim against source metrics.

## Phase 7 — Release
- [ ] Play policy and permission review.
- [ ] Release signing and build pipeline.
- [ ] Store listing, privacy disclosures, support.
- [ ] Closed testing and crash/quality gate.

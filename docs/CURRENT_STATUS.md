# Fitora — Current Status

Last updated: initial workflow package

## Current product decisions
- Product: smartphone-first intelligent running companion.
- Initial platform: Android.
- Mobile UI: React Native + TypeScript.
- Native tracking: Kotlin foreground service and native module bridge.
- Development: Expo development build/prebuild; not Expo Go.
- IDE: VS Code primary; Android Studio installed for SDK, emulator, Logcat, and native debugging.
- V1: offline-first; backend is not required for initial tracking.
- Coaching: hybrid milestones + selective deterministic adaptive interventions.
- LLM: not in live run loop; optional grounded post-run explanations later.
- Design: editorial athletic identity; forest/chalk/citron initial palette proposal.

## Implemented
- [ ] Application codebase (not yet verified)
- [ ] Native tracking module (not yet implemented)
- [ ] GPS foreground service (not yet implemented)
- [ ] UI screens (not yet implemented)
- [ ] Local persistence (not yet implemented)
- [ ] Coaching engine (not yet implemented)
- [ ] Backend (intentionally deferred)

## Next recommended task
Perform Phase 0 validation. Inspect the repository and installed toolchain, verify current Expo SDK / React Native / Kotlin / Android requirements from official documentation, and write ADRs before scaffolding the application.

## Session notes
This file is the continuity source. Update it after every meaningful implementation session with actual evidence, commands, test results, blockers, and the next exact task.

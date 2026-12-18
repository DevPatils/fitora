# Frontend Rules
- Read `docs/DESIGN_SYSTEM.md` and `docs/PRD.md`.
- TypeScript strictness; avoid `any` unless justified and isolated.
- Separate screen composition, reusable components, state, and services.
- Model loading, empty, error, offline, permission, active, paused, and completed states.
- Keep active-run screen glanceable and touch-safe.
- Do not put tracking lifecycle logic in React component timers.
- Use realistic fixture data only in development/test paths; never disguise mocks as live tracking.
- Add accessibility labels and test large text.

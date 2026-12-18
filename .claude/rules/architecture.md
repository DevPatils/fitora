# Architecture Rules
- Read `docs/SYSTEM_ARCHITECTURE.md` and `docs/DECISIONS.md` before architecture changes.
- Kotlin owns long-running Android tracking lifecycle; JS is not a background-service substitute.
- Keep native module contracts typed, versioned, and tested.
- One source of truth for active session and persistence.
- Offline-first V1; no backend dependency unless roadmap says so.
- Record consequential changes as ADRs.

# Architecture Rules
- Read `docs/SYSTEM_ARCHITECTURE.md` and `docs/DECISIONS.md` before architecture changes.
- Kotlin owns long-running Android tracking lifecycle, active-run persistence, recovery, locked-screen voice and live coaching; JS is not a background-service substitute.
- Keep native module contracts typed, versioned (`contractVersion`), and tested on both sides.
- One source of truth: the Kotlin-owned local SQLite database for runs/samples/splits/coaching events/outbox. Supabase is a replica of completed data, never the authority for an active run.
- Offline-first: no feature on the run path may require network or an account.
- Sync (ADR-010): Kotlin writes an outbox row in the same transaction that completes/deletes a run; the JS sync worker drains the outbox only when signed in, online, and not tracking-critical; writes are idempotent with exponential backoff and documented conflict rules.
- Never perform network I/O inside the location callback, state machine, or coaching loop.
- Record consequential changes as ADRs; flag material changes for owner approval.

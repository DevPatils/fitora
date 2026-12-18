---
name: plan-feature
description: Plan a Fitora feature before implementation.
---

Read CLAUDE.md, CURRENT_STATUS.md, SESSION_HANDOFF.md and the relevant product/architecture/design docs and rules. Inspect the codebase and git status. Convert the request into:
- user problem and intended behavior
- scope and non-goals
- affected layers/files (screens `src/app`, features `src/features`, services, Kotlin module, `supabase/`)
- data contracts: native module (`contractVersion`), local SQLite schema/migration, Supabase schema/migration + RLS, sync outbox entity/operation
- offline and signed-out behavior (must work with no network/account unless explicitly cloud-only)
- sync behavior: idempotency key, retry/backoff, conflict rule, partial failure
- security/privacy: RLS policies, keys used, what route data leaves the device and when
- UI states and accessibility (loading, empty, error, offline, permission, signed-out)
- edge cases and failure modes (process death, GPS loss, duplicate events)
- acceptance criteria and test plan (unit, integration, pgTAP RLS, native JVM, physical device)
- risks/dependencies
Do not implement unless the user explicitly asks or the workflow invokes build-feature next. Ask only essential clarifying questions; otherwise state assumptions.

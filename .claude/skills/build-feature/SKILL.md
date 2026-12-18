---
name: build-feature
description: Implement a planned Fitora feature end-to-end.
---

Read CLAUDE.md, the relevant plan, PRD, architecture, design system, and rules. Inspect existing code and git status. Implement a vertical slice across UI, state, native/local persistence, and (when in scope) Supabase schema + sync. Rules:
- Local-first: the feature works offline and signed-out unless it is explicitly cloud-only.
- Kotlin owns tracking, active-run persistence, recovery, voice; never add network I/O to the tracking path.
- Cloud writes go through the outbox + sync worker with idempotent keys; new tables get migrations, RLS, and pgTAP tests.
- Never commit credentials; only publishable keys via `EXPO_PUBLIC_*` placeholders.
- Do not fabricate backend or sensor data; label fixtures as fixtures.
Add/update tests. Run `npm run typecheck`, `npm run lint`, `npm test`, Kotlin unit tests, and `supabase test db` when the CLI/Docker is available. Review your diff for scope creep and regressions. Update CURRENT_STATUS.md, ROADMAP.md, and SESSION_HANDOFF.md. Report exact commands/results and any device or cloud tests not performed.

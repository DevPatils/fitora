---
name: plan-feature
description: Plan a Fitora feature before implementation.
---

Read CLAUDE.md and relevant product/architecture/design docs. Inspect the codebase and current status. Convert the request into:
- user problem and intended behavior
- scope and non-goals
- affected layers/files
- data/API/native contracts
- UI states and accessibility
- edge cases and failure modes
- acceptance criteria
- test plan
- risks/dependencies
Do not implement unless the user explicitly asks or the workflow invokes build-feature next. Ask only essential clarifying questions; otherwise state assumptions.

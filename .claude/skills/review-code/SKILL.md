---
name: review-code
description: Review Fitora changes for correctness and maintainability.
---

Inspect git diff and relevant surrounding code. Review correctness, lifecycle, concurrency, state transitions, data integrity, migrations, security/privacy (keys, RLS, logging of tokens/coordinates), sync idempotency and retry behaviour, offline behaviour, accessibility, design-token consistency, performance/battery, error handling, and tests. Flag any network call reachable from the tracking path, any table without RLS, any secret in client code, and any second source of truth for run data. Prioritize findings by severity and cite exact files/lines. Do not make broad refactors during review unless asked. If fixes are requested, implement only scoped fixes and run tests.

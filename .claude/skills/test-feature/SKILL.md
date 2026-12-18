---
name: test-feature
description: Verify a Fitora feature against acceptance criteria.
---

Read acceptance criteria and inspect implementation. Create a test matrix covering happy path, edge cases, failure states, lifecycle, and regression. Include where relevant: offline operation, GPS interruption, screen lock, pause/resume, session recovery, duplicate split prevention, poor-GPS suppression, voice interruption, sync retries/backoff, duplicate upload idempotency, sign-out with pending outbox, and RLS user isolation (pgTAP, two users). Run existing tests and add missing ones. For Android lifecycle/GPS behaviour, distinguish JVM tests, emulator checks, and physical-device validation (Samsung Galaxy A27, Android 16). For Supabase, distinguish local CLI tests from untested remote behaviour. Never weaken tests to get a pass. Report pass/fail/not-run with command output summaries and update docs.

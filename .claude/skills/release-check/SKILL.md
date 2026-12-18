---
name: release-check
description: Assess whether Fitora is ready for a release.
---

Read roadmap, PRD, security/privacy, testing strategy, and current status. Inspect Git status, build configuration, dependency versions, permissions and Play FGS declaration needs, secrets handling (no secret/service-role key in the bundle; `.env` ignored), local migrations, Supabase migrations applied and RLS tests passing, crash reporting, and release configuration. Run available lint/typecheck/unit/integration/build checks and `supabase test db`. Identify unverified physical-device scenarios, unverified remote-Supabase behaviour, and policy requirements (Play target API, FGS location video, privacy policy and data-safety form covering cloud route storage). Do not publish, sign with production secrets, push migrations, upload, or deploy without explicit approval. Produce a release checklist with blockers and evidence.

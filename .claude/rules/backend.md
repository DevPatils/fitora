# Backend Rules
- Backend is deferred until cloud accounts/sync/reporting is approved in the roadmap.
- Candidate stack: FastAPI + PostgreSQL, subject to ADR and current compatibility review.
- Define auth, authorization, validation, migrations, idempotency, rate limits, deletion, and privacy before exposing endpoints.
- Never log secrets or precise route data by default.

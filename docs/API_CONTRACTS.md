# Fitora — API and Native Contracts

## V1
There is no required remote backend API in V1. The mobile app communicates with the Kotlin tracking module through a typed native module interface.

## Native module command contract (design target)
- `getSessionSnapshot()`: returns current state, active run id, elapsed time, distance, pace, GPS quality, and last update timestamp.
- `startRun(options)`: requests a new session; idempotency and permission outcomes are explicit.
- `pauseRun()`: pauses tracking and metrics accumulation.
- `resumeRun()`: resumes an existing paused session.
- `finishRun()`: finalizes and persists the session; safe to retry.
- `recoverSession()`: reconciles persisted state after process recreation.
- Events: `sessionStateChanged`, `locationQualityChanged`, `metricsUpdated`, `splitCompleted`, `trackingError`.

Every event should include a timestamp and session identifier. Define TypeScript and Kotlin types from a shared contract or keep matching definitions with contract tests. Do not silently change event names or field semantics.

## Error model
Use stable error codes, not only human-readable strings. Distinguish permission denied, location disabled, provider unavailable, foreground-service failure, persistence failure, invalid state transition, and recoverable interruption.

## Future backend
When introduced, document:
- Authentication and token lifecycle.
- Versioned endpoints and request/response schemas.
- Ownership and authorization checks.
- Idempotency for sync writes.
- Pagination and conflict handling.
- Deletion/export behavior.
- Rate limits and privacy minimization.

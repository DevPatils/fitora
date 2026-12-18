# Sync and Cloud Data Rules
- Sync is opt-in per signed-in user and must never block, slow, or alter tracking.
- The outbox is durable (local SQLite), ordered per entity, and survives process death. Each item has: id, entity type, entity id, operation, payload version, attempt count, next attempt time, last error code.
- Backoff: exponential with jitter and a cap; permanent errors (validation, 4xx auth/RLS) are parked and surfaced, not retried forever.
- Idempotency: the client-generated run UUID is the server primary key; re-uploading the same run must be a no-op.
- Conflicts: completed runs are immutable (insert-once); deletes are tombstones that win; preferences use last-writer-wins on `updated_at`. Document any new rule before implementing it.
- Test: offline queueing, retry/backoff timing, duplicate upload, partial failure (run uploaded, splits failed), sign-out with pending items, and RLS isolation between two users.

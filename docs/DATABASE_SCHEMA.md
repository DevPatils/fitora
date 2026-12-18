# Fitora — Data Model (local + cloud)

Two stores, one authority:
- **Local SQLite (Kotlin-owned, authoritative)** — every run, sample, split, coaching event, recovery record and sync outbox item. Written only by the Kotlin module. JS reads through the native module (ADR-004).
- **Supabase PostgreSQL (replica)** — completed runs of signed-in users who enabled sync, plus profile and preferences (ADR-008). Never authoritative for an active run.

Units: distances in metres (REAL), durations in ms (INTEGER), pace in seconds per km (REAL, null when not meaningful), timestamps as epoch ms UTC locally / `timestamptz` in Postgres. Monotonic intervals use `SystemClock.elapsedRealtime*`.

## Local schema (schemaVersion 1)
### runs
| column | type | notes |
|---|---|---|
| id | TEXT PK | UUID v4 generated on device; also the cloud primary key (idempotency) |
| status | TEXT | `active` \| `paused` \| `completed` \| `interrupted` (see state mapping below) |
| started_at_ms | INTEGER | wall clock at start |
| ended_at_ms | INTEGER NULL | |
| distance_m | REAL | accepted distance only |
| moving_ms | INTEGER | time in running/degraded states |
| elapsed_ms | INTEGER | wall time start→end incl. pauses |
| avg_pace_s_per_km | REAL NULL | moving_ms/distance, null if distance < 100 m |
| split_unit_m | REAL | 1000 (metric) or 1609.344 (imperial) snapshot at start |
| units | TEXT | `metric` \| `imperial` snapshot |
| algorithm_version | INTEGER | version of filter/distance algorithm used (1 = initial; 2 = re-anchoring + stale current pace, 2026-12-18). Exposed as `RunSummary.algorithmVersion` and uploaded unchanged |
| low_quality | INTEGER | 1 if >25 % of moving time was degraded |
| sync_state | TEXT | `local_only` \| `queued` \| `synced` \| `needs_attention` (maintained in the same transactions as the outbox) |
| created_at_ms / updated_at_ms | INTEGER | |

Index (status, started_at_ms). Implemented in `data/Entities.kt` (Room 3); the run row is created when the service is foreground and tracking (not at `starting`), so a failed start leaves nothing behind.

### location_samples
id INTEGER PK autoincrement · run_id TEXT FK→runs ON DELETE CASCADE · ts_ms · elapsed_realtime_ms · lat · lng · accuracy_m NULL · altitude_m NULL · speed_mps NULL · accepted INTEGER · rejection_reason TEXT NULL (`invalid`,`low_accuracy`,`stale`,`implausible_speed`,`jitter`,`paused`). Index (run_id, id). Fixes received while paused are not stored.

### splits
run_id FK cascade · split_index (1-based) · distance_m · duration_ms · pace_s_per_km NULL · quality (`valid`,`partial`,`low_confidence`). PK (run_id, split_index) — the unique key is what makes split emission exactly-once.

### coaching_events
id TEXT PK · run_id FK cascade · ts_ms · at_moving_ms · type (`milestone`,`pace_drift`,`gps_degraded`,`gps_recovered`) · reason_code · confidence REAL · message_key · delivered INTEGER (handed to TTS with audio focus) · suppression_reason NULL. Unique (run_id, type, reason_code, at_moving_ms). Cooldowns are kept in `active_session`, not per event.

### active_session (single row, id = 1)
run_id · state · started_at_ms · units · voice/milestones/adaptive flags · moving_ms (at checkpoint) · checkpoint_elapsed_ms · checkpoint_wall_ms · boot_count NULL (`Settings.Global.BOOT_COUNT`) · distance_m · anchor lat/lng/elapsed/wall/accuracy/moving (last accepted fix) · last_split_index · last_split_boundary_moving_ms · split_degraded · degraded_ms · last_fix_elapsed_ms · last_accuracy_m · coaching state (last_milestone_moving_ms, last_drift_moving_ms, drift_count, last_gps_announce_moving_ms) · recovery_notice · updated_at_ms. Written in the same transaction as each batch of samples (≤ 10 fixes or ≤ 5 s), every state transition, split and coaching event; deleted in the transaction that completes or discards the run. This row is how recovery works: a new boot (boot count differs, or elapsed-realtime went backwards) never trusts the stored elapsed values.

### sync_outbox
id INTEGER PK · entity (`run`) · entity_id · op (`upsert`,`delete`) · payload_version · created_at_ms · attempts · next_attempt_at_ms · last_error NULL · state (`pending`,`parked`). Unique (entity, entity_id, op). Rows are inserted in the same transaction that completes or deletes a run, and only removed after the server confirms.

### preferences (single row, id = 1)
units · voice_enabled · milestones_enabled · adaptive_coaching_enabled · keep_screen_on · cloud_backup_enabled · cloud_route_sync_enabled · updated_at_ms. Defaults: metric, voice/milestones/adaptive on, keep-screen-on off, cloud backup and route sync **off**. Owned by Kotlin (ADR-004 addendum 2).

### Local data rules
- Foreign keys: Room 3.0.3 does **not** issue `PRAGMA foreign_keys = ON` (checked in the room3-runtime classes), so `FitoraDatabase` wraps the driver to enable it on every connection, and deletes also remove children explicitly. Room's default journal mode (AUTOMATIC) selects WAL on most devices. Sample writes are batched (≤ 5 s or 10 samples) inside one transaction with the `active_session` update.
- No destructive migration fallback: run history is user data. Schema v1 has no migrations yet; v2 must add a tested `Migration`.
- Deleting a run cascades to samples/splits/events and enqueues a `delete` outbox row if the run was ever uploaded or is pending upload.
- Migrations are versioned and tested (Room 3 `MigrationTestHelper` or hand-written SQL per ADR-004).

### State ↔ status mapping
`starting`/`running`/`tracking_degraded` → `active`; `paused` → `paused`; `finishing`/`completed` → `completed`; a session found at launch that cannot resume (reboot, permission revoked) → `interrupted` until the user finishes or discards it.

## Cloud schema (Supabase, migration `20261218000000_initial_schema.sql`)
- `public.profiles` — `id uuid PK = auth.users.id`, `display_name`, `units`, `created_at`, `updated_at`.
- `public.user_preferences` — `user_id PK`, `voice_enabled`, `milestones_enabled`, `adaptive_coaching_enabled`, `cloud_route_sync_enabled`, `updated_at` (last-writer-wins).
- `public.activities` — `id uuid PK` (device UUID), `user_id`, `started_at`, `ended_at`, `distance_m`, `moving_ms`, `elapsed_ms`, `avg_pace_s_per_km`, `units`, `split_unit_m`, `algorithm_version`, `low_quality`, `client_schema_version`, `created_at`. Insert-once; check constraints on non-negative values.
- `public.activity_splits` — PK (`activity_id`, `split_index`), `user_id`, metrics, `quality`.
- `public.activity_routes` — `activity_id PK`, `user_id`, `points jsonb` (downsampled `[lat,lng,t_offset_ms]`, ≤ 2 000 points), only written when `cloud_route_sync_enabled`.
- `public.deleted_activities` — per-user tombstones, PK (`user_id`, `activity_id`), so a re-upload after a delete is rejected (trigger `activities_reject_deleted`) and no account can block another's ids.
- `activity_splits`/`activity_routes` reference `activities (id, user_id)` with a composite FK so a child row's owner always equals its parent's. `activities` has no update grant/policy (immutable in V1).
- Functions: `delete_activity(uuid)` (security invoker, idempotent), `handle_new_user()` (security definer trigger creating profile + preferences rows, `search_path = ''`), `preferences_last_writer_wins()` (ignores updates with an older `updated_at`).
- Every table: RLS enabled, `to authenticated`, `(select auth.uid()) = user_id`, policy columns indexed, `anon` revoked. pgTAP tests in `supabase/tests/rls.test.sql` (18 assertions) — **written, not yet executed** (needs Supabase CLI + Docker).

# Fitora — Native and Cloud Contracts

## 1. Native tracking module `FitoraTracking` (contractVersion 1)
Source of truth for types: `modules/fitora-tracking/src/FitoraTracking.types.ts` (TS) mirrored by `com.fitora.tracking.contract` (Kotlin). A contract test on each side asserts the same field names and enum values; `ContractTest.moduleFunctionsMatch` also asserts that the Kotlin `AsyncFunction` names equal the methods declared on the TS module class (`FitoraTrackingModule.ts`). Any breaking change increments `contractVersion`; additive fields/functions keep it.

### Session states
Implemented as an explicit table in `core/SessionStateMachine.kt` (JVM-tested).
`idle` → `starting` → `running` ↔ `paused`; `running` ↔ `tracking_degraded` (automatic: 15 s of poor/no-fix GPS degrades, 10 s of fair-or-better recovers); `running|paused|tracking_degraded|recovering` → `finishing` → `completed`; `completed` → `starting` on the next start. `finishing` → `paused` if the final write fails (retryable).
`recovering` is entered when a process starts and `active_session` exists:
- same boot + permission + the system restarted the service + the run was moving → automatic resume (`recoveryNotice: 'recovered'`). A gap ≤ 3 min counts as moving and distance is bridged by a straight line from the last persisted fix (that split is marked `low_confidence`); a longer gap is treated as a pause.
- reboot (`reboot_gap`), permission revoked (`permission_lost`) or Android refusing a background FGS start → stays `recovering`, moving time frozen at the last checkpoint, an "Open Fitora to resume or finish" notification is shown. The runner resumes or finishes from the app.
- a checkpoint that was `paused` restores to `paused`.
Illegal commands reject with `INVALID_TRANSITION` and change nothing. Repeating a satisfied command (pause while paused, start while a run is active, finish while finishing/completed) is a no-op that returns the current result.

### Snapshot
```
contractVersion, state, runId|null, startedAtMs|null, movingMs, elapsedMs, distanceM,
currentPaceSecPerKm|null, averagePaceSecPerKm|null,
gpsQuality: 'unknown'|'searching'|'good'|'fair'|'poor'|'unavailable',
lastAccuracyM|null, lastFixAgeMs|null, splitsCompleted, lastSplit|null {index, durationMs, paceSecPerKm},
splitUnitM, recoveryNotice|null ('recovered'|'reboot_gap'|'permission_lost'), updatedAtMs
```

### Commands (all AsyncFunction, reject with stable codes)
| command | result | notes |
|---|---|---|
| `getSnapshot()` | Snapshot | cheap, safe any time |
| `getEnvironment()` | `{locationPermission, notificationPermission, locationServicesEnabled, playServicesAvailable}` | |
| `start(options)` | Snapshot (state `running`) | options: `units`, `voiceEnabled`, `milestonesEnabled`, `adaptiveCoachingEnabled`. Requires **precise** location (`PERMISSION_DENIED` otherwise) and location services on (`LOCATION_DISABLED`). Must be called while the app is visible; resolves after the FGS is foreground and location updates are requested (10 s timeout → `FGS_START_FAILED`). No-op if a run is already active. |
| `pause()` / `resume()` | Snapshot | idempotent in the target state. `resume()` from `recovering` (or a restored `paused` run with no service) starts the FGS again — app must be visible; JS requests location permission first (Active Run). A user resume starts a new segment: the gap is not moving time. |
| `finish()` | `{runId}` | one transaction: final buffered rows + final partial split (≥ 50 m) + totals + `active_session` cleared + upsert outbox row **only if cloud backup is on**. Then stops the service. |
| `discardActive()` | Snapshot | any active state except `finishing`; deletes the run and its rows |
| `listRuns({limit, beforeStartedAtMs?})` | RunSummary[] | completed runs, newest first, limit clamped 1–500. RunSummary: `id, status, startedAtMs, endedAtMs, distanceM, movingMs, elapsedMs, averagePaceSecPerKm, units, splitUnitM, algorithmVersion, lowQuality, syncState` (`algorithmVersion` added 2026-12-18, additive) |
| `getRun(id)` | RunDetail `{run, splits, route[], coachingEvents}` or null | route = accepted fixes, evenly strided to ≤ 600 points, `[lat, lng, msFromStart]` |
| `deleteRun(id)` / `deleteAllRuns()` | `{deleted}` | completed runs only; children deleted explicitly; a pending upsert is dropped; a cloud `delete` is queued if the run was ever queued/synced |
| `getPreferences()` | Preferences | defaults if never saved |
| `updatePreferences(partial)` | Preferences | partial patch; coaching toggles apply to the active run immediately; units apply to the next run. Turning `cloudBackupEnabled` on queues every local-only completed run. |
| `setKeepScreenOn(on)` | boolean | sets/clears `FLAG_KEEP_SCREEN_ON` on the current activity window; `false` if there is no activity. Display only — never affects tracking. Added 2026-12-18 (additive) |
| `getPendingSync(limit, nowMs)` | OutboxItem[] | due `pending` items (≤ 50), upserts include RunDetail with route ≤ 2 000 points |
| `completeSync(id)` / `failSync(id, errorCode, nextAttemptAtMs, park)` | void | `park` marks the run `needs_attention`; `errorCode` truncated to 64 chars |

Preferences are stored by Kotlin (table `preferences`) so the service can read them while JS is suspended — see ADR-004 addendum 2.

Error codes: `PERMISSION_DENIED`, `LOCATION_DISABLED`, `PROVIDER_UNAVAILABLE`, `FGS_START_FAILED`, `PERSISTENCE_FAILED`, `INVALID_TRANSITION`, `NOT_FOUND`, `RECOVERABLE_INTERRUPTION`.

### Events
`onSnapshot` (≤ ~1 Hz and on every state change), `onSplit {runId, atMs, index, durationMs, paceSecPerKm}`, `onCoaching {runId, atMs, type, reasonCode, messageKey, delivered, suppressionReason}`, `onTrackingError {runId, atMs, code, message}`. Events are best-effort UI signals; the service never depends on JS receiving them. Errors are coded JS errors (`error.code` ∈ the list above); unexpected native exceptions surface as `PERSISTENCE_FAILED`.

### Coaching reason codes and suppression (v1)
| type | reasonCode | messageKey | notes |
|---|---|---|---|
| milestone | `SPLIT_COMPLETED` / `SPLIT_COMPLETED_LOW_GPS_CONFIDENCE` | `milestone.split_pace` / `milestone.distance_only` | low-confidence splits never read out a pace |
| pace_drift | `PACE_SLOWER_THAN_RECENT` / `PACE_FASTER_THAN_RECENT` | `pace_drift.slower` / `.faster` | ≥ 8 min moving; last 60 s vs prior 4 min ≥ 10 % for 60 s; needs ≥ 10/40 fixes, ≥ 100 m in the last minute, no unreliable GPS in the 5-min window; 6 min cooldown; max 4/run; not within 30 s of a milestone |
| gps_degraded / gps_recovered | `GPS_POOR_SUSTAINED` / `GPS_RELIABLE_SUSTAINED` | `gps.degraded` / `gps.recovered` | 5 min announce cooldown; "recovered" only spoken after an announced degrade |

`suppressionReason` values: `voice_disabled`, `max_per_run`, `cooldown`, `degraded_not_announced`, `tts_unavailable`, `audio_focus_denied` (e.g. during a call). Cooldown and milestone proximity *defer* a drift message without recording it.

## 2. Cloud (Supabase via supabase-js, JS layer only)
- Client: `createClient(EXPO_PUBLIC_SUPABASE_URL, EXPO_PUBLIC_SUPABASE_PUBLISHABLE_KEY, { auth: { storage, autoRefreshToken: true, persistSession: true, detectSessionInUrl: false } })` plus an AppState listener calling `startAutoRefresh`/`stopAutoRefresh` (Supabase React Native auth quickstart).
- Activity upload (idempotent): `activities.upsert(row, { onConflict: 'id', ignoreDuplicates: true })`, then splits (`onConflict: 'activity_id,split_index'`, `ignoreDuplicates: true`), then route (if enabled). A run is marked synced only after all parts succeed; a partial failure retries the remaining parts — every step is idempotent.
- Delete: `rpc('delete_activity', { p_activity_id })` — security-invoker function that inserts a per-user tombstone and deletes the activity (splits/route cascade) in one transaction; idempotent. A `before insert` trigger rejects re-upload of a tombstoned id with `P0001 activity_deleted`.
- Error classes (`src/services/sync/backoff.ts`, tested): network/408/429/5xx → retry with backoff and stop the batch; 401/JWT/`PGRST301` → stop without consuming attempts (sign-in needed); `42501`/22xxx/23xxx/other 4xx/payload validation → park (`needs_attention`); `activity_deleted` → treat as done. Stored error codes never contain payload text.
- Backoff: `min(cap, base · 2^attempts)`, jittered into `[exp/2, exp]`, base 30 s, cap 6 h; park after 12 attempts.
- Payload (`src/services/sync/payload.ts`): built from structured local data only; UUID, finiteness, ranges and split units validated before any request.
- Status: worker + payload + backoff implemented and unit-tested with a fake transport. The supabase-js transport, auth UI and session storage are **not built** — they need the project URL/publishable key and the storage-adapter decision (ADR-008 open item). The SQL migration and pgTAP tests are written but **not executed** (no Supabase CLI/Docker on the dev machine).

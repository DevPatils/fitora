# Fitora — Product Requirements Document

## Scope
Android-first, phone-first running tracker and intelligent running companion. V1 is local-first and offline-capable; an optional Supabase account adds cloud backup of completed runs and preferences (ADR-008).

## Primary user journey
Home → Start run → Active run → Pause/resume → Finish → Run summary → History.

## V1 functional requirements

### Home
- Show a clear primary Start Run action.
- Show a concise recent activity summary and relevant progress.
- Explain permissions only when needed.
- Show a useful empty state for a new runner.
- Avoid a crowded dashboard or social feed.

### Active run
- Display elapsed time, distance, and current/average pace with strong hierarchy.
- Show GPS quality and tracking status honestly.
- Provide accessible pause, resume, and finish controls.
- Show a compact route preview when useful; never let the map dominate the key metrics.
- Keep screen awake behavior configurable; tracking must continue with screen off.
- Support app backgrounding, phone calls, audio interruptions, and process recreation.
- Prevent accidental run termination with a deliberate confirmation/interaction.

### Tracking
- Obtain location permission with clear rationale.
- Use Android foreground service for active tracking.
- Record timestamped location samples and accuracy metadata.
- Filter invalid/outlier samples and avoid implausible distance jumps.
- Calculate distance, pace, average pace, and kilometer splits with documented algorithms.
- Persist session state frequently enough to recover after process death.
- Support pause/resume without counting paused time or distance.
- Handle denied/revoked permissions, GPS disabled, poor signal, battery restrictions, and service restart.

### Voice and coaching
- Milestone announcements at completed kilometers, each exactly once.
- User-configurable voice and coaching settings, including mute/disable.
- Hybrid policy: milestone announcements plus selective adaptive interventions.
- Adaptive interventions require sustained evidence, valid GPS, confidence threshold, and cooldown.
- Never coach based on stale or poor-quality location samples.
- Do not state physiological fatigue, heart rate, hydration, or medical conclusions unless a supported sensor/source actually provides the measurement.
- Safety-related user-reported symptoms should trigger stop-and-seek-help guidance, not performance advice.

### Run summary
- Show route, distance, duration, average pace, splits, and pace graph where data quality permits.
- Separate measured values from derived insights.
- Provide an honest summary when GPS data is incomplete.
- Save completed run locally and allow deletion.

### History
- List completed runs, newest first.
- Show date, distance, duration, and average pace.
- Open a run detail screen.
- Support empty, loading, and error states even if data is local.

### Accounts and cloud sync (optional)
- The app is fully usable without an account. Sign-in is offered from Settings, never before the first run.
- Signed-in runners can enable "Back up runs" (summaries + splits) and, separately, "Include routes" (default off).
- Completed runs queue locally and upload when online; the UI shows per-run sync state (local only / queued / backed up / needs attention) without implying local data is at risk.
- Sign-out keeps local runs; pending uploads pause until the same user signs in again.
- Deleting a run locally deletes it from the cloud; a deleted run never reappears from sync.

### Settings
- Units (metric/imperial).
- Account, backup and route-upload toggles, sync status and retry.
- Voice announcements and coaching toggles.
- Milestone preferences.
- Permissions and privacy explanations.
- Delete individual activity and all local activity data.
- App version and diagnostics information.

## Initial algorithm parameters (to be calibrated in field tests; versioned via `algorithm_version`)
- Reject samples with horizontal accuracy > 30 m, age > 10 s, or implied speed > 12 m/s; ignore movement below max(3 m, 0.5 × accuracy) from the last anchor (jitter).
- If 5 consecutive fixes are implausible from the anchor but plausible from each other, the anchor was the outlier: re-anchor on the latest fix without crediting the jump (algorithm v2, 2026-12-18).
- GPS quality: good ≤ 10 m, fair ≤ 20 m, poor ≤ 30 m or no accepted fix for 10 s; unavailable after 30 s without fixes. `tracking_degraded` after 15 s of poor/unavailable, back to running after 10 s of fair/good.
- Current pace: rolling 30 s window; unavailable if the window holds < 4 accepted samples or < 25 m, or if no distance-adding fix arrived for 8 s (runner stopped without pausing; algorithm v2).
- Splits per 1 km (metric) or 1 mile (imperial); crossing time interpolated; each split index persisted exactly once.
- Adaptive pace-drift intervention: earliest after 8 min of running; compare last 60 s vs previous 4 min baseline; ≥ 10 % slower or faster, sustained for 60 s, all samples fair/good; cooldown 6 min; max 4 per run; never within 30 s of a milestone.
- Recovery: an active session is resumable if the process restarts in the same boot; after a reboot the gap is treated as paused and the runner is told.
- Moving time excludes paused time only (no auto-pause in V1; auto-pause is a later requirement).

## Later requirements (not V1 blockers)
- Optional BLE heart-rate sensor support.
- Runner profile and training goals.
- Auto-pause.
- Map basemap for route (ADR-005).
- Strava import/export or activity sync, subject to current API capability and policy.
- Personalized post-run LLM explanation grounded in structured metrics.
- Android floating companion, only if user research proves value and platform policies permit it.

## Non-functional requirements
- Tracking continues with screen off and app backgrounded.
- Run data survives app process recreation and device interruptions as far as Android lifecycle permits.
- Core tracking works offline.
- No live GPS route is sent to an LLM.
- No network request is made by the tracking path; sync never delays tracking or voice.
- Minimum Android version: API 24 (Expo SDK 58 floor); primary validation device Samsung Galaxy A27 on Android 16.
- Permission requests are contextual and minimal.
- Battery use is measured on physical devices.
- UI supports large font settings and accessible touch targets.
- No feature is marked complete without acceptance testing.

## Acceptance criteria: tracking MVP
- Start, pause, resume, finish work in correct state transitions.
- Distance and time exclude paused periods.
- Tracking persists with screen locked and app backgrounded.
- A process restart can recover or safely reconcile an active session.
- Poor GPS quality is surfaced and coaching is suppressed.
- Duplicate milestone announcements do not occur after pause/resume or recovery.
- Run data is persisted and appears in history after app restart.
- Offline run can be completed and reviewed.
- A run completed offline uploads exactly once after connectivity returns (signed in, backup on); a forced duplicate upload is a no-op.
- RLS: user A can never read or write user B's activities (pgTAP).

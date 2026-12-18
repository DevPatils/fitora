# Fitora — Product Requirements Document

## Scope
Android-first, phone-first running tracker and intelligent running companion. V1 is local-first and offline-capable.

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

### Settings
- Units (metric/imperial).
- Voice announcements and coaching toggles.
- Milestone preferences.
- Permissions and privacy explanations.
- Delete individual activity and all local activity data.
- App version and diagnostics information.

## Later requirements (not V1 blockers)
- Optional BLE heart-rate sensor support.
- Runner profile and training goals.
- Backend authentication and cloud sync.
- Strava import/export or activity sync, subject to current API capability and policy.
- Personalized post-run LLM explanation grounded in structured metrics.
- Android floating companion, only if user research proves value and platform policies permit it.

## Non-functional requirements
- Tracking continues with screen off and app backgrounded.
- Run data survives app process recreation and device interruptions as far as Android lifecycle permits.
- Core tracking works offline.
- No live GPS route is sent to an LLM.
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

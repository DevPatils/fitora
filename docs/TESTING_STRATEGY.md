# Fitora — Testing Strategy

## Test pyramid
- Unit: pace/distance math, filtering, state machine, coaching policy, formatters.
- Integration: persistence, migrations, native module contract, event ordering.
- Device/system: foreground service, locked screen, backgrounding, process death, permissions, GPS loss, audio interruptions.
- Field: real routes and devices across open sky, dense urban areas, and varied movement patterns.

## Required tracking scenarios
- Start/pause/resume/finish.
- Pause excludes time and distance.
- Screen locked for an extended run.
- App backgrounded and foregrounded.
- Process recreation during active run.
- Phone call/audio focus interruption.
- GPS disabled/re-enabled.
- Permission denied/revoked.
- Poor accuracy and stale samples.
- Implausible coordinate jump.
- Offline completion.
- Duplicate finish or split event.
- Battery saver / vendor-specific restrictions.

## UI tests
Test loading, empty, error, offline, permission-denied, active, paused, completed, and low-GPS states. Verify large text, screen reader labels, contrast, and touch targets.

## AI/coaching tests
Use deterministic fixtures and replay sessions. Assert both positive decisions and suppression decisions. Never only test the happy path.

## Definition of done
- Acceptance criteria pass.
- Relevant tests run and results reported.
- Physical-device validation completed for features whose correctness depends on Android lifecycle/GPS, or explicitly marked pending.
- No unexplained test failures.
- Docs/status updated.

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

## Commands (as of 2026-12-18)
Run from `C:\dev\fitora`. On Windows Git Bash, npm needs `ComSpec`/`COMSPEC` set to `C:\Windows\system32\cmd.exe` when it runs install scripts.

| Layer | Command | What it covers |
|---|---|---|
| Types | `npm run typecheck` (`tsc --noEmit`, TS 6 with `"types": ["jest"]`) | app + tests |
| Lint | `npm run lint` (`expo lint`, flat config, React Compiler rules) | app + tests |
| JS unit/UI | `npm test` (jest-expo, Jest 30, RNTL via `expo-router/testing-library`) | formatters, contrast, logger redaction, cloud config guard, stores, geometry, screens (demo data), sync backoff/payload/worker |
| Kotlin JVM | `npm run android:test` → `gradlew :fitora-tracking:testDebugUnitTest` (needs `npm run prebuild` + `node scripts/configure-android-local.js` first) | state machine, sample filter, GPS quality hysteresis, pace, splits exactly-once, engine replay (pause, degrade, finish, recovery), coaching policy (positive + suppression), spoken copy, cross-language contract test against the TS types |
| Native build | `cd android && ./gradlew :app:assembleDebug` | whole app + module |
| Instrumented (emulator or device) | `cd android && ./gradlew :fitora-tracking:connectedDebugAndroidTest -PreactNativeArchitectures=x86_64 --max-workers=2` | 12 Room tests in `RunRepositoryTest` (real SQLite: FKs, finish/discard/delete transactions, outbox, reopen) — **12/12 passed on the emulator 2026-12-18** |
| Database (cloud) | `npx supabase db reset && npx supabase test db` | migration + pgTAP RLS (`supabase/tests/rls.test.sql`) — needs Docker; **not run by owner decision** (no Docker for now) |
| Emulator app run | see "Emulator procedure" below | app on `Pixel_3a_API_35` (Android 15, x86_64) — **emulator only, not device evidence** |
| Device | arm64 build installed on the Galaxy A27 (`-PreactNativeArchitectures=arm64-v8a`; release build for tests away from the laptop) | **started 2026-12-18:** one 1.1 km walk with the screen locked, reported by the owner (not observed, no logs read). The rest of "Required tracking scenarios" has not been run |

## Emulator procedure (Windows, Git Bash)
Results from this are labelled **emulator** and never count as device validation (FusedLocation, Doze, OEM battery policy and audio routing differ on real phones).
- Build only for the emulator ABI: `./gradlew :app:assembleDebug -PreactNativeArchitectures=x86_64 --max-workers=2` (fewer native builds; the all-ABI build ran out of memory in `buildCMakeDebug[x86]` with the emulator running). Always `export JAVA_HOME=<JDK 17>` and `ANDROID_HOME=C:\Android\Sdk` first — the shell default may be JDK 11.
- Install: `adb install -r android/app/build/outputs/apk/debug/app-debug.apk`. **`install -r` clears `adb reverse`**, so re-run `adb reverse tcp:8082 tcp:8082` (Metro port) afterwards; then open `fitora://expo-development-client/?url=http%3A%2F%2Flocalhost%3A8082`.
- Feed GPS: `bash scripts/emulator-gps-run.sh <fixes> <metres_per_fix> [start_offset] [state_file]` (due north from 51.5, −0.12; one fix per loop, ~1.5–2.5 s each because `adb emu geo fix` is slow — so pace on screen reflects the real interval, not "per second").
- Emulator first fix can be the AVD default (Mountain View) or a network fix; the v2 re-anchor rule handles it (see DECISIONS "emulator-driven fixes").
- Lifecycle levers: `adb shell input keyevent 26` (lock), `adb shell am crash com.fitora.app` (process death → sticky restart), `adb shell pm revoke com.fitora.app android.permission.ACCESS_FINE_LOCATION` (+ COARSE), `adb shell cmd location set-location-enabled false|true`, `adb shell am force-stop com.fitora.app`.
- UI driving: `adb shell input tap x y`; a hold is `input swipe x y x y 3500`. **`uiautomator dump` can return a stale tree on Active Run** (the ticking clock keeps the UI from idling) — use `adb exec-out screencap -p` for anything time-sensitive.
- DB inspection: `MSYS_NO_PATHCONV=1 adb exec-out run-as com.fitora.app cat databases/fitora-tracking.db > copy.db` (copy `-wal`/`-shm` too), then query with Python `sqlite3`. `MSYS_NO_PATHCONV=1` breaks `/c/...` paths passed to Windows programs — use relative paths there.
- Metro hot reload can apply a multi-file edit half-way and show a transient render error (e.g. "Property 'X' doesn't exist"); force-stop and relaunch before treating it as a bug.

Replay harness: `modules/fitora-tracking/android/src/test/.../core/TestSupport.kt` (`Sim`) drives the real `TrackingEngine` with synthetic 1 Hz fixes and a synthetic clock — same code path as live tracking, so engine and coaching behaviour can be tested deterministically. Add recorded field traces here once device runs exist.

## Coverage gaps to close (tracked in CURRENT_STATUS)
- Room: DAO/transaction tests run instrumented (12, emulator). Still missing: a schema **migration** test (only v1 exists, so nothing to migrate yet) and a true crash-during-write test (kill the process inside a transaction).
- `TrackingRuntime`/`TrackingService`/`VoiceAnnouncer` are Android-bound and have no automated tests; they were exercised manually on the emulator (see CURRENT_STATUS) and still need the device checklist.
- pgTAP and the Supabase transport are unexecuted.

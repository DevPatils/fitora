# Session Handoff

> Canonical repo: **C:\dev\fitora**. Start Claude Code from this folder (`cd C:\dev\fitora && claude`).
> The OneDrive copy (`...\OneDrive\Desktop\Projects\fitora`) is a stale pre-move backup — do not edit it.
> Nothing has been committed. Git baseline is still `30b32b2`; all work is uncommitted in the working tree.

## Goal of the last session (2026-12-18 evening)
Rebuild, then validate the real app on the `Pixel_3a_API_35` emulator (owner: phone comes later; Supabase URL at the end; Supabase Auth confirmed but on hold; no Docker; all FLAG items approved). Fix what the emulator exposes. Label everything "emulator".

## Completed
- Instrumented Room tests run: 12/12 pass (emulator).
- Full emulator walkthrough of the tracking lifecycle — results and the 8 bugs fixed are in CURRENT_STATUS "Emulator results".
- Code changes (all uncommitted):
  - Kotlin `core/`: `EngineConfig.paceStaleAfterMs` (8 s), `reanchorAfterConsistentFixes` (5), `ALGORITHM_VERSION = 2`; `SampleFilter.plausibleStep`; `PaceWindow.currentPaceSecPerKm(now)` staleness; `TrackingEngine` outlier-streak re-anchor. Tests in `SampleFilterTest`, `TrackingEngineTest`.
  - Contract (additive, `contractVersion` still 1): `RunSummary.algorithmVersion`; new `setKeepScreenOn(on)` module function; `ContractTest.moduleFunctionsMatch`.
  - JS: `src/services/sync/payload.ts` + `syncWorker.ts` (stored algorithm version), `src/features/run/useStartRun.ts` (re-entry guard), `src/features/run/runDisplay.ts` (`activeRunStatus`, `shouldKeepScreenOn`), `src/features/run/useKeepScreenOn.ts` (new), `src/features/run/ActiveRunScreen.tsx` (resume asks for permission, keep-screen-on), `src/services/tracking/permissions.ts` (`ensureLocationPermission`), `src/services/tracking/trackingService.ts` + `demoTrackingService.ts` (`setKeepScreenOn`), `src/features/home/HomeScreen.tsx`, `src/features/summary/summaryCopy.ts` (new; delete copy by sync state). Tests: `useStartRun.test.ts`, `useKeepScreenOn.test.ts`, `summaryCopy.test.ts` (new), `runDisplay.test.ts`, `payload.test.ts`, fixtures.
  - Docs: CURRENT_STATUS, ROADMAP, TESTING_STRATEGY (emulator procedure + gotchas), DECISIONS (owner decisions; "emulator-driven fixes" addendum), API_CONTRACTS, PRD (algorithm v2 parameters).

- **Galaxy A27 (night):** connected over USB (Android 16, One UI 8.5, arm64). Auto Blocker had to be off. The arm64 debug build was installed and opened over Metro. Then an arm64 **release** APK was built: 16 min, signed with the debug key, personal testing only. Its install hit Play Protect and the phone was unplugged mid-install; the owner says the app is on the phone. Which build it is was **not checked**.
- **Owner's walk (reported, not observed):** about 1.1 km, screen locked; recording "worked in all states". The owner read the pace as "14 km/h". The app shows min/km, and 14 min/km is about 4.3 km/h, a normal walk. Changed `paceUnit` to "min/km" / "min/mi" and added the unit to the splits header (`src/lib/format.ts`, `SplitsChart.tsx`, test in `format.test.ts`). Not on the phone yet; it needs a rebuild.

## Commands and results (2026-12-18 evening)
- `npm run typecheck` → 0 errors · `npm run lint` → 0 problems · `npx jest` → **16 suites, 89 tests passed** (re-run after the pace-label change, night).
- `cd android && ./gradlew :fitora-tracking:testDebugUnitTest :app:assembleDebug -PreactNativeArchitectures=x86_64 --max-workers=2` → BUILD SUCCESSFUL in 2 m 11 s; **64 JVM tests, 0 failures**.
- `./gradlew :fitora-tracking:connectedDebugAndroidTest -PreactNativeArchitectures=x86_64 --max-workers=2` → **12/12 passed** (first attempt failed with adb "device offline"; retry passed, no code change).
- Installed the x86_64 debug APK on the emulator. **Note:** `android/app/build/outputs/apk/debug/app-debug.apk` is now the arm64 build. Rebuild x86_64 before reinstalling on the emulator.
- `:app:assembleDebug -PreactNativeArchitectures=arm64-v8a --max-workers=2` → BUILD SUCCESSFUL in 1 m 36 s · `:app:assembleRelease -PreactNativeArchitectures=arm64-v8a --max-workers=2` → BUILD SUCCESSFUL in 16 m 2 s (`android/app/build/outputs/apk/release/app-release.apk`, ~31 MB).
- Logs: `C:\dev\fitora-build-*.log` (earlier builds); this session's logs were in the Claude scratchpad (temporary).

## Left running (all started by Claude this session)
- Emulator `Pixel_3a_API_35` (`emulator-5554`), app installed with test runs in History.
- Metro on **port 8082** (`npx expo start --dev-client --port 8082`); `adb reverse tcp:8082 tcp:8082` and `tcp:8081 → 8082`. The old hung Metro on 8081 was killed with the owner's OK.
- Gradle daemon (idle). Stop it with `cd android && ./gradlew --stop` if needed.

## Gotchas
- **One build at a time.** `./gradlew --status` first; if a daemon is BUSY, wait. Closing a Claude session does not always stop its Gradle build.
- Export `JAVA_HOME` (JDK 17) and `ANDROID_HOME=C:\Android\Sdk` in every shell; run `node scripts/configure-android-local.js` after every prebuild.
- For emulator work build with `-PreactNativeArchitectures=x86_64 --max-workers=2` (the 4-ABI build ran out of memory in `buildCMakeDebug[x86]` with the emulator up). For the A27 use the normal build (arm64-v8a).
- `adb install -r` clears `adb reverse` → re-add it before relaunching the dev client.
- `uiautomator dump` can be stale on Active Run (ticking clock) — use screenshots for anything time-sensitive.
- Metro Fast Refresh can apply a multi-file edit half-way ("Property 'X' doesn't exist") — force-stop and relaunch before debugging.
- Expo dev tools keep the screen awake app-wide in dev builds (same window flag as our keep-screen-on).
- Git Bash: `ComSpec`/`COMSPEC=C:\Windows\system32\cmd.exe` for npm; `MSYS_NO_PATHCONV=1` for adb device paths (but then pass relative paths to Windows programs).
- Pin `react-dom@19.3.0`; eslint stays 9.x. Expo `Module` already has a `runtime` member. RNTL 14 `renderHook` is async (`await renderHook(...)`).

## Open issues
- See CURRENT_STATUS "Not done / known gaps" — top item without a device: location-services-off shows "GPS is weak here" instead of "Location is off".
- Device: one owner-reported walk only. Nothing observed or read from the phone by Claude.

## Next exact step
1. Ask the owner for the walk's moving time (Summary), to confirm 14 min/km. When the A27 is connected (`adb -s RZGL62VJZCJ ...`): rebuild the arm64 release (`:app:assembleRelease -PreactNativeArchitectures=arm64-v8a --max-workers=2`, ~16 min) and `adb install -r` it; the owner answers Play Protect on the phone. A release build is not debuggable (`run-as` fails), so read logcat only. Then continue the device checklist: km announcement, battery %, music ducking, a phone call, battery saver.
2. Otherwise: distinct "location services off" state — add `locationServicesEnabled` to the snapshot (or emit `LOCATION_DISABLED` via `onTrackingError` when the provider turns off), show "Location is off — turn it on to keep recording" on Active Run, JVM + JS tests, rebuild x86_64, verify with `adb shell cmd location set-location-enabled false`.

## Owner input needed
- The A27 walk's moving time; whether the installed build is release (no gear) or dev.
- Say when to start Supabase Auth; URL + publishable key at the end; ADR-008 session-storage choice.
- Approve or leave "proposed" the parent ADRs 003/005/006/010.

# Fitora — Current Status

Last updated: 2026-12-18 (night) — emulator validation, then first install on the Galaxy A27 (canonical repo `C:\dev\fitora`; nothing committed, baseline `30b32b2`)

## Product and stack decisions (see DECISIONS.md for status of each)
- Android-first, phone-first running companion; works offline; no smartwatch needed.
- Expo SDK 58 dev build (not Expo Go), React Native 0.88 + TypeScript 6, Expo Router, Zustand, npm.
- Kotlin owns tracking (FGS), session state, persistence (Room 3), recovery and locked-screen voice coaching.
- Supabase (Postgres + Auth + RLS) as an optional cloud replica of completed runs; never in the tracking path. Supabase Auth confirmed; auth work on hold until the owner says to start; credentials arrive at the end of the project; no Docker for now (owner decisions 2026-12-18, DECISIONS.md).
- Live coaching is deterministic and local; no LLM.

## Environment (verified 2026-12-18)
- JDK 17.0.21 (Microsoft OpenJDK). **Export `JAVA_HOME` to JDK 17 in each shell** — the Git Bash default can still be JDK 11. `ANDROID_HOME=C:\Android\Sdk` (junction; no spaces). SDK CMake 3.31.6; `scripts/configure-android-local.js` writes `sdk.dir`/`cmake.dir`.
- Emulator `Pixel_3a_API_35` (Android 15, x86_64) used for all runtime checks below.
- Galaxy A27 (SM-A276B, Android 16 / SDK 36, One UI 8.5, arm64-v8a) connected over USB on 2026-12-18. Samsung **Auto Blocker** had to be turned off before USB debugging or sideloading worked.
- No Docker / Supabase CLI (by decision).

## Implemented (with evidence)
| Area | State | Evidence |
|---|---|---|
| App foundation (M1) | done | `npm run typecheck` 0 errors · `npm run lint` 0 problems · `npx jest` **16 suites / 89 tests pass** (2026-12-18 night) |
| Design system + 5 screens (M2) | implemented, **seen on emulator** | render tests on demo data; Home, Active Run, Summary, History, Settings driven on the emulator with real native data |
| Native contract | done | TS types + Kotlin `Contract`; `ContractTest` checks wire values, record fields and (new) that Kotlin `AsyncFunction` names equal the TS module methods |
| Tracking core (M3) | implemented, JVM-tested, **emulator-exercised** | **64 Kotlin JVM tests pass** (`:fitora-tracking:testDebugUnitTest`, 8 suites) incl. new re-anchor and stale-pace tests; algorithm v2 (DECISIONS "emulator-driven fixes") |
| FGS + runtime + module (M3) | implemented, **emulator-exercised** | see "Emulator results" — no automated tests (Android-bound) |
| Local DB (M4) | implemented, **instrumented tests pass (emulator)** | `connectedDebugAndroidTest`: **12/12 Room tests pass** on the emulator (re-run 2026-12-18 14:07 UTC after the last native change) |
| Voice + coaching (M5) | implemented | policy JVM-tested; on the emulator the 1 km split and GPS notices were spoken with the screen locked. Ducking/calls/headphones untested |
| Keep screen on | **done (emulator)** | `setKeepScreenOn` window flag; hook + rule unit-tested; flag observed via `dumpsys window` (see below) |
| Supabase (M6) | partial | migration + pgTAP written, **not executed** (no Docker, by decision); sync worker/payload/backoff tested with a fake transport; no supabase-js transport, no auth UI (on hold) |
| Debug APK | builds | x86_64 (emulator) and arm64-v8a (A27) `:app:assembleDebug` BUILD SUCCESSFUL; arm64 debug build installed on the A27 and opened over Metro (owner confirmed) |
| Release APK | builds | `:app:assembleRelease -PreactNativeArchitectures=arm64-v8a` BUILD SUCCESSFUL (16 min), JS bundle embedded, **signed with the debug key — personal testing only, not for the Play Store**. Install hit a Play Protect prompt and the phone was unplugged mid-install; owner reports the app is on the phone, but which build is installed was not checked |

## Emulator results (2026-12-18) — **emulator only, not device validation**
Pixel_3a_API_35, GPS fed with `scripts/emulator-gps-run.sh`, DB read back via `run-as`.
- Home empty state; location denied → explanatory notice; Start → permission flow → RECORDING with notification.
- Scripted run: distance/pace/splits update; **screen locked** keeps recording; 1 km split **spoken** (TTS, audio focus granted); 1,375 m recorded vs 1,368 m fed (+0.5 %).
- Pause excludes distance (120 m fed while paused not counted); resume re-anchors. Notification Pause/Resume actions work.
- `am crash` mid-run → sticky restart → auto-resume with "Run recovered". Force-stop → run recoverable from the app.
- Location services off mid-run → `tracking_degraded`, spoken GPS notices; on again → recovers.
- Permission revoked mid-run → `startForeground` SecurityException handled → `recovering` + "Your run is paused" notification; Home says "recording stopped — open the run to resume or finish." Resume → Android permission dialog → RECORDING; the gap is **not** counted as moving time (timer matched the logcat resume time); distance continues (+120 m fed → +0.12 km).
- Hold-to-finish (short tap does nothing) → Summary (distance, moving/elapsed, partial split, route) → History; week totals add up.
- Delete: Cancel keeps the run; Delete removes run + samples + splits + events; local-only runs queue no cloud delete (by design) and the dialog no longer mentions a backup.
- Keep screen on: flag set while running and paused with the setting on; cleared on Minimise, on leaving the screen, after finish, and never set with the setting off.

## Galaxy A27 results (2026-12-18) — **reported by the owner, not observed by Claude**
No logs or run data were read from the phone; this is the owner's account.
- About a 1.1 km walk; the owner reports recording "worked in all states of the phone" (screen locked, in pocket).
- The owner read the average pace as "14 km/h" and expected 2.5–3. The app shows pace in **minutes per km**: 14:xx min/km is about 4.3 km/h, a normal walking pace, so this looks like a misread label, not a wrong number. Still to confirm against the run's moving time. Fix: the label now says "min/km" / "min/mi" instead of "/km" (`paceUnit`, plus the splits header). It reaches the phone only after the next build.
- Not yet checked on the device: the 1 km announcement, battery use, music ducking, phone calls, battery saver, sticky restart, and TalkBack.

### Bugs found on the emulator and fixed this session
1. **Wrong first fix poisoned the run** (0.00 km for a whole run) → re-anchor after 5 mutually consistent fixes (algorithm v2). Verified: 288.1 m recorded = movement fed after re-anchor.
2. **Current pace froze when the runner stopped** → withheld after 8 s without a distance-adding fix. Verified: `–:––` ~20 s after stopping, distance did not creep.
3. `algorithmVersion` missing from RunSummary (upload assumed 1) → added to the contract and payload.
4. Start could be tapped twice during the permission prompt → in-flight guard + busy state.
5. Home said "still recording" for a `recovering` run → state-accurate copy.
6. Resume after a permission revoke only showed an error → asks for permission again, "Open settings" when blocked.
7. Delete dialog promised removal "from your backup" for local-only runs → copy depends on sync state.
8. `keepScreenOn` preference did nothing → applied (above).

## Not done / known gaps
- **Physical-device testing: one owner-reported walk only** (above). Doze/OEM battery policy, real GPS (urban canyon, tunnels), audio ducking with music, phone calls, headphones, battery cost, sticky restart under Android 14+ background-start limits on a real phone — all unverified.
- **Location services off reads as "GPS is weak here"** (and the header "No GPS signal"): native knows `locationEnabled()`, but the snapshot does not carry it. Fix: additive snapshot field or a `LOCATION_DISABLED` tracking error so the UI can say "Location is off".
- No auto-pause: moving time counts while standing (PRD: later requirement).
- TalkBack not checked; on the emulator `uiautomator` sometimes returned a stale tree for the ticking Active Run screen — verify with TalkBack on the device that announced values are current.
- Dev build only: the Expo dev-tools gear overlaps the top-right GPS label; Expo dev tools also keep the screen awake app-wide, and leaving Active Run clears that dev flag (no effect in production).
- No Room migration test (schema v1 only) and no crash-inside-transaction test.
- Brand icons/splash are Expo placeholders.
- Sync worker not wired to app lifecycle; supabase-js transport and auth UI not built (on hold, needs credentials).

## Blockers / owner input
1. A27: the moving time for the 1.1 km walk, to confirm the pace arithmetic, and whether the installed build is the release build (no grey gear button) or the dev build.
2. Say when to start Supabase Auth work; provide URL + publishable key at the end (ADR-008 session-storage choice still open).
3. Open question: approve parent ADRs 003, 005, 006, 010 (still "proposed"; their FLAG addenda are approved).

## Next recommended task
- With the device: rebuild the arm64 release APK (about 16 min) so the "min/km" label is on the phone, then the rest of the device checklist in TESTING_STRATEGY.md: the 1 km announcement, battery %, music ducking, a phone call, battery saver.
- Without the device: make "location services off" a distinct state/copy (small additive contract change + UI), then a crash-inside-transaction instrumented test.

# Phase 0 — Findings and Implementation Plan
Date: 2026-12-18. No application code, dependencies, or machine settings were changed.
Evidence caveat: official pages were fetched by delegated research agents; the main agent did not re-read them. Items marked UNVERIFIED were not found on an official page.

## 1. Repository state
- Existing repo, branch `master`, one commit `30b32b2 chore: initialize Fitora project workflow`, clean tree at start. Contents: CLAUDE.md, `.claude/` (agents, rules, skills, settings), `docs/`, README, `.gitignore`. **No application code, no package.json.**
- Location: `C:\Users\Dev Patil\OneDrive\Desktop\Projects\fitora` — **inside OneDrive**. See risk R1.

## 2. Toolchain (inspected, nothing installed)
| Item | Found | Assessment |
|---|---|---|
| Node / npm / pnpm / yarn | 22.23.5 / 11.6.0 / 10.30.2 / 4.10.3 | Node meets SDK 58 min (22.13.x). Package manager not yet chosen. |
| Java | `java` on PATH = Oracle JDK 23.0.2; `JAVA_HOME` = OpenLogic JDK 11.0.25; JDK 23 also at `C:\Program Files\Java\jdk-23` | **Conflict.** Expo emulator guide names JDK 17. JDK 11 is too old; JDK 23 is unconfirmed. Need JDK 17 and a consistent `JAVA_HOME`. |
| Android SDK | `%LOCALAPPDATA%\Android\Sdk` present; `ANDROID_HOME` **unset**; platforms 31, 33-ext4, 34, 35, **37.0**; build-tools up to 37.0.0; NDK 26.1, 27.0, 27.1; CMake 3.22.1; platform-tools adb 35.0.2 | Platform 37 matches Expo's stated compileSdk 37. `cmdline-tools` **missing** (no `sdkmanager`). |
| Emulator | emulator + one image: android-35 google_apis_playstore | Usable for UI only; not evidence for tracking. |
| Physical device | `adb devices` → **none attached** | No physical-device claim is possible yet. |
| Gradle / kotlinc | not installed globally | Expected; the Gradle wrapper and Expo's pinned Kotlin are used. |
| Watchman | absent | Not required for SDK 56+ per Expo docs ("SDK 55 and earlier"). |

## 3. Compatibility findings (sources, checked 2026-12-18)
- Expo SDK table — https://docs.expo.dev/versions/latest/ : SDK 58 → RN 0.88, React 19.3.0, Node ≥22.13.x, Android 7+, compileSdk 37, targetSdk 36. SDK 57 (RN 0.86) is still listed in release notes; Expo Go supports only the latest SDK.
- SDK 58 changelog — https://expo.dev/changelog/sdk-58 (2026-10-15): RN 0.88; Expo modules tooling compatible with AGP 9. JDK, Kotlin, Gradle, New Architecture status: **not found**.
- SDK 59 beta — https://expo.dev/changelog/sdk-59-beta (2026-12-16): RN 0.89.1, Kotlin 2.3.21, targetSdk 37, legacy-architecture flags removed, Expo Modules 2.0 public beta; stable "early January".
- Expo Modules API — https://docs.expo.dev/modules/overview/ , /modules/get-started/ , /modules/module-api/ : local Kotlin module via `create-expo-module --local`; Records, AsyncFunction (+Kotlin coroutines), Events supported. Dev builds / CNG — https://docs.expo.dev/develop/development-builds/introduction/ , /workflow/continuous-native-generation/ , /guides/local-app-development/ : Windows can build Android locally; local EAS build only via WSL; native folders are git-ignored by default.
- Android setup — https://docs.expo.dev/workflow/android-studio-emulator/ : JDK 17; Android SDK Platform 37.0; ANDROID_HOME user variable.
- Foreground service — https://developer.android.com/develop/background-work/services/fgs/service-types , /fgs/restrictions-bg-start , /fgs/timeout ; location permissions — https://developer.android.com/training/location/permissions ; notifications — https://developer.android.com/develop/ui/views/notifications/notification-permission ; Android 16/17 behavior changes — https://developer.android.com/about/versions/16/behavior-changes-16 , /17/behavior-changes-17. Findings are folded into ADR-003. Android 15 behavior-changes page and Doze/OEM restart behavior were **not read**.
- Play policy — https://support.google.com/googleplay/android-developer/answer/11926878 (target API 36 required for new apps/updates since 2026-08-31), /13392821 (FGS declaration + video; location use-case presets), /9799150 (background-location policy and FGS equivalence). Android 17 location-button requirement (answer/17033915) and the FGS policy (answer/16559646) were **not read**; re-read before release.
- Libraries: play-services-location 21.4.0 (2026-06-25) — https://developers.google.com/android/guides/releases ; Room 3.0.3 requires KSP — https://developer.android.com/training/data-storage/room ; expo-sqlite — https://docs.expo.dev/versions/latest/sdk/sqlite/ ; react-native-maps — https://docs.expo.dev/versions/latest/sdk/map-view/ ; MapLibre RN 11.5.2 — https://github.com/maplibre/maplibre-react-native ; jest-expo (Jest 30 on SDK 58) — https://docs.expo.dev/develop/unit-testing/ ; expo-speech — https://docs.expo.dev/versions/latest/sdk/speech/ .

### Conflicts / outdated assumptions in the current docs
1. `SYSTEM_ARCHITECTURE.md` leaves voice location unspecified; `expo-speech` cannot reliably speak while JS is suspended and has no Android audio-focus control → ADR-007.
2. `.gitignore` ignores only `android/.gradle/` and `android/local.properties`, but CNG makes the whole `android/`/`ios/` generated. Decide before scaffolding (ADR-001).
3. CURRENT_STATUS says Android Studio is installed; no `cmdline-tools` and no `ANDROID_HOME` were found. SDK files exist, so Studio's SDK Manager likely manages them — to verify.
4. Roadmap places the riskiest item (dev build + service on a physical device) in Phase 2 after the whole UI phase.

## 4. PRD / design review
**Contradictions / mismatches**
- DB `Run.status` (`active|paused|completed|interrupted`) vs state machine (`idle|starting|running|paused|finishing|completed` + `recovering|permission_blocked|tracking_degraded`): `interrupted` and the degraded/blocked states have no agreed mapping.
- Settings offer metric/imperial, but milestones are "completed kilometers" only; mile splits and mile announcements unspecified.
- Schema stores `movingDurationMs` and `elapsedDurationMs`; the PRD never defines moving time or auto-pause, though the coaching scenarios mention a traffic-light stop.
- Coaching uses a "runner-specific baseline"; first-run cold start behavior (no history) is unspecified.
- Design palette (computed WCAG ratios): ink/chalk 14.5 ✅; chalk/forest 15.3 ✅; citron/forest 14.1 ✅; forest/citron 14.1 ✅; coral/forest 5.4 ✅; sage/forest 5.6 ✅; **muted/chalk 4.48 ❌ (just under 4.5 for body text)**; **sage/chalk 2.75 ❌**; **coral/chalk 2.82 ❌**; **citron/chalk 1.09 ❌ (citron is never usable on chalk)**. The "bright-light" requirement implies a light theme, where these pairings apply.

**Missing acceptance criteria**
- GPS quality: numeric accuracy cutoff, stale-sample age, max plausible speed, minimum samples for pace, "degraded" entry/exit rules.
- Recovery: how long an interrupted session stays recoverable; what the UI shows on recovery; what distance is credited across a gap.
- Minimum supported Android version (Expo says 7+/API 24; confirm product wants that) and target device list.
- Battery budget numbers (e.g. % per hour) and the test method.
- Notification content, pause/finish actions on the notification, and behavior when `POST_NOTIFICATIONS` is denied.
- Voice: default voice/volume, ducking behavior, call/audio-focus behavior, offline TTS voice availability.
- The "user-reported symptoms" safety rule has no input mechanism in the UI.
- Diagnostics/crash reporting: none chosen, yet Settings shows "diagnostics information".
- Large-text and screen-reader acceptance beyond "supported".
- Font choice/licence (design system asks for a licensed distinctive family; none selected).

## 5. Phase 0 implementation plan
| # | Task | Depends on | Risk | Verify |
|---|---|---|---|---|
| 0.1 | Owner approves/edits ADR-001…007 and toolchain decisions (below) | this doc | — | ADRs set to `accepted` |
| 0.2 | Fix environment: install JDK 17, set `JAVA_HOME`, set `ANDROID_HOME`, install SDK cmdline-tools | 0.1, owner OK | R2 | `java -version`, `echo $ANDROID_HOME`, `sdkmanager --list` |
| 0.3 | Decide repo location (R1) | 0.1 | R1 | path outside OneDrive or sync exclusion confirmed |
| 0.4 | Scratch scaffold (outside repo) to learn SDK 58's real JDK/Kotlin/Gradle and confirm `expo-doctor` clean | 0.2 | R3 | `npx expo-doctor`, record versions in ADR-001 |
| 0.5 | Plug in a physical Android device (USB debugging); build and install a dev build | 0.4 | R4 | `adb devices` lists it; app launches (physical-device evidence) |
| 0.6 | Persistence spike: Room 3 vs SupportSQLite under SDK 58 | 0.4 | R3 | JVM + instrumented test green |
| 0.7 | Scaffold repo (lint, tsc, jest, one Kotlin JVM test, `.gitignore`, `.env.example`) | 0.1–0.6 | — | `npm run lint`, `npx tsc --noEmit`, `npm test`, `./gradlew test` all green |
| 0.8 | Write native contract spec (commands, snapshot, events, state mapping) and fix PRD gaps above | 0.1 | R5 | doc reviewed |
| 0.9 | Design tokens fixed for contrast, font chosen, reference board captured | 0.1 | — | token contrast table in DESIGN_SYSTEM.md |

Risks: **R1** OneDrive syncs `node_modules`, Gradle and build output (file locks, slow builds, Windows path-length) — recommend a non-synced path or excluding `node_modules/` `android/` `.gradle/` from sync. **R2** wrong JDK breaks Gradle. **R3** Kotlin/KSP/AGP version coupling between Expo SDK and Room 3 is unverified. **R4** no device available yet. **R5** unresolved native contract before UI work causes rework.

Exit gate for Phase 0 remains as in `ROADMAP.md`; none of its items are checked yet.

# Fitora — Architecture Decision Records

Add decisions using this template. Do not silently reverse an accepted decision.

## ADR template
### ADR-NNN: Title
- Status: proposed | accepted | superseded
- Date:
- Context:
- Decision:
- Alternatives considered:
- Consequences:
- Validation required:

---
# ADRs — Phase 0 onward
Status key: `accepted` = owner approved (2026-12-18 brief, Part 1 approved stack); `proposed` = recommended, being followed provisionally, still needs explicit owner approval.
Evidence date: 2026-12-18. Sources are listed in `PHASE0_PLAN.md` §2. Items marked **UNVERIFIED** were not confirmed from an official page and must be checked by a spike before relying on them.

### ADR-001: Expo SDK and development-build strategy
- Status: accepted (owner brief 2026-12-18: Expo SDK 58, dev build; npm) — versions verified in the spike, see below
- Date: 2026-12-18
- Context: Expo SDK 58 is the latest stable (released 2026-10-15): React Native 0.88, React 19.3.0, min Node 22.13.x, compileSdk 37, targetSdk 36, Android 7+. SDK 59 beta (RN 0.89, Kotlin 2.3.21, targetSdk 37, removes legacy-architecture flags, Expo Modules 2.0 public beta) was published 2026-12-16; stable is planned "early January". Expo Go only supports the latest SDK and cannot load custom Kotlin, so it is not our runtime. Docs: Windows can build Android locally (`npx expo run:android`); local EAS builds on Windows are "possible with WSL" only.
- Decision: Start on **SDK 58** with `expo-dev-client` and **Continuous Native Generation**: root `android/` is generated and git-ignored (already in `.gitignore` as `android/.gradle/` and `android/local.properties` only — add `/android` and `/ios` when scaffolding); own Kotlin lives in a committed local module `modules/fitora-tracking/`; native config via config plugins. Plan an explicit "upgrade to SDK 59" task after 59 stable plus a settling period. Local builds via `npx expo run:android --device`; EAS cloud builds are optional and need explicit approval (account, cost).
- Alternatives: (a) wait ~3 weeks and start on SDK 59 — avoids one upgrade of the native module but depends on a stable that does not exist yet; (b) bare RN CLI — loses CNG/config plugins, rejected by CLAUDE.md.
- Consequences: One planned SDK upgrade during Phase 1–2. Node 22.23.5 already satisfies the minimum.
- Validation required: Run `npx create-expo-app` in a scratch directory, `npx expo-doctor`, and `npx expo run:android` on a physical device. Confirm JDK/Kotlin/Gradle versions SDK 58 actually uses (**UNVERIFIED**: not stated on any page read; the only official JDK statement found is "JDK 17" on the generic emulator-setup page).

#### ADR-001 addendum — verified in spike (C:\dev\fitora-spike, 2026-12-18)
Evidence: `npx create-expo-app@5.0.0 --template default@sdk-58`, `npx expo prebuild`, `gradlew :app:assembleDebug -PreactNativeArchitectures=arm64-v8a` → **BUILD SUCCESSFUL** (87 MB debug APK) after the two Windows fixes below; `gradlew buildEnvironment`.
| Component | Verified version | Source |
|---|---|---|
| expo / expo-router / expo-modules-core | 58.1.4 / 58.1.1 / 58.2.3 | node_modules |
| react-native / react / TypeScript | 0.88.2 / 19.3.0 / 6.0.3 | node_modules |
| Gradle wrapper | 9.4.1 | gradle-wrapper.properties |
| Android Gradle Plugin | 9.2.1 | RN libs.versions.toml + buildEnvironment |
| Kotlin Gradle Plugin | **2.2.10 resolved** (catalog declares 2.2.0; conflict resolution upgrades) | buildEnvironment |
| JDK | 17.0.21 (Microsoft OpenJDK) runs Gradle 9.4.1 + AGP 9.2.1 | build log |
| compileSdk / targetSdk / minSdk | 37 / 36 / 24 | RN catalog |
| NDK / build-tools | 27.1.12297006 / 37.0.0 (both already installed) | RN catalog |
| New Architecture | `newArchEnabled=true` (template default); legacy flags removed only in SDK 59 | gradle.properties, SDK 59 changelog |
| Expo Modules API | local module with Constant, Events, AsyncFunction, Record compiled and autolinked | spike module |
| FGS manifest | `foregroundServiceType="location"` + `FOREGROUND_SERVICE_LOCATION` merged into app manifest | merged manifest |
| play-services-location | 21.4.0 resolved and compiled (`LocationRequest.Builder`, `Priority.PRIORITY_HIGH_ACCURACY`) | spike module |

**Windows build blockers found and fixed (environment, not architecture):**
1. *SDK path with a space* (`C:\Users\Dev Patil\...`): CMake falls back to 8.3 short names and invokes `CLANG_~1.EXE`; clang infers C (not C++) mode from the executable name and omits libc++ → `undefined symbol: std::__ndk1::...` in every RN C++ library. Fix: directory junction `C:\Android\Sdk` → real SDK; builds use `sdk.dir=C:\Android\Sdk`.
2. *260-character path limit*: RN codegen object paths reach 287–330 chars (screens, safe-area, gesture-handler). SDK CMake 3.22.1 ships ninja 1.10.2 (not long-path aware). Fix: install SDK `cmake/3.31.6` (ninja 1.12.1) and set `cmake.dir`; Windows `LongPathsEnabled` was already 1.
`scripts/configure-android-local.js` writes `android/local.properties` with both settings after each prebuild and refuses SDK paths containing spaces.

#### ADR-004 addendum — Room 3 spike result
Room 3.0.3 (`androidx.room3:room3-runtime`, `room3-compiler` via KSP) + `androidx.sqlite:sqlite-framework:2.7.1` compiled inside the Expo local module under SDK 58; KSP generated `*_Impl` classes. The KSP Gradle plugin resolves from the Gradle Plugin Portal when applied in the module's `plugins {}` block (no root build.gradle change needed). KSP must match the **resolved** Kotlin 2.2.10 → use `com.google.devtools.ksp` **2.2.10-2.0.2** (2.2.0-2.0.2 builds but warns "too old for kotlin-2.2.10"). Decision: **Room 3** (status: accepted in principle; device test of migrations/recovery still pending). SupportSQLite remains the fallback if Room 3 causes issues.

### ADR-002: Kotlin native module approach
- Status: accepted (owner brief 2026-12-18: Kotlin tracking module)
- Date: 2026-12-18
- Context: Expo Modules API supports Kotlin `Function`, `AsyncFunction` (including `Coroutine`), `Records`, and `Events`/`sendEvent` (module-api page). Local modules are created with `npx create-expo-module@latest --local`. Expo Modules API 2.0 is in beta and is a separate reference.
- Decision: One local module `fitora-tracking` using the **stable (v1) Expo Modules API**; do not adopt 2.0 beta. The foreground `Service` and session state machine are plain Kotlin classes that do not depend on the Expo module or any JS runtime; the module is a thin typed facade (commands: start/pause/resume/finish/getSnapshot/recover; events: snapshot changes, quality changes, errors). Contract is versioned (`contractVersion` in every snapshot) and mirrored by a TypeScript type file. Pure logic (state machine, filtering, distance, splits) is JVM-testable without Android.
- Alternatives: community libraries (e.g. generic background-geolocation packages) — less control over lifecycle/recovery and add a dependency we would have to audit; TurboModule by hand — more boilerplate than Expo Modules.
- Consequences: Native changes require rebuilds. Module events reach JS only while JS runs; the service must not rely on them.
- Validation: Phase 2 spike: module builds under SDK 58, service survives Activity destruction, JS suspension, and process death on a physical device with the screen locked.

### ADR-003: Foreground service and location API approach
- Status: proposed — consistent with the approved stack (Kotlin foreground location service); specific choices (no background-location permission, FusedLocationProvider, Play 'Navigation' declaration) await explicit approval
- Date: 2026-12-18
- Context (official, read 2026-12-18): Android 14+ requires a declared `foregroundServiceType`; for GPS use `location` plus `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_LOCATION`, and runtime fine/coarse location must already be granted. Location FGSs must be started while the app has a visible activity (otherwise `SecurityException` on 14+). `ACCESS_BACKGROUND_LOCATION` is not needed when the FGS is started from a visible activity (a running location FGS keeps access). `location` FGS has no timeout (only `dataSync`/`mediaProcessing` have 6h; `shortService` ~3min). `POST_NOTIFICATIONS` is not required to launch an FGS but a notification must exist; if denied it appears only in the Task Manager. Play: apps targeting 14+ must submit an FGS declaration with a demo video; for `location` the presets are User-initiated sharing, Navigation ("ride tracking" per the video guidance), Geofencing. Play also states an FGS equivalent to background location can be held to the background-location policy. Play target API: new apps/updates must target API 36 since 2026-08-31 (SDK 58 targets 36 — compliant). Android 17 adds a rule that background audio interaction needs a running FGS with while-in-use capability.
- Decision: `FusedLocationProviderClient` (`play-services-location`; 21.4.0 was the latest entry seen, dated 2026-06-25 — re-check at implementation) with `Priority.PRIORITY_HIGH_ACCURACY`, ~1 s interval, `setWaitForAccurateLocation(true)`; thresholds tuned in field tests. Request fine location in context, then `POST_NOTIFICATIONS` (explain; tracking works if denied but the notification is less visible — surface this), then start the service from the visible Activity on user tap of Start. Do **not** request `ACCESS_BACKGROUND_LOCATION`. Notification states honestly that location is being recorded and offers pause/finish actions. Use `SystemClock.elapsedRealtimeNanos()` for intervals. Declare `location` FGS in Play Console using the Navigation/ride-tracking use case and record the demo-video requirement in the release checklist.
- Alternatives: `LocationManager` GPS provider as fallback for devices without Google Play services (**UNVERIFIED**: no official page read on this; defer to Phase 4 unless target devices need it); Activity Recognition/geofencing — not suited.
- Consequences: Restart-after-kill and vendor battery killers (Doze/OEM) remain risks that only a physical device can answer. Play review may question background-location equivalence; keep the "user-started, continuous, notification-visible" story strict.
- Validation: Physical device, screen locked, ≥30 min; permission revoke mid-run; GPS toggled off; Activity swiped away; process killed; battery saver on. No claim of background tracking until this passes.

### ADR-004: Local persistence ownership and database
- Status: accepted in principle (owner brief: SQLite/Room owned by Kotlin); Room 3 vs SupportSQLite decided by spike, see addendum
- Date: 2026-12-18
- Context: `expo-sqlite` (SDK 58, `~58.0.19`) is a JS API; the page documents no Kotlin-side access, and JS may be suspended when the screen is locked. Room 3 (`androidx.room3` 3.0.3 per the Android docs sample) requires KSP; its minimum Kotlin/KSP versions were **not found**. Two writers to one DB or two DBs would violate "one source of truth".
- Decision: **Kotlin owns the run database** (runs, location samples, splits, coaching events, active-session recovery record), written by the service. JS reads through typed module queries (`listRuns`, `getRun`, `getSamples`, `deleteRun`, `deleteAll`) and never writes run data directly. Use SQLite via Room 3 if a spike shows it compiles under SDK 58's Kotlin/KSP; otherwise plain `SupportSQLite`/`SQLiteOpenHelper` with hand-written, versioned migrations. WAL on; sample writes batched in transactions (e.g. every N samples or ≤ 5 s) with the recovery record updated transactionally. User settings (units, voice toggles) live in JS (`expo-sqlite/kv-store` or equivalent) and are passed to native as explicit command parameters/config snapshots — never read by the service from a second store.
- Alternatives: `expo-sqlite` as the single store with Kotlin writing through a JS-independent path — not supported by the docs; native JNI/duplicate DB — rejected (two sources of truth).
- Consequences: History/summary UI depends on the module query API (needs fixtures behind the same interface for Phase 1).
- Validation: Spike with Room 3 under SDK 58; migration test from v1→v2; crash-during-write test; deletion cascade test.

### ADR-005: Maps provider
- Status: proposed (maps deferred; no owner decision yet)
- Date: 2026-12-18
- Context: `react-native-maps` in Expo works in Expo Go, but Android store builds need a Google Maps API key (billing, key restriction by package+SHA-1). `@maplibre/maplibre-react-native` 11.5.2 (2026-12-01, MIT) supports only the New Architecture; Expo setup steps and a minimum RN version were **not verified**; it requires a tile source whose licence/cost/offline terms must be chosen separately. `expo-maps` exists as an Expo-built alternative (not evaluated).
- Decision: **Defer maps.** Phase 1–2 use a self-drawn route polyline (SVG) from stored samples with no tiles — meets "route as supporting evidence" without network, keys, or a data processor. Revisit before Phase 4 with a dedicated ADR comparing MapLibre + tile provider vs Google Maps vs expo-maps (privacy, offline, cost).
- Consequences: No basemap in V1 early phases; acceptable per PRD ("compact route preview when useful").
- Validation: Design review that the polyline preview is legible without a basemap.

### ADR-006: Testing approach
- Status: proposed (owner brief lists the test types; tool choices await approval)
- Date: 2026-12-18
- Decision: JS/TS: `jest-expo` (requires Jest 30 on SDK 58) + `@testing-library/react-native` (not the deprecated `react-test-renderer`); TypeScript `tsc --noEmit`; ESLint + Prettier. Kotlin: JVM unit tests for state machine, outlier filter, geodesic distance, pace window, split emission (exactly once), and the coaching policy if it lives in Kotlin; Android instrumented tests for the DB/migrations; a manual device checklist from `TESTING_STRATEGY.md` for lifecycle. A **replay harness** feeds recorded/synthetic sample streams through the same code paths as live tracking. Dev-only fixtures live under a clearly named `fixtures/` path and are never reachable from release builds as "live" data. A test command per layer is recorded in `docs/TESTING_STRATEGY.md` when the scaffold exists.
- Consequences: Coaching placement (ADR-007) determines whether the policy is tested in Jest or JVM.
- Validation: First scaffold runs `npm test`, `npx tsc --noEmit`, lint, and one Kotlin JVM test green before any feature work.

### ADR-007: Where live voice/coaching executes (raised by this review)
- Status: accepted (owner brief 2026-12-18: Kotlin owns locked-screen voice coaching)
- Date: 2026-12-18
- Context: Docs say JS must not be a background-service substitute, yet voice milestones and coaching must fire with the screen locked. `expo-speech` is JS-driven, has no Android audio-focus/ducking option, and `pause/resume` are unavailable on Android. If JS is suspended the milestone would not be spoken.
- Decision (recommended): The milestone detector and deterministic coaching policy run **in Kotlin inside the service** (JVM-testable, exactly-once via persisted split index), speaking through Android `TextToSpeech` with audio-focus request (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`). JS only sends preferences and renders events/history.
- Alternatives: JS headless task / expo-speech while JS stays alive — unreliable under suspension, rejected unless a device test proves otherwise.
- Validation: Physical device, locked screen, music playing in another app, incoming call during an announcement.

### ADR-008: Supabase as the cloud backend
- Status: accepted (owner brief 2026-12-18). Supersedes the "FastAPI + PostgreSQL candidate" in the previous backend rules and the "no backend in V1" assumption; local-first remains mandatory.
- Date: 2026-12-18
- Context: The owner approved Supabase PostgreSQL, Auth and RLS for accounts, profiles, preferences and run history. Official docs (checked 2026-12-18): Expo quickstart (https://supabase.com/docs/guides/getting-started/quickstarts/expo-react-native) uses `@supabase/supabase-js` + `react-native-url-polyfill` and the expo-sqlite `localStorage` polyfill; the RN auth quickstart (https://supabase.com/docs/guides/auth/quickstarts/react-native) uses AsyncStorage plus an AppState listener for `startAutoRefresh`/`stopAutoRefresh`; both set `detectSessionInUrl: false`. API keys (https://supabase.com/docs/guides/api/api-keys): ship only the publishable key; secret keys bypass RLS; legacy anon/service_role keys deprecated early 2027. RLS (https://supabase.com/docs/guides/database/postgres/row-level-security): enable on every exposed table, `to authenticated`, `(select auth.uid())`, index policy columns, test with pgTAP via `supabase test db`.
- Decision: supabase-js lives only in the JS layer (`src/services/cloud`). Env: `EXPO_PUBLIC_SUPABASE_URL`, `EXPO_PUBLIC_SUPABASE_PUBLISHABLE_KEY`. Cloud schema per DATABASE_SCHEMA.md with RLS + pgTAP. Supabase CLI used as a dev dependency via `npx supabase` for local migrations/tests (requires a container runtime — not yet present on this machine).
- Open item (needs owner input): session storage adapter. Options from official docs: AsyncStorage (auth quickstart) or expo-sqlite localStorage (Expo quickstart). Recommendation: AsyncStorage — no second SQLite database in JS, matches the auth guide. Secure storage is not documented by Supabase and would need its own review.
- Consequences: Adds `@supabase/supabase-js`, `react-native-url-polyfill`, a storage adapter, and the `supabase` CLI (dev only) when M6 starts. No project or credentials are created by Claude.
- Validation: pgTAP RLS tests pass locally; sync tests pass; remote verification blocked until the owner provides a project URL and publishable key.

### ADR-009: App foundation — Expo Router, Zustand, npm, feature folders
- Status: accepted (owner brief 2026-12-18)
- Decision: Expo Router file routes in `src/app`, feature folders in `src/features`, Zustand only for app/UI state that is not owned by native (preferences cache, sync status, UI flags). The native tracking snapshot is mirrored into a store but the module remains authoritative. npm is the only package manager.
- Consequences: one lockfile (`package-lock.json`); `npx expo install` for SDK-aligned versions.

### ADR-010: Local outbox sync
- Status: proposed (implements the owner requirement "durable queue, exponential backoff, idempotency, explicit conflict resolution"; mechanism details await review)
- Date: 2026-12-18
- Decision: Kotlin inserts a `sync_outbox` row in the same SQLite transaction that completes or deletes a run. The JS SyncWorker drains the outbox only when signed in + backup enabled + online + app foregrounded, uploads via idempotent upserts keyed by the device run UUID, then calls `completeSync`. Failures: retryable (network/5xx/429) → exponential backoff with jitter (base 30 s, cap 6 h); auth 401 → one refresh then retry; permanent (403/RLS/validation) → parked and shown. Conflicts: activities immutable (insert-once, `ignoreDuplicates`), delete tombstones win, preferences last-writer-wins on `updated_at`.
- Alternatives: Kotlin WorkManager + HTTP client syncing directly — would need tokens in native and duplicates supabase-js auth handling; rejected for V1. JS-owned queue in a separate store — two sources of truth; rejected.
- Consequences: uploads happen only while the app is open; acceptable for V1 (backup, not real-time). Revisit with WorkManager if background upload becomes a requirement.
- Validation: unit tests for backoff/classification, worker tests with a fake transport (offline, duplicate, partial failure, sign-out), pgTAP for RLS.

---

## Implementation addenda — M3–M6 build (2026-12-18)
These record choices made while implementing. Items marked **FLAG** changed or extended an accepted ADR. **Owner approved all FLAG items on 2026-12-18** (ADR-004 addendum 2; ADR-003 addendum items 2–4). The parent ADRs 003, 005, 006 and 010 keep their own status above.

#### Owner decisions 2026-12-18 (after the M1–M6 build)
- **Auth:** Supabase Auth is confirmed. Auth integration (sign-in UI, session storage adapter, supabase-js transport) is **on hold until the owner says to start**; the ADR-008 storage choice stays open until then.
- **Credentials:** the owner provides the Supabase project URL + publishable key at the end of the project. Until then cloud code is built and tested against fakes only.
- **Docker:** not used for now, so the pgTAP/RLS tests stay unexecuted by decision (not by omission).
- **Testing target:** work on the `Pixel_3a_API_35` emulator until the Galaxy A27 is connected; emulator results are labelled "emulator" and never count as device validation.

#### ADR-004 addendum 2 — preferences owned by Kotlin (**FLAG — approved 2026-12-18**)
- ADR-004's text said user settings live in JS (`expo-sqlite/kv-store`) and are passed to native per command. Implemented instead: a single-row `preferences` table in the Kotlin database, read/written through `getPreferences`/`updatePreferences`.
- Why: the service must read voice/coaching toggles while JS is suspended (and after process death), toggles changed mid-run must reach the live run, and this avoids a second JS-side SQLite store plus a new dependency. One writer, one store.
- Consequence: JS caches preferences in Zustand (optimistic update, revert on failure). Reversal cost is low (one table, two commands).

#### ADR-004 addendum 3 — Room 3 does not enable foreign keys
- Verified from `room3-runtime` 3.0.3 classes: Room 3 issues `busy_timeout`, `journal_mode`, `synchronous`, but never `PRAGMA foreign_keys = ON`. `FitoraDatabase` wraps `AndroidSQLiteDriver` to enable it per connection, and every delete removes children explicitly so correctness does not depend on the pragma. KSP 2.2.10-2.0.2 + Room 3.0.3 compile in the real repo (`:fitora-tracking:testDebugUnitTest` green). Device-side migration/crash tests still pending.

#### ADR-003 addendum — service behaviour as implemented (**FLAG** items 2–4 — approved 2026-12-18)
1. `FusedLocationProviderClient`, `PRIORITY_HIGH_ACCURACY`, 1 s interval, `setWaitForAccurateLocation(true)`; `startForeground(..., FOREGROUND_SERVICE_TYPE_LOCATION)` on API 29+; `START_STICKY`. Start requires **precise** location — coarse-only would record nothing useful.
2. **Partial wake lock** while the service tracks (8 h safety timeout), so the 1 s engine tick, GPS no-fix detection and TTS keep running with the screen off. Battery cost must be measured on the A27.
3. **Recovery policy**: on a system restart of the sticky service in the same boot, with permission, the run resumes automatically if Android allows `startForeground`; a gap ≤ 3 min is counted as moving and bridged by a straight line (split marked `low_confidence`), longer gaps count as paused. Otherwise the run waits in `recovering` with an "Open Fitora to resume or finish" notification. Reboot gaps are always paused.
4. The ongoing notification offers **Pause/Resume only** — no Finish action — so a pocket tap can never end a run; finishing needs the in-app hold-to-finish.
5. Location keeps running while paused (GPS stays warm and the quality indicator stays honest); paused fixes are not stored.
- Not yet verified on a physical device. On Android 14+ a background sticky restart may be refused (`SecurityException`); that path is handled (falls back to `recovering`) but untested.

#### ADR-007 addendum — coaching as implemented
Deterministic policy in `coaching/CoachingPolicy.kt` with the PRD parameters (see API_CONTRACTS "Coaching reason codes"). TTS via `TextToSpeech` with `USAGE_ASSISTANCE_NAVIGATION_GUIDANCE` and per-utterance `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`; if focus is denied (e.g. a call) the line is skipped and recorded as `audio_focus_denied`, never queued late. Copy is factual (distance, split pace, GPS state) and a unit test bans physiological wording.

#### ADR-010 addendum — outbox as implemented
- Outbox rows are written only when `cloudBackupEnabled` is on; turning it on queues all local-only completed runs. Deleting a queued/synced run drops its upsert and queues a delete.
- Cloud delete is one RPC (`delete_activity`, security invoker) that writes a **per-user** tombstone and deletes the activity atomically; a trigger rejects re-upload of a tombstoned id. Per-user keys were chosen after noticing that a global tombstone key would let one account block another's ids.
- JS worker (`src/services/sync`) is single-flight, stops the batch on retryable/network errors, does not consume attempts on auth errors, parks invalid payloads, parks after 12 attempts. Unit-tested with a fake transport; the Supabase transport is not built yet (needs credentials + ADR-008 storage decision).

#### ADR-003/007 addendum — emulator-driven fixes (2026-12-18, `ALGORITHM_VERSION` 2)
Found while running the real app on the `Pixel_3a_API_35` emulator (emulator only, not device evidence). None changes an ADR's direction; recorded because they change stored data semantics.
1. **Re-anchoring after a wrong first fix.** The emulator delivered a stale first fix ~8,700 km away (±5 m claimed accuracy); every true fix after it failed the speed check against that anchor, so a whole run recorded 0.00 km. Rule: after `reanchorAfterConsistentFixes` (5) consecutive fixes that are implausible from the anchor but plausible *from each other* (`SampleFilter.plausibleStep`), the anchor is treated as the outlier — re-anchor on the latest fix, credit **no** distance for the jump, clear the pace window. A short burst (< 5) or scattered outliers never move the anchor. Same failure mode is possible on a phone after a cold start or a bad network fix.
2. **Stale current pace.** Fixes rejected as jitter never add pace points, so a runner who stopped without pausing kept seeing their last pace. Current pace is now withheld (`–:––`) when no distance-adding fix arrived for `paceStaleAfterMs` (8 s). Moving time still counts while standing — there is no auto-pause (by design; PRD).
3. **`EngineConfig.ALGORITHM_VERSION` = 2** for runs recorded with these rules (stored per run). `RunSummary.algorithmVersion` is now part of the native contract (additive; `contractVersion` stays 1) and the sync payload uploads the stored value instead of assuming 1; a non-positive-integer value fails payload validation.
4. **Resume asks for location again.** After a mid-run revoke the run waits in `recovering`; tapping Resume now runs the Android permission request first (and offers "Open settings" when it is permanently denied) instead of only showing an error. A user resume starts a fresh segment: the recovering gap is not counted as moving time (verified on the emulator against the logcat resume timestamp).
5. **Keep screen on** is applied with a window flag (`FLAG_KEEP_SCREEN_ON`) through a new additive module function `setKeepScreenOn(on)` — no permission, no wake lock, no new dependency (`expo-keep-awake` is only a transitive dependency of `expo` and was not added). JS holds it only on Active Run while the run is starting/running/degraded/paused and the preference is on; it is released on any other state and on unmount. Tracking never depends on it.

#### Tooling note — TypeScript 6 `types`
TypeScript 6.0.3 no longer auto-includes `@types/*`; `tsconfig.json` now lists `"types": ["jest"]` so test files type-check. (Before this, `tsc --noEmit` reported Jest globals as unresolved in every test file; fixed and re-verified with 0 errors.)

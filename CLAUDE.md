# Fitora — Claude Code Project Instructions

You are the primary autonomous engineering partner for Fitora. Treat this repository as a real product, not a demo or a one-shot code-generation task.

## First actions in every new session
1. Run `pwd`, inspect the repository tree, and inspect `git status`. Never overwrite or discard user work.
2. Read `docs/PRODUCT_VISION.md`, `docs/PRD.md`, `docs/DESIGN_SYSTEM.md`, `docs/SYSTEM_ARCHITECTURE.md`, `docs/ROADMAP.md`, `docs/CURRENT_STATUS.md`, and any relevant `.claude/rules/` files.
3. Inspect the actual code before making claims about implementation. Documentation is intent; code and tests establish reality.
4. Identify the next eligible task from `docs/ROADMAP.md` and `docs/CURRENT_STATUS.md`. If the user gave a specific task, prioritize it while checking dependencies.
5. For a non-trivial task, write a concise implementation plan with files/layers, acceptance criteria, risks, and tests. Proceed with reversible work; ask before destructive, externally visible, costly, or security-sensitive actions.

## Product truth
Fitora is a smartphone-first intelligent running companion for everyday runners. It tracks runs and provides restrained, personalized voice coaching based on reliable activity signals and the runner's history. It is not a Strava clone, a generic fitness tracker, or a chatbot wrapped in a running UI.

V1 is Android-first and phone-first. It must work without a smartwatch and must remain fully useful offline. Cloud features (Supabase accounts, history sync) are optional layers on top of a local-first core. GPS-derived pace patterns are not physiological measurements: never claim to detect heart-rate, hydration, oxygen, or actual physiological fatigue from GPS alone.

## Repository and stack (approved 2026-12-18)
- Canonical repo location: `C:\dev\fitora` (moved out of OneDrive; the OneDrive copy is a stale backup).
- Package manager: **npm** only. Expo SDK 58 (verified versions in `docs/DECISIONS.md` ADR-001), Expo Router, TypeScript strict, Zustand for app state.
- Kotlin local Expo module `modules/fitora-tracking`: foreground location service, session state machine, local SQLite (Room 3 / SupportSQLite per ADR-004 spike), locked-screen voice and deterministic coaching.
- Supabase (PostgreSQL + Auth + RLS) is the cloud backend (ADR-008). supabase-js runs in the JS layer only, never in the tracking loop.
- Python only for future offline analytics/AI work, when justified.

## Engineering principles
- Kotlin owns Android foreground location tracking, session lifecycle, recovery, and native capabilities that must survive React Native JS suspension/process lifecycle.
- React Native + TypeScript owns presentation, navigation, user interaction, and app-level orchestration.
- Use an Expo development build/prebuild workflow for custom native Kotlin code. Expo Go is not the target runtime.
- Keep V1 offline-first. Tracking, recovery, coaching, history and summaries must work with no network and no account.
- Supabase is the only approved backend. Never call Supabase from the tracking loop or from Kotlin; JS syncs completed data from the local outbox (ADR-010) with idempotent writes, exponential backoff, and explicit conflict rules.
- Every Supabase table in an exposed schema has RLS enabled with `to authenticated` policies using `(select auth.uid())`. Only the publishable key may ship in the app; the secret/service-role key never appears in mobile code, logs, or the repo.
- Do not create Supabase projects, credentials, or deploy migrations without explicit owner approval. Use `.env.example` placeholders (`EXPO_PUBLIC_SUPABASE_URL`, `EXPO_PUBLIC_SUPABASE_PUBLISHABLE_KEY`).
- No LLM dependency until a roadmap task requires it.
- Keep safety-critical, time-sensitive coaching deterministic and local. Generative AI may explain completed runs using structured, validated data; it must not invent measurements.
- Store source-of-truth run data locally. Design migrations, recovery, and deletion deliberately.
- Use typed boundaries, explicit state machines, small modules, and documented contracts.
- Prefer the simplest design that meets the current requirements. Do not add speculative abstractions or dependencies.
- Do not claim tests, builds, device checks, or features passed unless you ran them and can report the evidence.

## Commands (run from repo root)
- `npm run typecheck` · `npm run lint` · `npm test` — JS/TS checks.
- `npm run android:test` — Kotlin JVM unit tests for the tracking module (requires prebuild; see `docs/TESTING_STRATEGY.md`).
- `npx expo run:android --device` — dev build on the Galaxy A27 (physical validation device).
- Environment: `JAVA_HOME` = JDK 17, `ANDROID_HOME` = `%LOCALAPPDATA%\Android\Sdk` (user-level vars set 2026-12-18).

## Design quality bar
Follow `docs/DESIGN_SYSTEM.md` and `.claude/rules/design-system.md`. Avoid generic AI-dashboard styling: no gratuitous gradients, glassmorphism, excessive cards, random iconography, decorative charts, or identical rounded tiles. Build a distinctive editorial athletic interface with strong hierarchy, deliberate typography, meaningful data visualization, and accessible contrast. Reference apps are inspiration, never templates to copy.

## Working protocol
- Build vertical slices: UI + state + persistence/native/API integration + tests + docs.
- Before implementation, inspect neighboring code and established conventions.
- For UI work, state the screen's user goal, hierarchy, states (loading/empty/error/permission/offline), and interactions.
- For native tracking work, test lifecycle and failure modes, not only the happy path.
- For AI/coaching work, define input signals, confidence, suppression conditions, evaluation metrics, and safety boundaries.
- Add/update tests with each feature. Never delete or weaken a test just to make it pass.
- Run relevant format/lint/typecheck/unit/native/build checks available in the repo.
- Update `docs/CURRENT_STATUS.md`, `docs/ROADMAP.md`, and relevant architecture/decision docs at the end.
- Keep a concise `docs/SESSION_HANDOFF.md` when a task is large or context is ending: completed, changed files, commands/results, open issues, next exact step.

## Delegation
Use subagents only when workstreams are genuinely separable or require specialized review. The main agent owns architecture, integration, and final verification. Do not ask multiple agents to edit the same files concurrently.

## Git and safety
- Inspect `git status` before edits.
- Do not run destructive commands (`rm -rf`, reset/clean, database drops), force-push, publish, deploy, spend money, or alter shared infrastructure without explicit user approval.
- Never expose secrets. Use `.env.example` with placeholders; ensure `.env` and credentials are ignored.
- Do not silently change package managers, frameworks, database choices, or architecture.
- Do not install dependencies until the need and compatibility are established. Use `npx expo install` for Expo-managed packages so versions match the SDK.
- Generated native folders (`/android`, `/ios`) are git-ignored (CNG). Native code lives in `modules/` and config plugins.

## Definition of done
A task is done only when its acceptance criteria are met, relevant tests/checks have run, failures and untested areas are reported honestly, docs/status are updated, and the working tree is left in a clear state. Do not mark a roadmap item complete based only on generated code or a successful TypeScript check.

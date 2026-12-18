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

V1 is Android-first and phone-first. It must work without a smartwatch and should remain useful offline. GPS-derived pace patterns are not physiological measurements: never claim to detect heart-rate, hydration, oxygen, or actual physiological fatigue from GPS alone.

## Engineering principles
- Kotlin owns Android foreground location tracking, session lifecycle, recovery, and native capabilities that must survive React Native JS suspension/process lifecycle.
- React Native + TypeScript owns presentation, navigation, user interaction, and app-level orchestration.
- Use an Expo development build/prebuild workflow for custom native Kotlin code. Expo Go is not the target runtime.
- Keep V1 offline-first. Do not introduce a backend, accounts, cloud sync, or LLM dependency until a roadmap task requires it.
- Keep safety-critical, time-sensitive coaching deterministic and local. Generative AI may explain completed runs using structured, validated data; it must not invent measurements.
- Store source-of-truth run data locally. Design migrations, recovery, and deletion deliberately.
- Use typed boundaries, explicit state machines, small modules, and documented contracts.
- Prefer the simplest design that meets the current requirements. Do not add speculative abstractions or dependencies.
- Do not claim tests, builds, device checks, or features passed unless you ran them and can report the evidence.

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
- Do not install dependencies until the need and compatibility are established.

## Definition of done
A task is done only when its acceptance criteria are met, relevant tests/checks have run, failures and untested areas are reported honestly, docs/status are updated, and the working tree is left in a clear state. Do not mark a roadmap item complete based only on generated code or a successful TypeScript check.

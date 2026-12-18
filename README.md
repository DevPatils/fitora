# Fitora — Product & Claude Code Workflow

This package is the operating system for building Fitora with Claude Code. It contains the product definition, design direction, architecture, phased roadmap, project rules, reusable skills, and specialist subagent definitions.

## Integrate into an existing or new repository

1. Create/open your Fitora project directory.
2. Extract this package into the project root. The `CLAUDE.md` file must sit at the root, not inside an extra nested folder.
3. Review `docs/PRODUCT_VISION.md` and `docs/PRD.md`; adjust any product decisions you disagree with.
4. Initialize Git if this is a new project: `git init`.
5. Open a terminal in the project root and run `claude`.
6. Paste the first-session prompt from `docs/FIRST_SESSION_PROMPT.md`.
7. Let Claude inspect and validate the workflow package before scaffolding application code.

## What happens on later sessions?

Start Claude Code from the repository root. Claude Code automatically loads the root `CLAUDE.md` as project instructions. It should inspect current code and read the status/roadmap documents before acting. Use `/plan-feature`, `/design-screen`, `/build-feature`, `/test-feature`, `/review-code`, and `/release-check` as repeatable workflows.

## Important
- This is a workflow and specification package, not a prebuilt app.
- The initial architecture is a recommendation. Claude must validate current Expo/React Native/Android compatibility before implementation.
- V1 deliberately starts offline-first; backend and generative AI are later phases.
- Do not grant blanket permissions for destructive shell commands or deployments.

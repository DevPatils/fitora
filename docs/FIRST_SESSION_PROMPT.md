# First Claude Code Session — Copy/Paste Prompt

You are initializing the Fitora project workflow. Read the root `CLAUDE.md` and all relevant docs before acting.

Do NOT immediately generate the whole app.

First:
1. Inspect the current directory, repository, Git status, installed Node/npm/pnpm/yarn, Java, Android SDK, and available Android tooling. Do not install or modify anything yet.
2. Identify whether this is an empty repo or an existing project. Preserve all existing user work.
3. Verify current official compatibility requirements for Expo SDK, React Native, Expo Modules API, Kotlin, Android Gradle Plugin, Java, Android SDK, foreground service/location permissions, and Play policy. Prefer official documentation and record URLs plus date checked.
4. Compare the proposed architecture with current supported tooling. Identify any conflicts or outdated assumptions.
5. Create/update `docs/DECISIONS.md` with proposed ADRs for:
   - Expo SDK and development build strategy.
   - Kotlin native module approach.
   - Foreground service and location API approach.
   - Local persistence ownership and database choice.
   - Maps provider or defer maps.
   - Testing approach.
6. Review the PRD and design system for contradictions or missing acceptance criteria.
7. Create a concise Phase 0 implementation plan with dependencies, risks, and verification commands.
8. Update `docs/CURRENT_STATUS.md` and `docs/SESSION_HANDOFF.md`.

Do not scaffold application code until you have presented the findings and proposed ADRs for approval. Do not guess package versions. Do not claim a device test was performed unless a physical device was used.

At the end, report:
- Repository state.
- Toolchain findings.
- Compatibility findings with official sources.
- Decisions needing my approval.
- Exact next command/task.

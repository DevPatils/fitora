---
name: design-screen
description: Design or implement a Fitora screen consistently.
---

Read PRD, DESIGN_SYSTEM.md, UI_REFERENCE_BOARD.md, and frontend/design rules. Identify the screen's primary user goal, hierarchy, content, interactions, and states. If references are needed, research official/current screenshots or user-provided references; record source and design principles, do not copy. Implement with tokens and primitives from `src/design/` rather than one-off styling; only use colour pairs listed as passing in DESIGN_SYSTEM.md's contrast table. Include loading, empty, error, permission, offline, and signed-out/sync states where relevant (sync status must never imply data is lost when offline). Check accessibility (labels, large text, 48dp targets), outdoor readability, and actual device dimensions. Do not use placeholder charts or fake metrics as production content; development fixtures must be visibly labelled.

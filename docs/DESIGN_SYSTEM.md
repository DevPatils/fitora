# Fitora — Design System

## Art direction
Editorial athletic utility: premium, grounded, energetic, and functional. Think running-club field notes meets a well-designed performance instrument. Avoid generic AI SaaS styling.

## Proposed palette (initial; validate contrast before shipping)
- Forest / primary dark: `#111C18`
- Chalk / primary light: `#F3F0E7`
- Citron / signature accent: `#D7F36B`
- Sage / secondary: `#87958A`
- Coral / sparing alert accent: `#E56B4A`
- Ink / text on light: `#18211C`
- Muted / secondary text on light: `#657168`

Dark and light surfaces can coexist in a considered system. Do not use every color in every screen. Citron is a recognizable accent, not a background for every card. Coral is reserved for meaningful alerts, not decoration.

## Typography
- Use a distinctive, highly legible sans-serif family available under an appropriate license.
- Pair expressive display weights with restrained body typography.
- Use tabular numerals for pace, distance, duration, and splits.
- Keep labels concise and readable outdoors.
- Avoid overly futuristic or sci-fi fonts.

## Layout and hierarchy
- Prefer editorial composition, clear alignment, deliberate whitespace, and strong type hierarchy.
- Active run screen: metrics first, route secondary, controls unmistakable.
- Use cards only when grouping meaningfully improves comprehension.
- Avoid a grid of identical rounded rectangles.
- Avoid excessive pills, badges, floating panels, and nested surfaces.
- Use consistent spacing tokens and a small radius scale; not everything needs rounded corners.

## Data visualization
- Every chart must answer a question.
- Label units and axes; use consistent colors and explain split/pace direction.
- Do not smooth away meaningful anomalies without indicating smoothing.
- Show missing/low-confidence data honestly.
- Route maps should be legible and support the run story, not be decorative wallpaper.

## Motion
- Use subtle transitions for state changes and feedback.
- Avoid constant pulsing, floating, parallax, and decorative animation.
- Respect reduced-motion preferences.
- Active run controls must remain stable and predictable.

## Voice and copy
- Calm, concise, encouraging, non-judgmental.
- Avoid toxic positivity, guilt, gamified pressure, or claims that the app knows how the runner feels.
- Example: “Your pace has eased over the last few minutes. Settle into a comfortable rhythm.”
- Avoid: “You're exhausted”, “Push harder”, or “Your body is failing”.

## Accessibility
- Meet WCAG contrast targets where applicable.
- Do not communicate status by color alone.
- Large touch targets, clear focus states, screen-reader labels, dynamic text support.
- Test in bright outdoor conditions.

## Design review checklist
- Does this look like a coherent Fitora product rather than a generated template?
- Is the primary task immediately obvious?
- Is each visual element meaningful?
- Are hierarchy, spacing, type, and color intentional?
- Are empty/loading/error/offline/permission states designed?
- Does the active-run UI work at a glance?
- Are metrics and units accurate?
- Is accessibility considered?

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

## Implemented tokens (2026-12-18, `src/design/tokens.ts`)
Contrast computed with the WCAG 2.x formula and asserted by `src/design/__tests__/contrast.test.ts` (every text pair ≥ 4.5:1).

| Pair (text on background) | Ratio | Use |
|---|---|---|
| ink `#18211C` on chalk `#F3F0E7` | 14.48 | light text |
| sageDeep `#56625A` on chalk | 5.60 | light muted text (replaces proposed `#657168`, which measures **4.48** — fails AA) |
| citronDeep `#4C5A0C` on chalk | 6.64 | light accent text |
| coralDeep `#A8402A` on chalk | 5.37 | light alert text |
| forest `#111C18` on citron `#D7F36B` | 14.07 | label on accent fill (primary button) |
| chalk on forest | 15.32 | dark text (Active Run) |
| sage `#87958A` on forest | 5.57 | dark muted text |
| sage on forestRaised `#1B2A24` | 4.77 | dark muted on raised surface |
| citron on forest | 14.07 | dark accent text |
| coral `#E56B4A` on forest | 5.43 | dark alert text |

Forbidden as text (asserted in tests): citron on chalk (1.09), sage on chalk (2.75), coral on chalk (2.82). The bright accents are for dark surfaces or fills only.

- Active Run is always dark (forest) regardless of system theme: highest outdoor contrast for the hero metric and no flash when the screen wakes.
- Type: Barlow Condensed 600/700 for metrics and headlines, Barlow 400/500/600 for body (SIL OFL via `@expo-google-fonts`). Tabular numerals on all metrics. Hero metric 96–128 pt with `maxFontSizeMultiplier` 1.3 so large text does not break the layout; body text scales freely.
- Touch: minimum 48 dp; Active Run controls 72 dp. Finish is hold-to-confirm (1.2 s) with a double-tap alternative for screen readers.
- Navigation: typographic tab bar (no icon set); a top rule marks the active tab.
- Route preview: SVG trace with start dot and finish square, no basemap (ADR-005).
- Brand assets: `assets/images/*` are still the Expo template placeholders — replace before any external build.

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

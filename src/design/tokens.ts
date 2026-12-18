/**
 * Fitora design tokens. Every text/background pair used in the app must appear in
 * `CONTRAST_PAIRS` (verified by src/design/__tests__/contrast-test.ts against WCAG 2.x).
 * Base palette from docs/DESIGN_SYSTEM.md; "deep" variants are accessible alternatives for
 * text on light surfaces where the base accent fails contrast (computed 2026-12-18).
 */
export const palette = {
  forest: '#111C18',
  forestRaised: '#1B2A24',
  forestRule: '#33443C',
  chalk: '#F3F0E7',
  chalkRaised: '#FBFAF5',
  chalkSunk: '#E8E4D8',
  chalkRule: '#CFC9B8',
  ink: '#18211C',
  citron: '#D7F36B',
  citronDeep: '#4C5A0C',
  sage: '#87958A',
  sageDeep: '#56625A',
  coral: '#E56B4A',
  coralDeep: '#A8402A',
} as const;

export type ColorScheme = 'light' | 'dark';

export interface SemanticColors {
  background: string;
  surface: string;
  surfaceSunk: string;
  rule: string;
  text: string;
  textMuted: string;
  accent: string; // accent used as text/icon on `background`
  accentFill: string; // accent used as a fill behind `onAccentFill`
  onAccentFill: string;
  alert: string; // alert text/icon on `background`
  focus: string;
}

export const colors: Record<ColorScheme, SemanticColors> = {
  light: {
    background: palette.chalk,
    surface: palette.chalkRaised,
    surfaceSunk: palette.chalkSunk,
    rule: palette.chalkRule,
    text: palette.ink,
    textMuted: palette.sageDeep,
    accent: palette.citronDeep,
    accentFill: palette.citron,
    onAccentFill: palette.forest,
    alert: palette.coralDeep,
    focus: palette.citronDeep,
  },
  dark: {
    background: palette.forest,
    surface: palette.forestRaised,
    surfaceSunk: palette.forest,
    rule: palette.forestRule,
    text: palette.chalk,
    textMuted: palette.sage,
    accent: palette.citron,
    accentFill: palette.citron,
    onAccentFill: palette.forest,
    alert: palette.coral,
    focus: palette.citron,
  },
};

/** Text-bearing pairs that must pass ≥ 4.5:1 (normal text). */
export const CONTRAST_PAIRS: { name: string; fg: string; bg: string; min: number }[] = [
  ...(['light', 'dark'] as const).flatMap((s) => {
    const c = colors[s];
    return [
      { name: `${s} text/background`, fg: c.text, bg: c.background, min: 4.5 },
      { name: `${s} text/surface`, fg: c.text, bg: c.surface, min: 4.5 },
      { name: `${s} muted/background`, fg: c.textMuted, bg: c.background, min: 4.5 },
      { name: `${s} muted/surface`, fg: c.textMuted, bg: c.surface, min: 4.5 },
      { name: `${s} accent/background`, fg: c.accent, bg: c.background, min: 4.5 },
      { name: `${s} onAccentFill/accentFill`, fg: c.onAccentFill, bg: c.accentFill, min: 4.5 },
      { name: `${s} alert/background`, fg: c.alert, bg: c.background, min: 4.5 },
    ];
  }),
];

/** Pairs that are deliberately forbidden for text (documented failures). */
export const FORBIDDEN_TEXT_PAIRS = [
  { name: 'citron on chalk', fg: palette.citron, bg: palette.chalk },
  { name: 'sage on chalk', fg: palette.sage, bg: palette.chalk },
  { name: 'coral on chalk', fg: palette.coral, bg: palette.chalk },
];

export const space = { xxs: 2, xs: 4, sm: 8, md: 12, lg: 16, xl: 24, xxl: 32, xxxl: 48 } as const;
export const radius = { none: 0, sm: 4, md: 8, pill: 999 } as const;
/** Minimum touch target (Android guidance 48dp); run controls use the larger size. */
export const touch = { min: 48, runControl: 72 } as const;

export const fonts = {
  display: 'BarlowCondensed_700Bold',
  displayMedium: 'BarlowCondensed_600SemiBold',
  body: 'Barlow_400Regular',
  bodyMedium: 'Barlow_500Medium',
  bodySemiBold: 'Barlow_600SemiBold',
} as const;

/** Type scale. Metric sizes are large and condensed for glanceability while running. */
export const type = {
  metricHero: { fontFamily: fonts.display, fontSize: 96, lineHeight: 96, letterSpacing: -1 },
  metricLarge: { fontFamily: fonts.display, fontSize: 56, lineHeight: 58 },
  metric: { fontFamily: fonts.displayMedium, fontSize: 32, lineHeight: 36 },
  headline: { fontFamily: fonts.display, fontSize: 40, lineHeight: 42, letterSpacing: -0.5 },
  title: { fontFamily: fonts.displayMedium, fontSize: 24, lineHeight: 28 },
  label: { fontFamily: fonts.bodySemiBold, fontSize: 12, lineHeight: 16, letterSpacing: 1.2 },
  body: { fontFamily: fonts.body, fontSize: 16, lineHeight: 22 },
  bodyStrong: { fontFamily: fonts.bodySemiBold, fontSize: 16, lineHeight: 22 },
  caption: { fontFamily: fonts.body, fontSize: 13, lineHeight: 18 },
} as const;

export type TypeVariant = keyof typeof type;

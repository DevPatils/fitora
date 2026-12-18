import { Text as RNText, type TextProps as RNTextProps, type TextStyle } from 'react-native';

import { useColors } from './theme';
import { type, type TypeVariant } from './tokens';

type Tone = 'default' | 'muted' | 'accent' | 'alert' | 'onAccent';

export interface TextProps extends RNTextProps {
  variant?: TypeVariant;
  tone?: Tone;
  /** Tabular numerals for metrics so digits do not shift while updating. */
  numeric?: boolean;
  uppercase?: boolean;
}

export function Text({ variant = 'body', tone = 'default', numeric, uppercase, style, ...rest }: TextProps) {
  const c = useColors();
  const color = { default: c.text, muted: c.textMuted, accent: c.accent, alert: c.alert, onAccent: c.onAccentFill }[tone];
  const base: TextStyle = {
    ...type[variant],
    color,
    ...(numeric ? { fontVariant: ['tabular-nums'] } : null),
    ...(uppercase || variant === 'label' ? { textTransform: 'uppercase' } : null),
  };
  // maxFontSizeMultiplier keeps hero metrics on screen under very large text while still scaling.
  const max = variant === 'metricHero' || variant === 'metricLarge' ? 1.3 : undefined;
  return <RNText maxFontSizeMultiplier={max} {...rest} style={[base, style]} />;
}

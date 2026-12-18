import { useEffect, useState, type ReactNode } from 'react';
import {
  AccessibilityInfo,
  ActivityIndicator,
  Animated,
  Easing,
  Pressable,
  ScrollView,
  StyleSheet,
  View,
  type StyleProp,
  type ViewStyle,
} from 'react-native';
import { SafeAreaView, type Edge } from 'react-native-safe-area-context';

import { Text } from './Text';
import { useColors } from './theme';
import { radius, space, touch } from './tokens';

export function Screen({
  children,
  scroll = true,
  edges = ['top'],
  contentStyle,
}: {
  children: ReactNode;
  scroll?: boolean;
  edges?: Edge[];
  contentStyle?: StyleProp<ViewStyle>;
}) {
  const c = useColors();
  const inner = [{ paddingHorizontal: space.lg, paddingBottom: space.xxl }, contentStyle];
  return (
    <SafeAreaView edges={edges} style={{ flex: 1, backgroundColor: c.background }}>
      {scroll ? (
        <ScrollView contentContainerStyle={inner} keyboardShouldPersistTaps="handled">
          {children}
        </ScrollView>
      ) : (
        <View style={[{ flex: 1 }, inner]}>{children}</View>
      )}
    </SafeAreaView>
  );
}

/** Hairline rule — Fitora separates content with rules and space, not stacks of cards. */
export function Rule({ strong, style }: { strong?: boolean; style?: StyleProp<ViewStyle> }) {
  const c = useColors();
  return <View style={[{ height: strong ? 2 : StyleSheet.hairlineWidth, backgroundColor: strong ? c.text : c.rule }, style]} />;
}

export function SectionLabel({ children, right }: { children: string; right?: ReactNode }) {
  return (
    <View style={{ flexDirection: 'row', alignItems: 'baseline', justifyContent: 'space-between', marginTop: space.xl, marginBottom: space.sm }}>
      <Text variant="label" tone="muted" accessibilityRole="header">
        {children}
      </Text>
      {right}
    </View>
  );
}

/** Label over value with optional unit. */
export function Stat({
  label,
  value,
  unit,
  size = 'metric',
  accessibilityLabel,
}: {
  label: string;
  value: string;
  unit?: string;
  size?: 'metric' | 'metricLarge' | 'title';
  accessibilityLabel?: string;
}) {
  return (
    <View accessible accessibilityLabel={accessibilityLabel ?? `${label} ${value} ${unit ?? ''}`.trim()}>
      <Text variant="label" tone="muted">
        {label}
      </Text>
      <View style={{ flexDirection: 'row', alignItems: 'baseline', gap: space.xs }}>
        <Text variant={size} numeric>
          {value}
        </Text>
        {unit ? (
          <Text variant="caption" tone="muted">
            {unit}
          </Text>
        ) : null}
      </View>
    </View>
  );
}

type ButtonKind = 'primary' | 'secondary' | 'quiet' | 'danger';

export function Button({
  label,
  onPress,
  kind = 'primary',
  disabled,
  busy,
  size = 'regular',
  accessibilityHint,
  style,
}: {
  label: string;
  onPress: () => void;
  kind?: ButtonKind;
  disabled?: boolean;
  busy?: boolean;
  size?: 'regular' | 'large';
  accessibilityHint?: string;
  style?: StyleProp<ViewStyle>;
}) {
  const c = useColors();
  const height = size === 'large' ? touch.runControl : touch.min;
  const bg = kind === 'primary' ? c.accentFill : 'transparent';
  const border = kind === 'secondary' ? c.text : kind === 'danger' ? c.alert : 'transparent';
  const tone = kind === 'primary' ? 'onAccent' : kind === 'danger' ? 'alert' : 'default';
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityHint={accessibilityHint}
      accessibilityState={{ disabled: !!disabled || !!busy, busy: !!busy }}
      disabled={disabled || busy}
      onPress={onPress}
      style={({ pressed }) => [
        {
          minHeight: height,
          paddingHorizontal: space.xl,
          borderRadius: radius.sm,
          backgroundColor: bg,
          borderWidth: kind === 'secondary' || kind === 'danger' ? 2 : 0,
          borderColor: border,
          alignItems: 'center',
          justifyContent: 'center',
          opacity: disabled ? 0.45 : pressed ? 0.8 : 1,
        },
        style,
      ]}
    >
      {busy ? (
        <ActivityIndicator color={kind === 'primary' ? c.onAccentFill : c.text} />
      ) : (
        <Text variant={size === 'large' ? 'title' : 'bodyStrong'} tone={tone} uppercase={size === 'large'}>
          {label}
        </Text>
      )}
    </Pressable>
  );
}

/**
 * Press-and-hold control for irreversible actions (Finish run). Prevents accidental
 * termination (PRD). Screen-reader users get a standard double-tap action instead, because
 * a timed hold is not accessible with TalkBack.
 */
export function HoldToConfirmButton({
  label,
  holdingLabel,
  onConfirm,
  holdMs = 1200,
  disabled,
}: {
  label: string;
  holdingLabel: string;
  onConfirm: () => void;
  holdMs?: number;
  disabled?: boolean;
}) {
  const c = useColors();
  const [progress] = useState(() => new Animated.Value(0));
  const [holding, setHolding] = useState(false);
  const [screenReader, setScreenReader] = useState(false);
  useEffect(() => {
    void AccessibilityInfo.isScreenReaderEnabled().then(setScreenReader);
    const sub = AccessibilityInfo.addEventListener('screenReaderChanged', setScreenReader);
    return () => sub.remove();
  }, []);

  const begin = () => {
    setHolding(true);
    Animated.timing(progress, { toValue: 1, duration: holdMs, easing: Easing.linear, useNativeDriver: false }).start(({ finished }) => {
      setHolding(false);
      progress.setValue(0);
      if (finished) onConfirm();
    });
  };
  const cancel = () => {
    progress.stopAnimation();
    progress.setValue(0);
    setHolding(false);
  };

  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityHint={screenReader ? 'Double tap to finish the run' : `Press and hold for ${Math.round(holdMs / 100) / 10} seconds`}
      accessibilityState={{ disabled: !!disabled }}
      disabled={disabled}
      onPress={screenReader ? onConfirm : undefined}
      onPressIn={screenReader ? undefined : begin}
      onPressOut={screenReader ? undefined : cancel}
      style={{
        minHeight: touch.runControl,
        borderRadius: radius.sm,
        borderWidth: 2,
        borderColor: c.text,
        overflow: 'hidden',
        justifyContent: 'center',
        alignItems: 'center',
        opacity: disabled ? 0.45 : 1,
      }}
    >
      <Animated.View
        pointerEvents="none"
        style={{
          ...StyleSheet.absoluteFill,
          backgroundColor: c.text,
          width: progress.interpolate({ inputRange: [0, 1], outputRange: ['0%', '100%'] }),
        }}
      />
      <Text variant="title" uppercase style={{ color: holding ? c.background : c.text }}>
        {holding ? holdingLabel : label}
      </Text>
    </Pressable>
  );
}

/** Inline notice for errors/permission/offline states. Not colour-only: always has a title. */
export function Notice({
  title,
  body,
  tone = 'default',
  action,
}: {
  title: string;
  body?: string;
  tone?: 'default' | 'alert';
  action?: { label: string; onPress: () => void };
}) {
  const c = useColors();
  return (
    <View
      accessibilityRole={tone === 'alert' ? 'alert' : undefined}
      style={{ borderLeftWidth: 3, borderLeftColor: tone === 'alert' ? c.alert : c.accent, paddingLeft: space.md, paddingVertical: space.xs, gap: space.xs }}
    >
      <Text variant="bodyStrong" tone={tone === 'alert' ? 'alert' : 'default'}>
        {title}
      </Text>
      {body ? <Text tone="muted">{body}</Text> : null}
      {action ? (
        <Pressable accessibilityRole="button" onPress={action.onPress} hitSlop={12} style={{ minHeight: touch.min, justifyContent: 'center' }}>
          <Text variant="bodyStrong" tone="accent" style={{ textDecorationLine: 'underline' }}>
            {action.label}
          </Text>
        </Pressable>
      ) : null}
    </View>
  );
}

/** Visible marker whenever demo fixtures are on screen (frontend rule: never disguise mocks). */
export function DemoBanner() {
  const c = useColors();
  return (
    <View
      accessibilityRole="text"
      accessibilityLabel="Demo data. Native tracking is not available in this build."
      style={{ backgroundColor: c.surfaceSunk, paddingVertical: space.xs, paddingHorizontal: space.md, marginTop: space.sm, borderRadius: radius.sm }}
    >
      <Text variant="label" tone="muted">
        Demo data · native tracking unavailable in this build
      </Text>
    </View>
  );
}

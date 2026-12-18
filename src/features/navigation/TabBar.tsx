import type { BottomTabBarProps } from 'expo-router/js-tabs';
import { Pressable, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { Text } from '@/design/Text';
import { useColors } from '@/design/theme';
import { space, touch } from '@/design/tokens';

/**
 * Typographic tab bar: words, not a generic icon set (design rule). The active tab is
 * marked by weight, colour and a top rule — never colour alone.
 */
export function TabBar({ state, descriptors, navigateToTab }: BottomTabBarProps) {
  const c = useColors();
  const insets = useSafeAreaInsets();
  return (
    <View
      accessibilityRole="tablist"
      style={{ flexDirection: 'row', backgroundColor: c.background, borderTopWidth: 1, borderTopColor: c.rule, paddingBottom: insets.bottom }}
    >
      {state.routes.map((route, index) => {
        const focused = state.index === index;
        const label = descriptors[route.key]?.options.title ?? route.name;
        return (
          <Pressable
            key={route.key}
            accessibilityRole="tab"
            accessibilityState={{ selected: focused }}
            accessibilityLabel={label}
            onPress={() => {
              if (!focused) navigateToTab(route.key);
            }}
            style={{ flex: 1, minHeight: touch.min + space.sm, justifyContent: 'center', paddingHorizontal: space.lg }}
          >
            <View style={{ height: 3, backgroundColor: focused ? c.text : 'transparent', marginBottom: space.sm, width: 24 }} />
            <Text variant="label" tone={focused ? 'default' : 'muted'} style={{ fontSize: 13 }}>
              {label}
            </Text>
          </Pressable>
        );
      })}
    </View>
  );
}

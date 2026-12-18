import { BarlowCondensed_600SemiBold } from '@expo-google-fonts/barlow-condensed/600SemiBold';
import { BarlowCondensed_700Bold } from '@expo-google-fonts/barlow-condensed/700Bold';
import { Barlow_400Regular } from '@expo-google-fonts/barlow/400Regular';
import { Barlow_500Medium } from '@expo-google-fonts/barlow/500Medium';
import { Barlow_600SemiBold } from '@expo-google-fonts/barlow/600SemiBold';
import { useFonts } from 'expo-font';
import { Stack, type ErrorBoundaryProps } from 'expo-router';
import * as SplashScreen from 'expo-splash-screen';
import { StatusBar } from 'expo-status-bar';
import { useEffect } from 'react';
import { View } from 'react-native';
import { SafeAreaProvider } from 'react-native-safe-area-context';

import { Text } from '@/design/Text';
import { Button } from '@/design/primitives';
import { useColors, useScheme } from '@/design/theme';
import { space } from '@/design/tokens';
import { createLogger } from '@/lib/logger';
import { useTrackingEvents } from '@/services/tracking/useTrackingEvents';
import { usePreferencesStore } from '@/state/preferencesStore';

void SplashScreen.preventAutoHideAsync();
const log = createLogger('app');

export function ErrorBoundary({ error, retry }: ErrorBoundaryProps) {
  log.error('Unhandled render error', { message: error.message });
  return (
    <View style={{ flex: 1, justifyContent: 'center', padding: space.xl, gap: space.lg, backgroundColor: '#F3F0E7' }}>
      <Text variant="headline">Something broke on this screen.</Text>
      <Text tone="muted">Any run in progress keeps recording in the background — tracking does not depend on this screen.</Text>
      <Button label="Try again" onPress={() => void retry()} />
    </View>
  );
}

export default function RootLayout() {
  const [fontsLoaded, fontError] = useFonts({
    Barlow_400Regular,
    Barlow_500Medium,
    Barlow_600SemiBold,
    BarlowCondensed_600SemiBold,
    BarlowCondensed_700Bold,
  });
  const scheme = useScheme();
  const c = useColors();
  useTrackingEvents();
  const loadPreferences = usePreferencesStore((s) => s.load);

  useEffect(() => {
    void loadPreferences();
  }, [loadPreferences]);

  useEffect(() => {
    if (fontError) log.warn('Font load failed; using system font', { message: fontError.message });
    if (fontsLoaded || fontError) void SplashScreen.hideAsync();
  }, [fontsLoaded, fontError]);

  if (!fontsLoaded && !fontError) return null;

  return (
    <SafeAreaProvider>
      <StatusBar style={scheme === 'dark' ? 'light' : 'dark'} />
      <Stack screenOptions={{ headerShown: false, contentStyle: { backgroundColor: c.background } }}>
        <Stack.Screen name="(tabs)" />
        <Stack.Screen name="run" options={{ presentation: 'fullScreenModal', gestureEnabled: false, animation: 'fade' }} />
        <Stack.Screen name="activity/[id]" options={{ animation: 'slide_from_right' }} />
      </Stack>
    </SafeAreaProvider>
  );
}

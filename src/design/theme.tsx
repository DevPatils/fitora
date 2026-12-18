import { createContext, useContext, type ReactNode } from 'react';
import { useColorScheme } from 'react-native';

import { colors, type ColorScheme, type SemanticColors } from './tokens';

const ForcedScheme = createContext<ColorScheme | null>(null);

/** Forces a scheme for a subtree (Active Run is always dark for glanceability). */
export function SchemeOverride({ scheme, children }: { scheme: ColorScheme; children: ReactNode }) {
  return <ForcedScheme.Provider value={scheme}>{children}</ForcedScheme.Provider>;
}

export function useScheme(): ColorScheme {
  const forced = useContext(ForcedScheme);
  const system = useColorScheme();
  return forced ?? (system === 'dark' ? 'dark' : 'light');
}

export function useColors(): SemanticColors {
  return colors[useScheme()];
}

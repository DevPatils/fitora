/**
 * Supabase public configuration (ADR-008). Only the project URL and the PUBLISHABLE key may
 * ever be read here — never a secret/service-role key. Values come from `.env` (git-ignored);
 * `.env.example` documents the names. Returns null until the owner provides real values.
 */
export interface CloudConfig {
  url: string;
  publishableKey: string;
}

const PLACEHOLDER = /your-project|placeholder|^$/i;

export function readCloudConfig(env: Record<string, string | undefined> = process.env): CloudConfig | null {
  const url = env.EXPO_PUBLIC_SUPABASE_URL ?? '';
  const publishableKey = env.EXPO_PUBLIC_SUPABASE_PUBLISHABLE_KEY ?? '';
  if (PLACEHOLDER.test(url) || PLACEHOLDER.test(publishableKey)) return null;
  if (!/^https:\/\//.test(url)) return null;
  if (/^sb_secret_/.test(publishableKey) || /service_role/i.test(publishableKey)) {
    throw new Error('Refusing to use a secret/service-role key in the mobile app. Use the publishable key.');
  }
  return { url, publishableKey };
}

import { readCloudConfig } from '../config';

describe('readCloudConfig', () => {
  it('returns null for missing or placeholder values', () => {
    expect(readCloudConfig({})).toBeNull();
    expect(readCloudConfig({ EXPO_PUBLIC_SUPABASE_URL: 'https://your-project.supabase.co', EXPO_PUBLIC_SUPABASE_PUBLISHABLE_KEY: 'sb_publishable_placeholder' })).toBeNull();
    expect(readCloudConfig({ EXPO_PUBLIC_SUPABASE_URL: 'http://insecure.example', EXPO_PUBLIC_SUPABASE_PUBLISHABLE_KEY: 'sb_publishable_abc' })).toBeNull();
  });

  it('accepts a publishable key', () => {
    expect(readCloudConfig({ EXPO_PUBLIC_SUPABASE_URL: 'https://abc.supabase.co', EXPO_PUBLIC_SUPABASE_PUBLISHABLE_KEY: 'sb_publishable_abc' })).toEqual({
      url: 'https://abc.supabase.co',
      publishableKey: 'sb_publishable_abc',
    });
  });

  it('refuses a secret key in the mobile bundle', () => {
    expect(() => readCloudConfig({ EXPO_PUBLIC_SUPABASE_URL: 'https://abc.supabase.co', EXPO_PUBLIC_SUPABASE_PUBLISHABLE_KEY: 'sb_secret_xyz' })).toThrow(/secret/);
  });
});

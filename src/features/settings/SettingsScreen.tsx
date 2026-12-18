import Constants from 'expo-constants';
import { Alert, Linking, Pressable, Switch, View } from 'react-native';

import { Text } from '@/design/Text';
import { Button, Notice, Rule, Screen, SectionLabel } from '@/design/primitives';
import { useColors } from '@/design/theme';
import { radius, space, touch } from '@/design/tokens';
import { readCloudConfig } from '@/services/cloud/config';
import { useTrackingStore } from '@/services/tracking/trackingStore';
import { usePreferencesStore } from '@/state/preferencesStore';
import { useRunsStore } from '@/state/runsStore';
import { CONTRACT_VERSION, type Preferences, type Units } from '@fitora/tracking';

function ToggleRow({ label, detail, value, onChange, disabled }: { label: string; detail?: string; value: boolean; onChange: (v: boolean) => void; disabled?: boolean }) {
  const c = useColors();
  return (
    <View style={{ flexDirection: 'row', alignItems: 'center', minHeight: touch.min + space.md, gap: space.md, opacity: disabled ? 0.5 : 1 }}>
      <View style={{ flex: 1 }}>
        <Text variant="bodyStrong">{label}</Text>
        {detail ? <Text variant="caption" tone="muted">{detail}</Text> : null}
      </View>
      <Switch
        accessibilityLabel={label}
        value={value}
        disabled={disabled}
        onValueChange={onChange}
        trackColor={{ false: c.rule, true: c.text }}
        thumbColor={value ? c.accentFill : c.surface}
      />
    </View>
  );
}

function UnitsControl({ value, onChange }: { value: Units; onChange: (u: Units) => void }) {
  const c = useColors();
  const options: { key: Units; label: string }[] = [
    { key: 'metric', label: 'Kilometres' },
    { key: 'imperial', label: 'Miles' },
  ];
  return (
    <View accessibilityRole="radiogroup" style={{ flexDirection: 'row', borderWidth: 2, borderColor: c.text, borderRadius: radius.sm, overflow: 'hidden' }}>
      {options.map((o) => {
        const selected = o.key === value;
        return (
          <Pressable
            key={o.key}
            accessibilityRole="radio"
            accessibilityState={{ selected }}
            onPress={() => onChange(o.key)}
            style={{ flex: 1, minHeight: touch.min, alignItems: 'center', justifyContent: 'center', backgroundColor: selected ? c.text : 'transparent' }}
          >
            <Text variant="bodyStrong" style={{ color: selected ? c.background : c.text }}>
              {o.label}
            </Text>
          </Pressable>
        );
      })}
    </View>
  );
}

export function SettingsScreen() {
  const { prefs, update, error } = usePreferencesStore();
  const isDemo = useTrackingStore((s) => s.isDemo);
  const removeAll = useRunsStore((s) => s.removeAll);
  let cloud: ReturnType<typeof readCloudConfig> = null;
  let cloudError: string | null = null;
  try {
    cloud = readCloudConfig();
  } catch (e) {
    cloudError = e instanceof Error ? e.message : String(e);
  }
  const set = (patch: Partial<Omit<Preferences, 'updatedAtMs'>>) => void update(patch);

  const confirmDeleteAll = () =>
    Alert.alert('Delete all runs?', 'Every run, split and route on this phone will be deleted, along with any backups. This cannot be undone.', [
      { text: 'Cancel', style: 'cancel' },
      { text: 'Delete everything', style: 'destructive', onPress: () => void removeAll() },
    ]);

  return (
    <Screen>
      <Text variant="headline" accessibilityRole="header" style={{ marginTop: space.lg }}>
        Settings
      </Text>
      {error ? <Notice tone="alert" title="Could not save that change" body="Your previous setting was kept." /> : null}

      <SectionLabel>Units</SectionLabel>
      <UnitsControl value={prefs.units} onChange={(units) => set({ units })} />
      <Text variant="caption" tone="muted" style={{ marginTop: space.sm }}>
        Applies to new runs and how past runs are shown. Splits follow the unit chosen when the run started.
      </Text>

      <SectionLabel>Voice</SectionLabel>
      <Rule />
      <ToggleRow label="Voice announcements" detail="Spoken through your headphones, even with the screen locked" value={prefs.voiceEnabled} onChange={(v) => set({ voiceEnabled: v })} />
      <Rule />
      <ToggleRow label={prefs.units === 'imperial' ? 'Mile splits' : 'Kilometre splits'} detail="Time and pace at each split, once" value={prefs.milestonesEnabled} disabled={!prefs.voiceEnabled} onChange={(v) => set({ milestonesEnabled: v })} />
      <Rule />
      <ToggleRow
        label="Pacing notes"
        detail="Occasional, only when your pace changes clearly for a sustained stretch and GPS is reliable"
        value={prefs.adaptiveCoachingEnabled}
        disabled={!prefs.voiceEnabled}
        onChange={(v) => set({ adaptiveCoachingEnabled: v })}
      />

      <SectionLabel>During a run</SectionLabel>
      <Rule />
      <ToggleRow label="Keep screen on" detail="Tracking continues with the screen off either way" value={prefs.keepScreenOn} onChange={(v) => set({ keepScreenOn: v })} />

      <SectionLabel>Backup</SectionLabel>
      <Rule />
      {cloudError ? (
        <Notice tone="alert" title="Backup misconfigured" body={cloudError} />
      ) : cloud ? (
        <>
          <ToggleRow label="Back up runs" detail="Summaries and splits, after you sign in" value={prefs.cloudBackupEnabled} onChange={(v) => set({ cloudBackupEnabled: v })} />
          <Rule />
          <ToggleRow label="Include routes" detail="Off by default. Your route stays on this phone unless you turn this on." value={prefs.cloudRouteSyncEnabled} disabled={!prefs.cloudBackupEnabled} onChange={(v) => set({ cloudRouteSyncEnabled: v })} />
          <Text variant="caption" tone="muted" style={{ marginTop: space.sm }}>
            Sign-in arrives with the backup milestone.
          </Text>
        </>
      ) : (
        <Text tone="muted" style={{ marginTop: space.md }}>
          Backup is not set up in this build. Fitora works fully without an account — every run is stored on this phone.
        </Text>
      )}

      <SectionLabel>Privacy & permissions</SectionLabel>
      <Rule />
      <Text style={{ marginTop: space.md }}>
        Location is used only while a run is recording, shown by a notification. Fitora never asks for background location.
      </Text>
      <Button label="Open Android app settings" kind="secondary" style={{ marginTop: space.md }} onPress={() => void Linking.openSettings()} />
      <Button label="Delete all runs" kind="danger" style={{ marginTop: space.md }} onPress={confirmDeleteAll} />

      <SectionLabel>About</SectionLabel>
      <Rule />
      <Text variant="caption" tone="muted" style={{ marginTop: space.md }}>
        Fitora {Constants.expoConfig?.version ?? '—'} · tracking contract v{CONTRACT_VERSION} · {isDemo ? 'demo data (native module not linked)' : 'native tracking'}
      </Text>
    </Screen>
  );
}

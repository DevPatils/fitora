#!/usr/bin/env node
/**
 * Writes android/local.properties for this machine after `expo prebuild`.
 * Windows workarounds found in the SDK 58 spike (docs/DECISIONS.md ADR-001 addendum):
 *  1. The Android SDK path must not contain spaces (CMake falls back to 8.3 short names and
 *     clang++ loses libc++). Use a space-free path such as a junction C:\Android\Sdk.
 *  2. React Native codegen object paths exceed 260 chars; use an SDK CMake whose ninja is
 *     long-path aware (>= 3.31 ships ninja 1.12). Requires Windows LongPathsEnabled=1.
 * Configure with env vars: FITORA_ANDROID_SDK (default: ANDROID_HOME) and
 * FITORA_CMAKE_VERSION (default: newest installed >= 3.31).
 */
const fs = require('fs');
const path = require('path');

const root = path.resolve(__dirname, '..');
const androidDir = path.join(root, 'android');
if (!fs.existsSync(androidDir)) {
  console.error('android/ not found — run `npx expo prebuild --platform android` first.');
  process.exit(1);
}

const sdk = process.env.FITORA_ANDROID_SDK || process.env.ANDROID_HOME || process.env.ANDROID_SDK_ROOT;
if (!sdk) {
  console.error('Set ANDROID_HOME (or FITORA_ANDROID_SDK) to the Android SDK path.');
  process.exit(1);
}
if (process.platform === 'win32' && /\s/.test(sdk)) {
  console.error(
    `Android SDK path contains a space: "${sdk}".\n` +
      'Create a junction and point FITORA_ANDROID_SDK at it, e.g. (PowerShell):\n' +
      '  New-Item -ItemType Junction -Path C:\\Android\\Sdk -Target "$env:LOCALAPPDATA\\Android\\Sdk"',
  );
  process.exit(1);
}

const lines = [`sdk.dir=${sdk.replace(/\\/g, '\\\\').replace(/:/g, '\\:')}`];

if (process.platform === 'win32') {
  const cmakeRoot = path.join(sdk, 'cmake');
  const versions = fs.existsSync(cmakeRoot) ? fs.readdirSync(cmakeRoot) : [];
  const cmp = (a, b) => {
    const pa = a.split('.').map(Number);
    const pb = b.split('.').map(Number);
    for (let i = 0; i < 3; i++) if ((pa[i] || 0) !== (pb[i] || 0)) return (pa[i] || 0) - (pb[i] || 0);
    return 0;
  };
  const wanted = process.env.FITORA_CMAKE_VERSION || versions.filter((v) => cmp(v, '3.31.0') >= 0).sort(cmp).pop();
  if (!wanted || !versions.includes(wanted)) {
    console.error('No SDK CMake >= 3.31 found. Install one: sdkmanager --install "cmake/3.31.6"');
    process.exit(1);
  }
  lines.push(`cmake.dir=${path.join(cmakeRoot, wanted).replace(/\\/g, '\\\\').replace(/:/g, '\\:')}`);
}

fs.writeFileSync(path.join(androidDir, 'local.properties'), lines.join('\n') + '\n');
console.log(`Wrote android/local.properties:\n  ${lines.join('\n  ')}`);

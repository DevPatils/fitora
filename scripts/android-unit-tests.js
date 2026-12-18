#!/usr/bin/env node
/** Runs the Kotlin JVM unit tests of the fitora-tracking module (requires prebuild). */
const { spawnSync } = require('child_process');
const path = require('path');
const fs = require('fs');

const androidDir = path.resolve(__dirname, '..', 'android');
if (!fs.existsSync(androidDir)) {
  console.error('android/ not found — run `npm run prebuild` and `node scripts/configure-android-local.js` first.');
  process.exit(1);
}
const gradlew = process.platform === 'win32' ? 'gradlew.bat' : './gradlew';
const args = [':fitora-tracking:testDebugUnitTest', '--console=plain', ...process.argv.slice(2)];
const res = spawnSync(gradlew, args, { cwd: androidDir, stdio: 'inherit', shell: process.platform === 'win32' });
process.exit(res.status ?? 1);

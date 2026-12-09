// Applies Turtle Tube's native changes to the android/ project. Safe to re-run.
import { readFileSync, writeFileSync, existsSync, mkdirSync, readdirSync, rmSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const main = path.join(root, 'android/app/src/main');
if (!existsSync(main)) { console.error('No android/ project yet. Run: npm run android:add'); process.exit(1); }
const appId = JSON.parse(readFileSync(path.join(root, 'capacitor.config.json'), 'utf8')).appId;

function write(file, data) {
  mkdirSync(path.dirname(file), { recursive: true });
  if (existsSync(file) && Buffer.from(readFileSync(file)).equals(Buffer.from(data))) return;
  writeFileSync(file, data);
  console.log('updated ' + path.relative(root, file));
}

// 1. Java sources
const javaDir = path.join(main, 'java', ...appId.split('.'));
for (const name of readdirSync(path.join(root, 'native/android'))) {
  const src = readFileSync(path.join(root, 'native/android', name), 'utf8').replace(/^package .*;$/m, `package ${appId};`);
  write(path.join(javaDir, name), src);
}

// 2. Launcher icon and splash from www/icon.png
const res = path.join(main, 'res');
const icon = path.join(root, 'www/icon.png');
const hasIcon = existsSync(icon);
if (hasIcon) {
  write(path.join(res, 'drawable-nodpi/turtle_icon.png'), readFileSync(icon));
  write(path.join(res, 'mipmap-anydpi-v26/turtle_launcher.xml'),
`<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@android:color/black" />
    <foreground>
        <inset android:drawable="@drawable/turtle_icon" android:inset="18%" />
    </foreground>
</adaptive-icon>
`);
  write(path.join(res, 'mipmap-nodpi/turtle_launcher.png'), readFileSync(icon));
  for (const dir of readdirSync(res)) {
    if (dir.startsWith('drawable')) rmSync(path.join(res, dir, 'splash.png'), { force: true });
  }
  write(path.join(res, 'drawable/splash.xml'),
`<?xml version="1.0" encoding="utf-8"?>
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
    <item android:drawable="@android:color/black" />
    <item android:width="160dp" android:height="160dp" android:gravity="center" android:drawable="@drawable/turtle_icon" />
</layer-list>
`);
} else console.warn('www/icon.png not found - keeping the default launcher icon.');

// 3. Manifest
const manifestPath = path.join(main, 'AndroidManifest.xml');
let xml = readFileSync(manifestPath, 'utf8');

if (hasIcon) {
  xml = xml.replace(/android:icon="[^"]*"/, 'android:icon="@mipmap/turtle_launcher"')
           .replace(/android:roundIcon="[^"]*"/, 'android:roundIcon="@mipmap/turtle_launcher"');
}
// Keep saved links out of Google's automatic cloud backup.
xml = xml.replace(/android:allowBackup="true"/, 'android:allowBackup="false"');

if (!xml.includes('android.intent.action.SEND')) {
  const filter = `    <intent-filter>
                <action android:name="android.intent.action.SEND" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="text/plain" />
            </intent-filter>

        </activity>`;
  xml = xml.replace('</activity>', () => filter.trimStart());
}
if (!/android:launchMode=/.test(xml)) xml = xml.replace('<activity', '<activity\n            android:launchMode="singleTask"');

if (!xml.includes('<queries>')) {
  xml = xml.replace('</manifest>', `    <queries>
        <intent>
            <action android:name="android.intent.action.VIEW" />
            <category android:name="android.intent.category.BROWSABLE" />
            <data android:scheme="https" />
        </intent>
        <package android:name="com.google.android.youtube" />
        <package android:name="org.schabi.newpipe" />
    </queries>
</manifest>`);
}
write(manifestPath, xml);
console.log('Android patches applied.');

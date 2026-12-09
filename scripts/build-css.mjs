// Compiles Tailwind to www/css/app.css
import { execFileSync } from 'node:child_process';
import { mkdirSync } from 'node:fs';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const cli = createRequire(import.meta.url).resolve('tailwindcss/lib/cli.js');
mkdirSync(path.join(root, 'www/css'), { recursive: true });
execFileSync(process.execPath, [cli, '-c', 'tailwind.config.cjs', '-i', 'src/tailwind.css', '-o', 'www/css/app.css', '--minify'], { cwd: root, stdio: 'inherit' });

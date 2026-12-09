// Fails the build if anything in www/ would be loaded from the internet.
import { readdirSync, readFileSync, statSync, existsSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const www = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../www');
const bad = [/<script[^>]+src=["']https?:/i, /<link[^>]+href=["']https?:/i, /<img[^>]+src=["']https?:/i, /@import\s+(url\()?["']?https?:/i, /url\(\s*["']?https?:/i, /import\s[^;]*from\s+["']https?:/i];
const problems = [];
(function walk(dir) {
  for (const name of readdirSync(dir)) {
    const file = path.join(dir, name);
    if (statSync(file).isDirectory()) walk(file);
    else if (/\.(html|css|js)$/.test(name)) {
      const text = readFileSync(file, 'utf8');
      for (const re of bad) if (re.test(text)) problems.push(`${path.relative(www, file)}: ${re}`);
    }
  }
})(www);
if (problems.length) { console.error('Remote loads found:\n' + problems.join('\n')); process.exit(1); }
for (const f of ['icon.png', 'small-icon.png']) if (!existsSync(path.join(www, f))) console.warn(`Note: www/${f} is missing - copy your artwork there.`);
console.log('Offline check passed.');

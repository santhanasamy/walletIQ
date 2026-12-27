// Verifies the rendered store artwork: every file exists, has the exact Play size,
// has no alpha channel, and every headline fits in 2 lines (from render-report.json).
import { existsSync, readFileSync } from 'node:fs';
import { execFileSync } from 'node:child_process';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const storeDir = join(here, '..');
const shots = JSON.parse(readFileSync(join(here, 'shots.json'), 'utf8'));
const MAX_HEADLINE_LINES = 2;

const expected = [
  ...shots.map((s) => ({ file: join(storeDir, 'screenshots', `${s.id}.png`), width: 1080, height: 1920 })),
  { file: join(storeDir, 'feature_graphic_1024x500.png'), width: 1024, height: 500 },
];

function sipsProps(file) {
  const out = execFileSync('sips', ['-g', 'pixelWidth', '-g', 'pixelHeight', '-g', 'hasAlpha', file], { encoding: 'utf8' });
  const get = (key) => (out.match(new RegExp(`${key}: (\\S+)`)) || [])[1];
  return { width: Number(get('pixelWidth')), height: Number(get('pixelHeight')), hasAlpha: get('hasAlpha') };
}

const failures = [];
for (const { file, width, height } of expected) {
  const name = file.slice(storeDir.length + 1);
  if (!existsSync(file)) { failures.push(`missing: ${name}`); continue; }
  const p = sipsProps(file);
  if (p.width !== width || p.height !== height) failures.push(`wrong size: ${name} is ${p.width}x${p.height}, want ${width}x${height}`);
  if (p.hasAlpha !== 'no') failures.push(`has alpha: ${name} (hasAlpha=${p.hasAlpha})`);
}

const reportFile = join(here, 'render-report.json');
if (!existsSync(reportFile)) {
  failures.push('missing: src/render-report.json (run render.mjs)');
} else {
  const report = JSON.parse(readFileSync(reportFile, 'utf8'));
  for (const s of shots) {
    const lines = report.headlineLines?.[s.id];
    if (typeof lines !== 'number') failures.push(`no headline measurement for ${s.id}`);
    else if (lines > MAX_HEADLINE_LINES) failures.push(`headline too long: ${s.id} wraps to ${lines} lines (max ${MAX_HEADLINE_LINES})`);
  }
}

if (failures.length) {
  console.error(`FAIL (${failures.length})`);
  for (const f of failures) console.error(`  - ${f}`);
  process.exit(1);
}
console.log(`OK: ${expected.length} files, exact sizes, no alpha, headlines <= ${MAX_HEADLINE_LINES} lines`);

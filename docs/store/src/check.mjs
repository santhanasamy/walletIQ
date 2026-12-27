// Verifies the rendered store artwork: every file exists, has the exact Play size,
// has no alpha channel, and every headline fits in 2 lines (from render-report.json).
// The report must be fresh (newer than every PNG and shots.json, same headlines) and must not
// come from a placeholder render.
//   node check.mjs                      placeholder renders fail
//   node check.mjs --allow-placeholder  accept a placeholder render (layout preview only)
import { existsSync, readFileSync, statSync } from 'node:fs';
import { execFileSync } from 'node:child_process';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const storeDir = join(here, '..');
const shots = JSON.parse(readFileSync(join(here, 'shots.json'), 'utf8'));
const MAX_HEADLINE_LINES = 2;
const MAX_SCREEN_CROP_PCT = 1;
const allowPlaceholder = process.argv.includes('--allow-placeholder');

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
  const reportTime = statSync(reportFile).mtimeMs;
  for (const file of [join(here, 'shots.json'), ...expected.map((e) => e.file).filter((f) => existsSync(f))]) {
    if (statSync(file).mtimeMs > reportTime) failures.push(`stale report: ${file.slice(storeDir.length + 1)} is newer than src/render-report.json (re-run render.mjs)`);
  }
  if (report.placeholder !== false && !allowPlaceholder) failures.push('placeholder render: some screens are grey placeholders (pass --allow-placeholder for a layout preview)');
  for (const s of shots) {
    if (report.headlines?.[s.id] !== s.headline) failures.push(`stale report: headline for ${s.id} does not match shots.json (re-run render.mjs)`);
    const lines = report.headlineLines?.[s.id];
    if (!Number.isFinite(lines) || lines < 1) failures.push(`no valid headline measurement for ${s.id} (got ${lines})`);
    else if (lines > MAX_HEADLINE_LINES) failures.push(`headline too long: ${s.id} wraps to ${lines} lines (max ${MAX_HEADLINE_LINES})`);
    const crop = report.screenCrop?.[s.id];
    if (!Number.isFinite(crop)) failures.push(`no valid screen crop measurement for ${s.id} (got ${crop})`);
    else if (crop > MAX_SCREEN_CROP_PCT) failures.push(`screenshot cropped: ${s.id} hides ${crop}% of the app screen (max ${MAX_SCREEN_CROP_PCT}%)`);
  }
}

if (failures.length) {
  console.error(`FAIL (${failures.length})`);
  for (const f of failures) console.error(`  - ${f}`);
  process.exit(1);
}
console.log(`OK: ${expected.length} files, exact sizes, no alpha, headlines <= ${MAX_HEADLINE_LINES} lines, screens uncropped, fresh report${allowPlaceholder ? ' (placeholders allowed)' : ''}`);

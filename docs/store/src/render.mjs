// Renders the Play Store screenshots and feature graphic from the HTML templates.
//   node render.mjs                 every source image in shots.json must exist
//   node render.mjs --placeholder   a grey placeholder screen stands in for missing sources
//   node render.mjs --feature-only  only the feature graphic; screenshots and render-report.json are left as they are
import { createServer } from 'node:http';
import { existsSync, mkdirSync, readFileSync, rmSync, statSync, writeFileSync } from 'node:fs';
import { dirname, extname, join, normalize, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import { launch } from './browser.mjs';
import { decodePng, encodeRgbPng } from './png.mjs';

const here = dirname(fileURLToPath(import.meta.url));
const storeDir = resolve(here, '..');
const docsDir = resolve(here, '../..'); // served root, so ../../images/... sources resolve
const shotsDir = join(storeDir, 'screenshots');
const featureFile = join(storeDir, 'feature_graphic_1024x500.png');
const usePlaceholder = process.argv.includes('--placeholder');
const featureOnly = process.argv.includes('--feature-only');
const shots = JSON.parse(readFileSync(join(here, 'shots.json'), 'utf8'));

const MIME = { '.html': 'text/html', '.css': 'text/css', '.json': 'application/json', '.png': 'image/png', '.jpg': 'image/jpeg', '.svg': 'image/svg+xml', '.js': 'text/javascript', '.mjs': 'text/javascript' };

// Static server over docs/ (fetch() of shots.json does not work over file://).
function serve() {
  const server = createServer((req, res) => {
    let file;
    try { file = join(docsDir, normalize(decodeURIComponent(new URL(req.url, 'http://x').pathname))); } catch { file = ''; }
    // Only regular files inside docs/ (the separator stops a sibling such as docs2/ from matching).
    const isFile = file.startsWith(docsDir + sep) && existsSync(file) && statSync(file).isFile();
    if (!isFile) { res.writeHead(404); res.end(); return; }
    res.writeHead(200, { 'Content-Type': MIME[extname(file)] || 'application/octet-stream' });
    res.end(readFileSync(file));
  });
  return new Promise((ok) => server.listen(0, '127.0.0.1', () => ok(server)));
}

// Play wants 24-bit PNGs, and Chromium screenshots are RGBA. Re-encode as RGB losslessly
// (png.mjs refuses if any pixel is not fully opaque, so nothing visible changes).
async function writeRgbPng(decoder, png, file) {
  writeFileSync(file, encodeRgbPng(await decodePng(decoder, png)));
}

async function capture(page, decoder, url, out) {
  await page.goto(url);
  await page.waitForFunction(() => document.body.dataset.ready === 'true' || document.body.dataset.error);
  const error = await page.evaluate(() => document.body.dataset.error);
  if (error) throw new Error(`${url}: ${error}`);
  await writeRgbPng(decoder, await page.screenshot({ omitBackground: false, fullPage: false }), out);
}

const reportFile = join(here, 'render-report.json');
// A failed or partial render must never leave an old report behind for check.mjs to trust.
// --feature-only does not touch the screenshots, so it leaves the report alone.
if (!featureOnly) rmSync(reportFile, { force: true });
mkdirSync(shotsDir, { recursive: true });
const server = await serve();
const base = `http://127.0.0.1:${server.address().port}/store/src`;
const browser = await launch();
const headlines = {};
const headlineLines = {};
const screenCrop = {};

try {
  const page = await browser.newPage({ viewport: { width: 1080, height: 1920 }, deviceScaleFactor: 1 });
  const decoder = await browser.newPage();
  for (const shot of featureOnly ? [] : shots) {
    const sourceExists = existsSync(resolve(here, shot.source));
    if (!sourceExists && !usePlaceholder) throw new Error(`Missing source for ${shot.id}: ${shot.source} (use --placeholder)`);
    const url = `${base}/shot.html?id=${encodeURIComponent(shot.id)}${sourceExists ? '' : '&placeholder=1'}`;
    const out = join(shotsDir, `${shot.id}.png`);
    await capture(page, decoder, url, out);
    headlines[shot.id] = shot.headline;
    headlineLines[shot.id] = await page.evaluate(() => {
      const h = document.getElementById('headline');
      return Math.round(h.getBoundingClientRect().height / parseFloat(getComputedStyle(h).lineHeight));
    });
    // Share of the screenshot hidden by object-fit: cover (0 when the screen box matches the image ratio).
    screenCrop[shot.id] = await page.evaluate(() => {
      const img = document.querySelector('.screen img');
      if (!img || !img.naturalWidth) return 0;
      const box = img.clientWidth / img.clientHeight;
      const src = img.naturalWidth / img.naturalHeight;
      return Math.round(Math.abs(1 - Math.min(box, src) / Math.max(box, src)) * 1000) / 10;
    });
    console.log(`${shot.id}.png  ${sourceExists ? shot.source : 'placeholder'}  headline ${headlineLines[shot.id]} line(s)  crop ${screenCrop[shot.id]}%`);
  }
  await page.setViewportSize({ width: 1024, height: 500 });
  await capture(page, decoder, `${base}/feature.html`, featureFile);
  console.log('feature_graphic_1024x500.png');
} finally {
  await browser.close();
  server.close();
}

// Written last, so its mtime is newer than every PNG of this run (check.mjs relies on that).
if (featureOnly) process.exit(0);
const placeholder = shots.some((s) => !existsSync(resolve(here, s.source)));
writeFileSync(reportFile, JSON.stringify({ placeholder, headlines, headlineLines, screenCrop }, null, 2) + '\n');

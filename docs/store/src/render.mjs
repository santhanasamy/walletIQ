// Renders the Play Store screenshots and feature graphic from the HTML templates.
//   node render.mjs                 every source image in shots.json must exist
//   node render.mjs --placeholder   a grey placeholder screen stands in for missing sources
import { createServer } from 'node:http';
import { existsSync, mkdirSync, readdirSync, readFileSync, writeFileSync, unlinkSync } from 'node:fs';
import { homedir, platform } from 'node:os';
import { execFileSync } from 'node:child_process';
import { dirname, extname, join, normalize, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { chromium } from 'playwright-core';

const here = dirname(fileURLToPath(import.meta.url));
const storeDir = resolve(here, '..');
const docsDir = resolve(here, '../..'); // served root, so ../../images/... sources resolve
const shotsDir = join(storeDir, 'screenshots');
const featureFile = join(storeDir, 'feature_graphic_1024x500.png');
const usePlaceholder = process.argv.includes('--placeholder');
const shots = JSON.parse(readFileSync(join(here, 'shots.json'), 'utf8'));

const MIME = { '.html': 'text/html', '.css': 'text/css', '.json': 'application/json', '.png': 'image/png', '.jpg': 'image/jpeg', '.svg': 'image/svg+xml', '.js': 'text/javascript', '.mjs': 'text/javascript' };

// Static server over docs/ (fetch() of shots.json does not work over file://).
function serve() {
  const server = createServer((req, res) => {
    const path = normalize(decodeURIComponent(new URL(req.url, 'http://x').pathname));
    const file = join(docsDir, path);
    if (!file.startsWith(docsDir) || !existsSync(file)) { res.writeHead(404); res.end(); return; }
    res.writeHead(200, { 'Content-Type': MIME[extname(file)] || 'application/octet-stream' });
    res.end(readFileSync(file));
  });
  return new Promise((ok) => server.listen(0, '127.0.0.1', () => ok(server)));
}

// Browser lookup: $CHROMIUM_PATH, then Playwright's default, then the newest cached browser of any revision.
function playwrightCacheDir() {
  if (process.env.PLAYWRIGHT_BROWSERS_PATH) return process.env.PLAYWRIGHT_BROWSERS_PATH;
  return platform() === 'darwin'
    ? join(homedir(), 'Library', 'Caches', 'ms-playwright')
    : join(homedir(), '.cache', 'ms-playwright');
}

function cachedBrowsers() {
  const cache = playwrightCacheDir();
  if (!existsSync(cache)) return [];
  const byNewest = (prefix) => readdirSync(cache)
    .filter((d) => d.startsWith(prefix) && /^\d+$/.test(d.slice(prefix.length)))
    .sort((a, b) => Number(b.slice(prefix.length)) - Number(a.slice(prefix.length)))
    .map((d) => join(cache, d));
  const found = [];
  for (const dir of byNewest('chromium_headless_shell-')) {
    for (const sub of readdirSync(dir).filter((d) => d.startsWith('chrome-headless-shell-'))) {
      found.push(join(dir, sub, 'chrome-headless-shell'));
    }
  }
  for (const dir of byNewest('chromium-')) {
    for (const sub of readdirSync(dir).filter((d) => d.startsWith('chrome-'))) {
      found.push(join(dir, sub, 'Google Chrome for Testing.app', 'Contents', 'MacOS', 'Google Chrome for Testing'));
      found.push(join(dir, sub, 'chrome'));
    }
  }
  return found.filter((f) => existsSync(f));
}

function noBrowser(detail) {
  console.error(`No usable Chromium found. ${detail}
Fix one of:
  - set CHROMIUM_PATH to a Chromium / chrome-headless-shell executable, or
  - run: npx playwright-core install chromium-headless-shell`);
  process.exit(1);
}

async function launch() {
  const envPath = process.env.CHROMIUM_PATH;
  if (envPath) {
    if (!existsSync(envPath)) noBrowser(`CHROMIUM_PATH=${envPath} does not exist.`);
    return chromium.launch({ executablePath: envPath });
  }
  try { return await chromium.launch(); } catch { /* revision not installed; try the cache */ }
  for (const executablePath of cachedBrowsers()) {
    try { return await chromium.launch({ executablePath }); } catch { /* try the next one */ }
  }
  noBrowser(`Playwright's default browser is not installed and nothing usable is cached in ${playwrightCacheDir()}.`);
}

// Play wants 24-bit PNGs. If the capture still carries an alpha channel, flatten it via JPEG.
function stripAlpha(file) {
  const hasAlpha = () => /hasAlpha: yes/.test(execFileSync('sips', ['-g', 'hasAlpha', file], { encoding: 'utf8' }));
  if (!hasAlpha()) return;
  const tmp = `${file}.tmp.jpg`;
  execFileSync('sips', ['-s', 'format', 'jpeg', '-s', 'formatOptions', '100', file, '--out', tmp], { stdio: 'ignore' });
  execFileSync('sips', ['-s', 'format', 'png', tmp, '--out', file], { stdio: 'ignore' });
  unlinkSync(tmp);
}

async function capture(page, url, out) {
  await page.goto(url);
  await page.waitForFunction(() => document.body.dataset.ready === 'true' || document.body.dataset.error);
  const error = await page.evaluate(() => document.body.dataset.error);
  if (error) throw new Error(`${url}: ${error}`);
  await page.screenshot({ path: out, omitBackground: false, fullPage: false });
  stripAlpha(out);
}

mkdirSync(shotsDir, { recursive: true });
const server = await serve();
const base = `http://127.0.0.1:${server.address().port}/store/src`;
const browser = await launch();
const headlineLines = {};

try {
  const page = await browser.newPage({ viewport: { width: 1080, height: 1920 }, deviceScaleFactor: 1 });
  for (const shot of shots) {
    const sourceExists = existsSync(resolve(here, shot.source));
    if (!sourceExists && !usePlaceholder) throw new Error(`Missing source for ${shot.id}: ${shot.source} (use --placeholder)`);
    const url = `${base}/shot.html?id=${encodeURIComponent(shot.id)}${sourceExists ? '' : '&placeholder=1'}`;
    const out = join(shotsDir, `${shot.id}.png`);
    await capture(page, url, out);
    headlineLines[shot.id] = await page.evaluate(() => {
      const h = document.getElementById('headline');
      return Math.round(h.getBoundingClientRect().height / parseFloat(getComputedStyle(h).lineHeight));
    });
    console.log(`${shot.id}.png  ${sourceExists ? shot.source : 'placeholder'}  headline ${headlineLines[shot.id]} line(s)`);
  }
  await page.setViewportSize({ width: 1024, height: 500 });
  await capture(page, `${base}/feature.html`, featureFile);
  console.log('feature_graphic_1024x500.png');
} finally {
  await browser.close();
  server.close();
}

writeFileSync(join(here, 'render-report.json'), JSON.stringify({ placeholder: usePlaceholder, headlineLines }, null, 2) + '\n');

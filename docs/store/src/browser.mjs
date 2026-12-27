// Shared Chromium lookup for render.mjs and redact.mjs.
// Order: $CHROMIUM_PATH, then Playwright's default, then the newest cached browser of any revision.
import { existsSync, readdirSync } from 'node:fs';
import { homedir, platform } from 'node:os';
import { join } from 'node:path';
import { chromium } from 'playwright-core';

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

export async function launch() {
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

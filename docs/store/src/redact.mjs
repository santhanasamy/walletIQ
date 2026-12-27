// Covers private text (the account email) in doc screenshots with opaque neutral bars.
//   node redact.mjs   applies redactions.json: [{ "file": "<path from this folder>", "rects": [[x, y, w, h], ...] }]
// Bars are hard-edged rounded rectangles in #E2E8F0, drawn in a Chromium canvas, and each file is
// written back as a 1080x1920 24-bit PNG. Running it again produces byte-identical files.
import { readFileSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { launch } from './browser.mjs';
import { decodePng, encodeRgbPng } from './png.mjs';

const here = dirname(fileURLToPath(import.meta.url));
const COLOR = '#E2E8F0';
const RADIUS = 10;
const WIDTH = 1080;
const HEIGHT = 1920;
const entries = JSON.parse(readFileSync(resolve(here, 'redactions.json'), 'utf8'));

const browser = await launch();
try {
  const page = await browser.newPage();
  for (const { file, rects } of entries) {
    const path = resolve(here, file);
    const image = await decodePng(page, readFileSync(path), { bars: rects, color: COLOR, radius: RADIUS });
    if (image.width !== WIDTH || image.height !== HEIGHT) {
      throw new Error(`${file} is ${image.width}x${image.height}, want ${WIDTH}x${HEIGHT}`);
    }
    writeFileSync(path, encodeRgbPng(image));
    console.log(`${file}  ${rects.length} bar(s)`);
  }
} finally {
  await browser.close();
}

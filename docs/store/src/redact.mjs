// Covers private text (the account email) in doc screenshots with opaque neutral bars.
//   node redact.mjs   applies redactions.json: [{ "file": "<path from this folder>", "rects": [[x, y, w, h], ...] }]
// Bars are hard-edged rounded rectangles in #E2E8F0, drawn in a Chromium canvas, and each file is
// written back at its own size as a 24-bit PNG. Each image must be a portrait capture 1080 px wide and
// 1.7 to 2.3 times as tall as it is wide (same rule as capture.sh shot). Running it again produces
// byte-identical files.
import { readFileSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { launch } from './browser.mjs';
import { decodePng, encodeRgbPng } from './png.mjs';

const here = dirname(fileURLToPath(import.meta.url));
const COLOR = '#E2E8F0';
const RADIUS = 10;
const WIDTH = 1080;
const MIN_RATIO = 1.7;
const MAX_RATIO = 2.3;
const entries = JSON.parse(readFileSync(resolve(here, 'redactions.json'), 'utf8'));

const browser = await launch();
try {
  const page = await browser.newPage();
  for (const { file, rects } of entries) {
    const path = resolve(here, file);
    const image = await decodePng(page, readFileSync(path), { bars: rects, color: COLOR, radius: RADIUS });
    const ratio = image.height / image.width;
    if (image.width !== WIDTH || ratio < MIN_RATIO || ratio > MAX_RATIO) {
      throw new Error(`${file} is ${image.width}x${image.height}, want ${WIDTH} wide and ${MIN_RATIO} to ${MAX_RATIO} times as tall (portrait)`);
    }
    writeFileSync(path, encodeRgbPng(image));
    console.log(`${file}  ${rects.length} bar(s)`);
  }
} finally {
  await browser.close();
}

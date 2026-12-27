// Lossless PNG helpers: decode any PNG to RGBA in a Chromium canvas, optionally paint
// hard-edged rounded bars, and re-encode as a 24-bit RGB PNG (no alpha) with node:zlib.
// Hard edges (no anti-aliasing) keep repeated runs byte-identical.
import { deflateSync } from 'node:zlib';

// Decodes `png` (Buffer) in `page`, fills `bars` ([[x, y, w, h], ...] with corner `radius`) with `color`,
// and returns { width, height, rgba }.
export async function decodePng(page, png, { bars = [], color = '#E2E8F0', radius = 0 } = {}) {
  const result = await page.evaluate(async ({ b64, bars, color, radius }) => {
    const img = new Image();
    img.src = `data:image/png;base64,${b64}`;
    await img.decode();
    const canvas = document.createElement('canvas');
    canvas.width = img.naturalWidth;
    canvas.height = img.naturalHeight;
    const ctx = canvas.getContext('2d', { colorSpace: 'srgb', willReadFrequently: true });
    ctx.drawImage(img, 0, 0);
    const data = ctx.getImageData(0, 0, canvas.width, canvas.height, { colorSpace: 'srgb' });
    const px = data.data;
    const rgb = [1, 3, 5].map((i) => parseInt(color.slice(i, i + 2), 16));
    for (const [x0, y0, w, h] of bars) {
      const r = Math.min(radius, w / 2, h / 2);
      for (let y = y0; y < y0 + h; y++) {
        for (let x = x0; x < x0 + w; x++) {
          if (x < 0 || y < 0 || x >= canvas.width || y >= canvas.height) continue;
          // Pixel-centre test against the rounded corners.
          const cx = Math.min(Math.max(x + 0.5, x0 + r), x0 + w - r);
          const cy = Math.min(Math.max(y + 0.5, y0 + r), y0 + h - r);
          if ((x + 0.5 - cx) ** 2 + (y + 0.5 - cy) ** 2 > r * r) continue;
          const i = (y * canvas.width + x) * 4;
          px[i] = rgb[0]; px[i + 1] = rgb[1]; px[i + 2] = rgb[2]; px[i + 3] = 255;
        }
      }
    }
    let bin = '';
    for (let i = 0; i < px.length; i += 0x8000) bin += String.fromCharCode.apply(null, px.subarray(i, i + 0x8000));
    return { width: canvas.width, height: canvas.height, b64: btoa(bin) };
  }, { b64: png.toString('base64'), bars, color, radius });
  return { width: result.width, height: result.height, rgba: Buffer.from(result.b64, 'base64') };
}

const CRC_TABLE = Array.from({ length: 256 }, (_, n) => {
  let c = n;
  for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
  return c >>> 0;
});

function crc32(buf) {
  let c = 0xffffffff;
  for (const b of buf) c = CRC_TABLE[(c ^ b) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}

function chunk(type, data) {
  const len = Buffer.alloc(4); len.writeUInt32BE(data.length);
  const body = Buffer.concat([Buffer.from(type, 'ascii'), data]);
  const crc = Buffer.alloc(4); crc.writeUInt32BE(crc32(body));
  return Buffer.concat([len, body, crc]);
}

// Encodes RGBA pixels as an 8-bit RGB PNG. Throws if any pixel is not fully opaque,
// so dropping the alpha channel can never change what the image shows.
export function encodeRgbPng({ width, height, rgba }) {
  const raw = Buffer.alloc((width * 3 + 1) * height);
  for (let y = 0; y < height; y++) {
    const row = y * (width * 3 + 1);
    raw[row] = 0; // filter: none (smallest output for these screens; Up was larger)
    for (let x = 0; x < width; x++) {
      const i = (y * width + x) * 4;
      if (rgba[i + 3] !== 255) throw new Error(`pixel ${x},${y} has alpha ${rgba[i + 3]}; refusing to drop it`);
      rgba.copy(raw, row + 1 + x * 3, i, i + 3);
    }
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0); ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8; ihdr[9] = 2; // 8-bit, truecolour
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', ihdr),
    chunk('IDAT', deflateSync(raw, { level: 9 })),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}

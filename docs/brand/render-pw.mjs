// Playwright stand-in for the repo-social-preview skill's render.py (agent-browser hung on this machine,
// 30 Nov 2026). Same contract and same checks: GitHub's safe zone x 80-1200, y 80-560 for every
// [data-safe] element at the still and every 100 ms of the loop (exit 2 on any violation), PNG under 1 MB,
// GIF under 4 MB. Usage: node render-pw.mjs <page.html> [fps]
import { createRequire } from 'module';
import { execFileSync } from 'child_process';
import fs from 'fs';
import path from 'path';
import os from 'os';
const require = createRequire(import.meta.url);
const gnpm = execFileSync('npm', ['root', '-g'], { shell: true }).toString().trim();
const { chromium } = require(path.join(gnpm, 'playwright'));

const page_ = path.resolve(process.argv[2]);
const fps = +(process.argv[3] || 20);
const dir = path.dirname(page_);
const url = 'file:///' + page_.replace(/\\/g, '/');
const Z = { x0: 80, y0: 80, x1: 1200, y1: 560 };

const browser = await chromium.launch(process.env.PW_CHROME ? { executablePath: process.env.PW_CHROME } : {});
const pg = await browser.newPage({ viewport: { width: 1280, height: 640 } });
await pg.goto(url + '?t=0');
await pg.waitForFunction(() => window.READY === true, null, { timeout: 30000 });
const T = await pg.evaluate(() => window.DURATION), STILL = await pg.evaluate(() => window.STILL_T);

// the safe zone check, as render.py's SAFE_JS
const times = [STILL]; for (let t = 0; t < T; t += 100) times.push(t);
const res = await pg.evaluate(({ Z, times }) => {
  const op = el => { let o = 1; for (let e = el; e && e.nodeType === 1; e = e.parentElement) { const s = getComputedStyle(e);
    if (s.display === 'none' || s.visibility === 'hidden') return 0; o *= +s.opacity; } return o; };
  const els = [...document.querySelectorAll('[data-safe]')], bad = {};
  times.forEach(t => { window.render(t); els.forEach(el => { if (op(el) < 0.02) return;
    const r = el.getBoundingClientRect(); if (!r.width && !r.height) return;
    if (r.left < Z.x0 - .5 || r.top < Z.y0 - .5 || r.right > Z.x1 + .5 || r.bottom > Z.y1 + .5) {
      const k = el.dataset.safe; if (!bad[k]) bad[k] = [t, Math.round(r.left), Math.round(r.top), Math.round(r.right), Math.round(r.bottom)]; } }); });
  return { n: els.length, bad };
}, { Z, times });
console.log(`safe zone: ${res.n} marked elements, ${times.length} moments checked`);
if (Object.keys(res.bad).length) { console.log('OUTSIDE the safe zone:', JSON.stringify(res.bad)); await browser.close(); process.exit(2); }

// the still, and the still with GitHub's guide lines
const base = path.join(dir, 'social-preview');
await pg.evaluate(t => window.render(t), STILL);
await pg.screenshot({ path: base + '.png' });
await pg.goto(url + '?still&guides');
await pg.waitForFunction(() => window.READY === true);
await pg.waitForTimeout(300);
await pg.screenshot({ path: base + '-guides.png' });

// frames for the GIF and MP4
const fdir = fs.mkdtempSync(path.join(os.tmpdir(), 'og-frames-')); 
await pg.goto(url + '?t=0'); await pg.waitForFunction(() => window.READY === true);
const n = Math.round(T / 1000 * fps);
for (let i = 0; i < n; i++) {
  await pg.evaluate(t => window.render(t), i * 1000 / fps);
  await pg.screenshot({ path: path.join(fdir, `f${String(i).padStart(4, '0')}.png`) });
}
await browser.close();
const ff = (...a) => execFileSync('ffmpeg', ['-hide_banner', '-loglevel', 'error', '-y', ...a]);
const inp = ['-framerate', String(fps), '-i', path.join(fdir, 'f%04d.png')];
ff(...inp, '-vf', 'scale=900:-1:flags=lanczos,split[a][b];[a]palettegen=max_colors=192:stats_mode=diff[p];[b][p]paletteuse=dither=sierra2_4a:diff_mode=rectangle', path.join(dir, 'hero.gif'));
ff(...inp, '-vf', 'scale=1280:640', '-c:v', 'libx264', '-pix_fmt', 'yuv420p', '-crf', '24', '-movflags', '+faststart', path.join(dir, 'hero.mp4'));
fs.rmSync(fdir, { recursive: true, force: true });
const mb = f => (fs.statSync(path.join(dir, f)).size / 1048576).toFixed(2);
console.log(`social-preview.png ${mb('social-preview.png')} MB, hero.gif ${mb('hero.gif')} MB, hero.mp4 ${mb('hero.mp4')} MB`);
if (+mb('social-preview.png') >= 1 || +mb('hero.gif') >= 4) { console.log('TOO BIG'); process.exit(3); }

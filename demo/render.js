// Turns a cast (demo/out/<name>.cast.tsv, written by demo/record.sh) into <name>.mp4 and <name>.webm.
// The video is a replay: the commands really ran and the output is theirs, but idle waits are
// shortened and each block is held long enough to read. The clock on screen shows the REAL time.
// Usage: node render.js <cast.tsv> <output base path, without extension>
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');
const { chromium } = require('playwright');

const [castFile, outBase] = process.argv.slice(2);
const records = fs.readFileSync(castFile, 'utf8').split('\n').filter(Boolean).map(l => {
  const [t, kind, ...rest] = l.split('\t');
  return { t: parseFloat(t), kind, text: rest.join('\t') };
});
const start = records[0].t;
const end = records[records.length - 1].t;
const all = kind => records.filter(r => r.kind === kind).map(r => r.text);

const meta = {
  title: all('title')[0] || 'Demo',
  subtitle: all('subtitle')[0] || '',
  focus: (all('focus')[0] || '').split(','),
  bullets: all('bullet'),
  specs: all('spec').map(s => s.split('|')),
  outro: all('outro'),
};

// --- pacing: real gaps are shortened, captions and output blocks are held long enough to read ----
const STEP = { cmd: 0.7, out: 0.07, wait: 0.9 };
const timeline = [];
let vt = Math.max(7, 3 + meta.bullets.length * 1.6); // after the title card
let holdUntil = vt;
let prev = null;
let outRun = 0;
const body = records.filter(r => ['caption', 'cmd', 'out', 'wait'].includes(r.kind));
for (const r of body) {
  if (prev && r.t - prev.t > 2.5 && r.kind !== 'out') {
    timeline.push({ vt: (vt += 0.4), k: 'skip', text: `… ${Math.round(r.t - prev.t)} s of real time skipped …`, real: r.t - start });
    vt += 0.5;
  }
  if (prev && prev.kind === 'out' && r.kind !== 'out') holdUntil = Math.max(holdUntil, vt + Math.min(6, Math.max(1.4, outRun * 0.32)));
  if (r.kind !== 'out') outRun = 0;
  const gapOut = prev && prev.kind === 'out' && r.kind === 'out' ? Math.min(r.t - prev.t, 1.2) * 0.5 : 0;
  vt = Math.max(vt + STEP[r.kind === 'caption' ? 'cmd' : r.kind] + gapOut, r.kind === 'caption' || r.kind === 'cmd' ? holdUntil : vt);
  if (r.kind === 'caption') holdUntil = vt + Math.max(2.8, r.text.length * 0.05);
  if (r.kind === 'out') outRun += 1;
  timeline.push({ vt, k: r.kind, text: r.text, real: r.t - start });
  prev = r;
}
const outroAt = Math.max(vt + 2, holdUntil) + 0.8;
const total = outroAt + 4 + meta.outro.length * 1.2 + 3;
const data = { meta, timeline, outroAt, titleEnd: Math.max(7, 3 + meta.bullets.length * 1.6), total, realTotal: Math.round(end - start) };

fs.mkdirSync(path.dirname(outBase), { recursive: true });
fs.writeFileSync(outBase + '.html', fs.readFileSync(path.join(__dirname, 'page.html'), 'utf8').replace('/*DATA*/', 'const DATA = ' + JSON.stringify(data) + ';'));

(async () => {
  const cache = path.join(process.env.HOME, '.cache/ms-playwright');
  const shell = fs.existsSync(cache) ? fs.readdirSync(cache).filter(d => d.startsWith('chromium_headless_shell-')).sort().pop() : null;
  const launch = { headless: true };
  if (shell) launch.executablePath = path.join(cache, shell, 'chrome-headless-shell-linux64/chrome-headless-shell');
  const browser = await chromium.launch(launch);
  const ctx = await browser.newContext({ viewport: { width: 1280, height: 720 }, recordVideo: { dir: path.dirname(outBase), size: { width: 1280, height: 720 } } });
  const page = await ctx.newPage();
  await page.goto('file://' + path.resolve(outBase) + '.html');
  await page.waitForFunction('window.__done === true', null, { timeout: (total + 30) * 1000 });
  await page.waitForTimeout(600);
  const video = page.video();
  await ctx.close();
  fs.renameSync(await video.path(), outBase + '.webm');
  await browser.close();
  execFileSync('ffmpeg', ['-y', '-loglevel', 'error', '-i', outBase + '.webm', '-c:v', 'libx264', '-pix_fmt', 'yuv420p', '-crf', '24', '-preset', 'veryfast', '-movflags', '+faststart', outBase + '.mp4']);
  fs.unlinkSync(outBase + '.html');
  console.log(`video: ${outBase}.mp4 (${Math.round(total)} s, real run ${data.realTotal} s)`);
})().catch(e => { console.error('FAIL', e.message); process.exit(1); });

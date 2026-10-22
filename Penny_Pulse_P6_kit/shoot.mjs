// Renders every screen of Penny_Pulse.html in every theme -> PNG reference targets.
// Usage:  npm i -D playwright && npx playwright install chromium
//         node design/tools/shoot.mjs design/reference/Penny_Pulse.html design/reference/html
import { chromium } from 'playwright';
import { mkdirSync } from 'node:fs';
import { resolve } from 'node:path';

const [html = 'design/reference/Penny_Pulse.html', out = 'design/reference/html'] = process.argv.slice(2);
const THEMES = ['midnight', 'daylight', 'parchment', 'royal'];
const SCREENS = ['home', 'records', 'add', 'budget', 'categories', 'accounts', 'settings', 'lock'];
const PANES = [['acct', 1], ['exov', 2], ['exfl', 3], ['infl', 4], ['inov', 5]]; // menu order in the dropdown
const W = 390, H = 844, SCALE = 2;

const browser = await chromium.launch(); // on a Mac, uses Playwright's own Chromium
const page = await browser.newPage({ viewport: { width: W, height: H }, deviceScaleFactor: SCALE });
const errors = []; page.on('pageerror', e => errors.push(e.message));
await page.goto('file://' + resolve(html), { waitUntil: 'load' });
await page.evaluate(() => document.fonts.ready);

async function shot(dir, name) {
  mkdirSync(dir, { recursive: true });
  await page.setViewportSize({ width: W, height: H });
  await page.evaluate(() => { const v = document.getElementById('view'); if (v) v.scrollTop = 0; });
  await page.screenshot({ path: `${dir}/${name}.png` });                       // the fold, exactly 390x844
  const full = await page.evaluate(() => { const v = document.getElementById('view'); return v ? v.scrollHeight + 90 : 0; });
  if (full > H + 20) {                                                         // whole scroll length
    await page.setViewportSize({ width: W, height: Math.min(full, 4000) });
    await page.screenshot({ path: `${dir}/${name}-full.png` });
  }
}

for (const t of THEMES) {
  const dir = `${out}/${t}`;
  await page.evaluate(t => setTheme(t), t);
  for (const s of SCREENS) { await page.evaluate(s => go(s), s); await page.waitForTimeout(120); await shot(dir, s); }
  await page.evaluate(() => go('analysis'));
  for (const [id, nth] of PANES) {
    await page.evaluate(([id, nth]) => setPane(id, document.querySelector(`#anmenu button:nth-child(${nth})`)), [id, nth]);
    await page.waitForTimeout(120);
    await shot(dir, `analysis-${id}`);
  }
}
await browser.close();
console.log(errors.length ? 'JS ERRORS: ' + errors.join(' | ') : `OK -> ${out}`);

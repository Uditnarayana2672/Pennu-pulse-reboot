import puppeteer from 'puppeteer-core';
import { pathToFileURL } from 'node:url';
import { writeFileSync } from 'node:fs';
const [raw, out, font] = process.argv.slice(2);
const slides = [
  ['01-safe-to-spend', 'home', 'Know what’s safe to spend today', 'One daily number from your budget, your spending and the days left until payday.'],
  ['02-add-in-seconds', 'add', 'Log an expense in seconds', 'Type the amount, tap a category, save. A daily reminder keeps the habit going.'],
  ['03-payday-budgets', 'budget', 'Budgets that start on payday', 'Each month runs from one salary date to the next, with a limit for every category.'],
  ['04-records', 'records', 'Every rupee, day by day', 'Each transaction with its category and merchant, grouped by date.'],
  ['05-analysis', 'analysis-overview', 'See where your money goes', 'Spending by category for every budget month.'],
  ['06-app-lock', 'lock', 'Locked with your PIN or fingerprint', 'A blank preview in the app switcher and no screenshots while the lock is on.'],
  ['07-private', 'welcome', 'No account. No ads. No tracking.', 'Your money data stays on your phone. Backup to your own Google Drive is optional and encrypted.'],
];
const statusBar = `<div class="sb"><span>6:10</span><span class="ic">
  <svg viewBox="0 0 24 24" width="30" height="30"><path d="M2 20h3v-4H2zm5 0h3v-8H7zm5 0h3V8h-3zm5 0h3V3h-3z" fill="currentColor"/></svg>
  <svg viewBox="0 0 24 24" width="30" height="30"><path d="M12 20.5 1.5 9.2a15 15 0 0 1 21 0z" fill="currentColor"/></svg>
  <svg viewBox="0 0 28 24" width="36" height="30"><rect x="1" y="5" width="22" height="14" rx="3" fill="none" stroke="currentColor" stroke-width="2"/><rect x="4" y="8" width="14" height="8" rx="1.5" fill="currentColor"/><rect x="24" y="9.5" width="2.5" height="5" rx="1" fill="currentColor"/></svg>
</span></div>`;
const html = (shot, title, sub) => `<!doctype html><html><head><meta charset="utf-8"><style>
@font-face{font-family:"Instrument Sans";src:url("${pathToFileURL(font)}");font-weight:400 700}
html,body{margin:0}
.c{width:1080px;height:1920px;position:relative;overflow:hidden;font-family:"Instrument Sans";color:#F2F2F3;
  background:radial-gradient(120% 70% at 50% 100%,#1D1E22 0%,#0E0E10 62%)}
.t{position:absolute;left:84px;right:84px;top:118px;text-align:center}
h1{margin:0;text-wrap:balance;font-size:70px;line-height:1.08;font-weight:600;letter-spacing:-.02em}
p{margin:26px auto 0;text-wrap:balance;max-width:820px;font-size:33px;line-height:1.4;color:#A8AAB0}
.phone{position:absolute;left:50%;top:478px;transform:translateX(-50%);width:640px;padding:16px;border-radius:84px;background:#050506;
  box-shadow:0 0 0 2px #2A2B30,0 40px 120px rgba(0,0,0,.55)}
.screen{position:relative;border-radius:68px;overflow:hidden;line-height:0}
.screen img{width:640px;height:auto;display:block}
.sb{position:absolute;left:0;right:0;top:0;height:58px;display:flex;align-items:center;justify-content:space-between;padding:6px 44px 0 52px;
  box-sizing:border-box;font-size:24px;font-weight:600;color:#F2F2F3;line-height:1}
.sb .ic{display:flex;gap:6px;align-items:center}
.cam{position:absolute;top:18px;left:50%;width:22px;height:22px;margin-left:-11px;border-radius:50%;background:#050506}
</style></head><body><div class="c">
<div class="t"><h1>${title}</h1><p>${sub}</p></div>
<div class="phone"><div class="screen"><img src="${pathToFileURL(raw + '/' + shot + '.png')}">${statusBar}<div class="cam"></div></div></div>
</div></body></html>`;
const b = await puppeteer.launch({ executablePath: '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', headless: true, args: ['--allow-file-access-from-files'] });
const p = await b.newPage();
await p.setViewport({ width: 1080, height: 1920, deviceScaleFactor: 1 });
for (const [name, shot, title, sub] of slides) {
  const file = `${out}/${name}.html`;
  writeFileSync(file, html(shot, title, sub));
  await p.goto(pathToFileURL(file).href, { waitUntil: 'load' });
  await p.evaluate(() => document.fonts.ready);
  await p.screenshot({ path: `${out}/${name}.png`, clip: { x: 0, y: 0, width: 1080, height: 1920 } });
  console.log(name);
}
await b.close();

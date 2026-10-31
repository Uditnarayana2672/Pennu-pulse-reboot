import puppeteer from 'puppeteer-core';
import { pathToFileURL } from 'node:url';
import { writeFileSync } from 'node:fs';
const [raw, out, font] = process.argv.slice(2);
const html = `<!doctype html><html><head><meta charset="utf-8"><style>
@font-face{font-family:"Instrument Sans";src:url("${pathToFileURL(font)}");font-weight:400 700}
html,body{margin:0}
.g{width:1024px;height:500px;position:relative;overflow:hidden;font-family:"Instrument Sans";color:#F2F2F3;
  background:radial-gradient(80% 120% at 85% 100%,#1D1E22 0%,#0E0E10 60%)}
.copy{position:absolute;left:72px;top:0;bottom:0;width:520px;display:flex;flex-direction:column;justify-content:center}
.brand{display:flex;align-items:center;gap:18px}
.mark{width:72px;height:72px;border-radius:22px;background:#F2F2F3;display:flex;align-items:center;justify-content:center}
.brand span{font-size:44px;font-weight:600;letter-spacing:-.02em}
h1{margin:34px 0 0;font-size:46px;line-height:1.12;font-weight:600;letter-spacing:-.02em;text-wrap:balance}
p{margin:18px 0 0;text-wrap:balance;font-size:22px;line-height:1.4;color:#A8AAB0}
.phone{position:absolute;left:640px;top:58px;width:300px;padding:9px;border-radius:44px;background:#050506;box-shadow:0 0 0 1.5px #2A2B30,0 30px 80px rgba(0,0,0,.6)}
.screen{border-radius:36px;overflow:hidden;line-height:0}.screen img{width:300px;display:block}
</style></head><body><div class="g">
<div class="copy">
  <div class="brand"><div class="mark"><svg width="54" height="54" viewBox="0 0 64 64"><path d="M13 38h8l6-15 8 26 5.5-11H51" fill="none" stroke="#0E0E10" stroke-width="6" stroke-linecap="round" stroke-linejoin="round"/></svg></div><span>Penny Pulse</span></div>
  <h1>Know what’s safe to spend today.</h1>
  <p>Payday-to-payday budgets. Your data stays on your phone.</p>
</div>
<div class="phone"><div class="screen"><img src="${pathToFileURL(raw + '/home.png')}"></div></div>
</div></body></html>`;
const file = `${out}/feature-graphic.html`;
writeFileSync(file, html);
const b = await puppeteer.launch({ executablePath: '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', headless: true, args: ['--allow-file-access-from-files'] });
const p = await b.newPage();
await p.setViewport({ width: 1024, height: 500, deviceScaleFactor: 1 });
await p.goto(pathToFileURL(file).href, { waitUntil: 'load' });
await p.evaluate(() => document.fonts.ready);
await p.screenshot({ path: `${out}/feature-graphic.png`, clip: { x: 0, y: 0, width: 1024, height: 500 } });
await b.close();

// Renders the Play Console graphics from play-store/source into play-store/.
//   node design/tools/render-store.mjs
import { chromium } from 'playwright';
import { resolve, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';
const here = dirname(fileURLToPath(import.meta.url));
const src = resolve(here, '../../play-store/source');
const out = resolve(here, '../../play-store');
const browser = await chromium.launch();
for (const [file, w, h, png] of [['icon-512.html', 512, 512, 'icon-512.png'], ['feature-graphic.html', 1024, 500, 'feature-graphic.png']]) {
  const page = await browser.newPage({ viewport: { width: w, height: h }, deviceScaleFactor: 1 });
  await page.goto('file://' + resolve(src, file));
  await page.evaluate(() => document.fonts.ready);
  await page.screenshot({ path: resolve(out, png) });
}
await browser.close();
console.log('OK ->', out);

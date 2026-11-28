// Usage: python3 design/p16b/build.py && node design/p16b/render.mjs
import { chromium } from '../tools/node_modules/playwright/index.mjs';
import { fileURLToPath } from 'node:url';
const here = (f) => fileURLToPath(new URL(f, import.meta.url));
const names = { row1: 'sessions-lilac', row2: 'rename-resume-lilac', row3: 'memory-lilac' };
const browser = await chromium.launch();
const page = await browser.newPage({ viewport: { width: 1300, height: 900 }, deviceScaleFactor: 1.5 });
await page.goto('file://' + here('comp.html'), { waitUntil: 'load' });
await page.evaluate(() => document.fonts.ready);
for (const [id, name] of Object.entries(names)) await page.locator('#' + id).screenshot({ path: here(name + '.png') });
await browser.close();

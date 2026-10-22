#!/usr/bin/env python3
"""Side by side: HTML target | Compose render, for the /pixel loop.

usage: pixel_sbs.py <target.png> <render.png> <out.png> [--top 72] [--height 1688]

Roborazzi's PhoneFrame draws a 36dp status-bar band above the screen, so the render is cropped by `--top` px (default 72) before
the two are placed next to each other. Needs Pillow (python3 -m venv v && v/bin/pip install pillow).
"""
import sys
from PIL import Image

args = [a for a in sys.argv[1:] if not a.startswith('--')]
opts = dict(zip(sys.argv[1:], sys.argv[2:]))
top = int(opts.get('--top', 72))
target, render, out = args[:3]
a = Image.open(target).convert('RGB')
b = Image.open(render).convert('RGB')
b = b.crop((0, top, b.width, b.height))
h = min(a.height, b.height, int(opts.get('--height', 1688)))
canvas = Image.new('RGB', (a.width + b.width + 10, h), (255, 0, 255))
canvas.paste(a.crop((0, 0, a.width, h)), (0, 0))
canvas.paste(b.crop((0, 0, b.width, h)), (a.width + 10, 0))
canvas.save(out)
print(f'{out}: target {a.size} | render {b.size} -> {canvas.size}')

#!/usr/bin/env python3
"""Compare a rendered screen against a design/reference PNG (the /pixel loop's numeric half).

usage: pixel_compare.py <reference.png> <rendered.png> <out_side_by_side.png>

The reference is a 460x940 viewport at 2x; the phone frame inside it is 390x844 CSS px at (35, 36), so the crop is
(70, 72)-(850, 1760): 780x1688, the same size a 390x844dp Roborazzi render has at xhdpi.
Prints, for both images, the vertical bands that contain bright pixels (text and icons) and the horizontal bands that
contain a card/border edge, so padding, row height and spacing differences show up as numbers (in dp = px / 2).
"""
import sys
from PIL import Image, ImageChops

ref_path, out_path, side_path = sys.argv[1:4]
ref = Image.open(ref_path).convert('RGB').crop((70, 72, 850, 1760))
out = Image.open(out_path).convert('RGB')
if out.size != ref.size:
    out = out.resize(ref.size)

def bands(img, test, min_count, gap=3):
    w, h = img.size
    px = img.load()
    rows = []
    for y in range(h):
        c = sum(1 for x in range(w) if test(px[x, y]))
        rows.append(c >= min_count)
    res, start = [], None
    for y, on in enumerate(rows + [False]):
        if on and start is None: start = y
        if not on and start is not None:
            res.append([start, y - 1]); start = None
    merged = []
    for b in res:
        if merged and b[0] - merged[-1][1] <= gap: merged[-1][1] = b[1]
        else: merged.append(b)
    return merged

bright = lambda p: (p[0] + p[1] + p[2]) / 3 > 100
def fmt(bs): return ' '.join(f'{a/2:.1f}-{b/2:.1f}' for a, b in bs)
rb, ob = bands(ref, bright, 2), bands(out, bright, 2)
print('REF  text/icon bands (dp):', fmt(rb))
print('OUT  text/icon bands (dp):', fmt(ob))
n = min(len(rb), len(ob))
if len(rb) != len(ob): print(f'!! band count differs: ref {len(rb)} vs out {len(ob)}')
for i in range(n):
    d0, d1 = (ob[i][0] - rb[i][0]) / 2, (ob[i][1] - rb[i][1]) / 2
    if abs(d0) >= 1 or abs(d1) >= 1: print(f'  band {i}: ref {rb[i][0]/2:.1f}-{rb[i][1]/2:.1f}  out {ob[i][0]/2:.1f}-{ob[i][1]/2:.1f}  start {d0:+.1f}dp end {d1:+.1f}dp')
side = Image.new('RGB', (ref.width * 3 + 40, ref.height), (40, 0, 60))
side.paste(ref, (0, 0)); side.paste(out, (ref.width + 20, 0))
diff = ImageChops.difference(ref, out).point(lambda v: min(255, v * 4))
side.paste(diff, (ref.width * 2 + 40, 0))
side.save(side_path)

def edge_rows(img, thresh=4, frac=0.7):
    """y (dp) of horizontal edges spanning most of the width: card borders and row dividers."""
    px = img.load(); w, h = img.size; ys = []
    for y in range(1, h - 1):
        c = sum(1 for x in range(60, w - 60) if abs(px[x, y][0] - px[x, y - 1][0]) >= thresh)
        if c > (w - 120) * frac: ys.append(round(y / 2, 1))
    return ys
print('REF edges (dp):', edge_rows(ref)[:16])
print('OUT edges (dp):', edge_rows(out)[:16])

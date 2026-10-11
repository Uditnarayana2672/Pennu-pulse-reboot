# Design tokens — extracted mechanically from design/Penny_Pulse.html

Counts are occurrences in the comp's template + logic. The comp is a dark, monochrome UI; the only chromatic element is the green→red ramp.

## Colour
| Token | Value | Uses |
|---|---|---|
| bg | #0E0E10 | screen background, keypad cell, text on light fill |
| bgDeep | #08080A | behind sheets |
| surface | #17181A | cards, tiles, inputs |
| surfaceRaised | #22242A | selected tab |
| ink | #F2F2F3 | primary text; the "on" fill |
| inkOnFill | #0E0E10 | text on a light fill |
| muted | #8E9099 | secondary text |
| mutedDim | #6E7076 | tertiary / disabled (164 uses) |
| mutedBright | #A8AAB0 | labels |
| hairline | rgba(255,255,255,.09) | standard 0.5px border (82) |
| divider | rgba(255,255,255,.06) | row separators |
| hairlineStrong | rgba(255,255,255,.12/.14/.16/.18) | chip / dashed borders |
| fillSubtle | rgba(255,255,255,.05) | disabled button fill, tag fill |
| fillSelected | rgba(255,255,255,.06/.07) | selected row |
| paceMarker | rgba(255,255,255,.5) | pace marker line |
| overlay | rgba(4,4,6,.66) | sheet scrim |
| breachStripeDark | #6E7076 | hatch in breach bar |

Green→red ramp stops (percent, rgb): 0 (40,150,90) · 33 (67,193,122) · 52 (190,210,96) · 66 (232,210,74) · 80 (232,160,60) · 92 (224,83,58) · 100 (190,40,42). Ink on a ramp colour: dark if contrast(L) ≥ light, else light (`rampInk`).

## Radius (px→dp)
7, 8, 9, 10 (dominant, 58), 11, 12, 13, 14, 16, 22, 40 (phone frame), 99 (pill).

## Type
Family: Instrument Sans (variable, wght 400–700), system fallback. Weights used: 400, 500 (dominant), 600.
Sizes (px→sp): 9.5, 10, 10.5, 11, 11.5, 12, 12.5, 13, 13.5, 14, 15, 16, 17, 18, 19, 20, 22, 24, 26, 36, 38, 42, 52.
Letter-spacing: .06em (uppercase labels, 35), .05em (tags), .04em (chips), −.01em/−.02em/−.03em (large numerals), .14em (rare).
₹ is not in the bundled font; the comp falls back to the system face.

## Borders
Every border is **0.5px** (169 uses). On Android: `Dp.Hairline`.

## Icons
Tabler Icons webfont (`ti ti-<name>`), 70 distinct glyphs in the comp plus the 63 seeded `icon_asset` rows. Subset to `core/ui/src/main/res/font/tabler_icons.ttf`.

## Reference geometry
Phone frame 460×940 (screenshots at 2×). Bottom nav ≈ 120px tall with a raised 46px "+" button; screen horizontal padding 16px.

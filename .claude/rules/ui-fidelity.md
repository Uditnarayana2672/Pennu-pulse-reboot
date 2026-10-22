# UI fidelity (P6): the anti-drift loop

Applies to every screen. The comp (design/reference/Penny_Pulse.html) is a LAYOUT contract, never a data source.

## The loop, per screen
1. Tokens only. No `Color(0x…)`, no raw dp/sp in :feature:* or :app (`tools/check_tokens.sh`). Everything comes from `PennyTheme`.
2. Shared components only. A screen file never draws a card, pill, bar or row itself; it uses :core:ui.
3. Targets are rendered: `node design/tools/shoot.mjs` writes `design/reference/html/<theme>/<screen>.png` (390x844 @2x, plus `-full.png`).
4. One Roborazzi test per screen per theme in the same frame. Compare against the target by LOOKING at both, then list every
   difference (element, expected, actual, fixed?). "Matches" is not allowed until that table is empty. Use the `pixel-reviewer` agent.
5. Numbers come from the DOM: read `getBoundingClientRect()` / `getComputedStyle()` in headless Chromium, never guess.

## CSS -> Compose
- 1 CSS px = 1 dp (size) = 1 sp (font). Radii, padding, gap: same number.
- line-height -> `TextStyle.lineHeight` in sp with `LineHeightStyle(Center, Trim.None)`; includeFontPadding = false.
- letter-spacing .09em -> `(0.09 x fontSizeSp).sp`.
- 0.5px border -> hairline via `pennyBorder`, colour from a theme role.
- rgba()/color-mix(N%, transparent) -> `color.copy(alpha = N/100f)`.
- flex:1 -> `weight(1f)`; gap -> `spacedBy`; min-width:0 + ellipsis -> `maxLines = 1, overflow = Ellipsis` in a weighted child.
- position:absolute ticks/markers -> `Box` + `offset`/`drawBehind` inside `BoxWithConstraints`, never a magic pixel value.
- Never add padding "to make it look right": if it needs it, the measurement in step 5 is wrong.

## Sample data
Every figure, name, date, account and category in the comp is sample data. `scripts/check-no-sample-data.sh` scans src/main for
`design/sample-data-blocklist.txt` (run by `./gradlew check` and a PostToolUse hook). Append new sample values when you meet them.

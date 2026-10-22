# P6 — Four themes across the whole app + a working Analysis page

Paste everything below the line into Claude Code. Run it as **five short sessions (A→E)**, `/clear` between them. Each session ends by updating `progress.md`, so the next one starts from facts, not memory.

Before the first session, put these in the repo (they come with this prompt):

| File | Goes to |
|---|---|
| `Penny_Pulse.html` | `design/reference/Penny_Pulse.html` |
| `shoot.mjs` | `design/tools/shoot.mjs` |
| `sample-data-blocklist.txt` | `design/sample-data-blocklist.txt` |
| `check-no-sample-data.sh` | `scripts/check-no-sample-data.sh` |

---

## ROLE AND GROUND RULES

You are finishing the Android app (Kotlin, Jetpack Compose, Room, Hilt) in this repo. Home, Add, Records, Budget, Settings, Accounts, Categories and App lock already exist and work. This task has two goals:

1. Re-skin **every existing screen** to the new design in `design/reference/Penny_Pulse.html`, with four user-selectable themes.
2. Build the **Analysis** page, fully functional against the real Room data.

Read `CLAUDE.md`, `progress.md`, `specs.md` and `architecture.md` first. If anything here conflicts with `architecture.md` or the Room schema, **the schema and the ADRs win**. Stop and tell me; do not work around it. Surface every ambiguity as a numbered question and wait. Do not resolve it yourself.

### The comp is a LAYOUT contract, not a DATA source (critical)

Every number, name, date, account and category in the HTML is **sample data**. `₹1,27,500`, "Remitences", "28 Jul – 27 Aug", "Bank Balance", the 16 categories, the August daily arrays — all of it is placeholder.

- Never put a value from the comp into production code. Every figure is computed from Room by a domain use case; every label the user typed comes from the database.
- Amounts the user enters (income, limits, balances) are **user input**: stored as integer paise (`Long`), validated, and formatted for display in the Indian grouping (`1,27,500`). They are never string literals and never hard-coded defaults.
- Previews and tests may use fixtures, but only in a `preview/` package or `src/test` / `src/androidTest`.
- Enforcement: `scripts/check-no-sample-data.sh` scans `src/main` for every string in `design/sample-data-blocklist.txt`. Wire it into `./gradlew check` and into a PostToolUse hook in `.claude/settings.json`. When you meet a new sample value in the comp, append it to the blocklist.

### The comp's fonts are a stand-in

The HTML uses `system-ui` for sans text. The Android app keeps **Instrument Sans** (already in `design/assets`) in all four themes. **Fraunces** (bundled, OFL licence) is used for headings and the wordmark in **Parchment and Royal only**; Midnight and Daylight use Instrument Sans for headings. Money and other figures use tabular numerals (`fontFeatureSettings = "tnum"`).

### Stop-and-decide protocol

When you hit a decision not covered here, stop, write the question and your recommendation, and wait. Do not stub it and move on. Pre-answered decisions are marked **[DECIDED]**.

---

## HOW TO MATCH THE UI EXACTLY (the anti-drift system)

Mis-alignment happens when a model translates CSS to Compose "by eye" with no feedback. This task replaces that with measurement. You follow this loop for **every screen**:

1. **Tokens only.** No raw `Color(0x…)`, no raw `dp`/`sp` literals in feature code. Everything comes from `PennyTheme` (colour roles, spacing, radii, type scale). A hook rejects violations (see Session A).
2. **Shared components only.** Screens are assembled from components in `:core:ui`. A screen file never draws a card, pill, bar or row itself.
3. **Targets are rendered, not imagined.** Run `node design/tools/shoot.mjs` to produce `design/reference/html/<theme>/<screen>.png` (390×844 @2×, plus `-full.png` for scroll length). Those are the pixel targets. The older `design/reference/*.png` are the previous design. Ignore them for styling.
4. **Compose screenshot test per screen per theme** (Roborazzi), same 390×844 @2× frame. After each screen, compare your capture with the target, **looking at both images**, then list every difference you can see in a table (element, expected, actual, fixed?). Do not say "matches" until that table is empty. If a `pixel-reviewer` subagent exists in `.claude/agents/`, use it so the comparison runs in a clean context.
5. **Numbers come from the DOM.** When two things differ by a few pixels, don't guess. Open the HTML in headless Chromium and read `getBoundingClientRect()` and `getComputedStyle()` for that element, then express the result in Compose.

**CSS → Compose conversion rules (apply exactly):**

- 1 CSS px = 1 dp for sizes, 1 sp for font size. Radii, paddings, gaps: same number in dp.
- `line-height` → `TextStyle.lineHeight` in sp, and set `LineHeightStyle(alignment = Center, trim = None)`. Set `includeFontPadding = false`. Compose and CSS place text differently otherwise.
- `letter-spacing: .09em` → `letterSpacing = (0.09 × fontSizeSp).sp`.
- `0.5px` borders → `0.5.dp` hairline via `Modifier.border`, colour from the theme role.
- `rgba()` and `color-mix(... N%, transparent)` → `color.copy(alpha = N/100f)`.
- `flex:1` → `Modifier.weight(1f)`. `gap` → `Arrangement.spacedBy`. `min-width:0` + ellipsis → `maxLines = 1, overflow = Ellipsis` inside a weighted child.
- `position:absolute` ticks and markers → `Box` + `Modifier.offset`/`drawBehind` inside a `BoxWithConstraints`, never a magic pixel value.
- Do not insert padding "to make it look right". If it needs extra padding, the measurement in step 5 is wrong. Redo it.

---

## SESSION A — Foundation: tokens, theme engine, guards

**Goal:** one source of truth for four themes, and the guard rails that keep later sessions honest.

1. **Read the comp's theme blocks** (`:root[data-theme="midnight|daylight|parchment|royal"]`) and port them 1:1 into a `PennyColors` data class (roles: `bg, surf, raised, ink, muted, dim, line, divider, track, accent, onAccent, c1..c4, pos, neg, ok, warn, bad, grid, axis`, plus the donut ramp `d1..d9`, plus heat ramp `h1..h5`). Copy hex values from the file. Do not retype from memory. Add one `ThemeId` enum (MIDNIGHT, DAYLIGHT, PARCHMENT, ROYAL).
2. **Theme engine.** `PennyTheme(themeId)` provides colours via a `CompositionLocal`, plus spacing, radii, type scale (Instrument Sans everywhere; Fraunces for heading roles in Parchment/Royal). Also set the Material3 colour scheme from the same roles so stock components agree.
3. **[DECIDED] Persistence and default.** Selected theme is stored in DataStore. Default for existing installs = **Midnight** (the current look, no surprise on update). Read it before first frame (splash holds until loaded) so there is no flash of the wrong theme. The theme is chosen manually. Do not follow system dark mode.
4. **Settings → Appearance.** The 4-card theme picker exactly as in the comp (each card previews its own palette; selected card has the check). Tapping applies immediately app-wide.
5. **Shared components in `:core:ui`** (each with a preview in all four themes): `PennyCard`, `SectionLabel`, `StatusPill`, `BudgetProgressBar` (see Session B), `IconTile`, `ListRow`/`RowGroup`, `Segmented`, `PeriodNavigator`, `PennyTopBar`, `PennyBottomNav` (order **Home · Records · ⊕ · Budget · Analysis**; ⊕ is the raised circular button), `AmountText`.
6. **Guards.** (a) `.claude/rules/ui-fidelity.md` containing the five-step loop and the conversion rules above; (b) detekt/Konsist or grep rule: no `Color(0x`, no `.dp`/`.sp` literals outside `:core:ui`'s theme files, no `@Composable` drawing a card outside `:core:ui`; (c) the sample-data hook; (d) Roborazzi set up with the fixed 390×844 @2× frame and a `/pixel <screen>` command that records, diffs against the target and prints the difference table.
7. Install and run `shoot.mjs` once, commit the generated PNGs under `design/reference/html/`.

**Exit gate:** build green, theme picker switches all four themes on the screens that exist, `check-no-sample-data.sh` passes, guard rules fail on a deliberately bad commit (prove it, then revert). Update `progress.md`. **Stop and show me.**

---

## SESSION B — Re-skin every existing screen

**Order:** Budget → Home → Records → Add (Expense/Income/Transfer) → Categories → Accounts → Settings → App lock → bottom nav / top bars. One screen at a time. For each: run the 5-step loop, produce the difference table, fix until empty, then move on. Do not batch.

**Budget bar (user-approved reference, reproduce exactly)**

- Track: 4dp high, full width, `track` colour. Fill: a horizontal gradient `ok → warn (62%) → bad (100%)` **anchored to the full track width**, clipped to the spent fraction. A 30%-spent row shows only the green end.
- **Pace tick:** 1.5dp vertical mark in `ink` @55%, at `periodElapsedFraction` along the track, extending 3dp above and below the bar.
- **Status pill** (tinted 17% background, solid text colour): `Under pace` / `On pace` → ok; `Over pace` → warn below 90% spent, bad from 90%; `Breached` (spent > limit) → bad.
- Row: icon tile, name, caps sub-line (`BUCKET · committed` or `BUCKET · flex N`), pill, bar, footer `₹spent spent of ₹limit` left and `₹left left` / red `₹over over` right.
- `periodElapsedFraction`, spent, limit and bucket come from the Budget use cases. **Nothing is hard-coded.** Pace is `(today − periodStart) / (periodEnd − periodStart)`, clamped 0..1, using the device time zone (C-11, C-12).

**Behaviour must not change.** This session changes appearance only. No schema changes, no use-case changes, no new navigation. If a design element needs data you don't have, stop and ask.

**Exit gate per screen:** screenshot tests green in all four themes, difference table empty, `check-no-sample-data.sh` green. After the last screen: run the app on the device in each theme and confirm no screen is left in the old style (grep for usages of the old colour constants; there must be zero). Update `progress.md`. **Stop and show me.**

---

## SESSION C — Analysis: data layer (no UI yet)

**[DECIDED] Period.** Analysis uses the **same budget period** as Budget/Records (`profile.month_start_day`), with prev/next navigation, forward cap per C-15. (The comp says "August 2026" only because it is sample data.)

**Definitions (put these in `specs.md` as S-AN-*, then implement exactly):**

- **Expense / Income:** sum of `txn` with `direction` = expense / income in the period, by `occurred_at` in the device time zone. **Transfers are excluded everywhere** (ADR-09). Categories in `EXCLUDED` bucket are still real spending and are included. Say so in the UI sub-label only if I ask.
- **Total** (header) = income − expense. Negative shows with a minus sign and the `neg` colour.
- **Category rollup:** group by the category the transaction points to, resolved through `merged_into_category_id` (ADR-11) so merged categories roll into their target. Archived categories keep their history.
- **Share %:** each category's share of the type total. Rounded with the **largest-remainder method** so the displayed percentages sum to exactly 100.00.
- **Overview ordering:** descending by amount, ties by name. Donut shows the **top 8**, the rest merged into one **"Other (n)"** slice. The list below shows every category, with bar and %.
- **Account Analysis:** per account, expense and income in the period. A transaction with no account goes in an **"No account"** row (C-28). Deleted accounts with history appear under their stored name.
- **Flow:** one value per **day of the period** (including zero days). The calendar grid lays the period out Sun–Sat with leading/trailing blanks; periods can be 28–31 days and can straddle two months, so label each cell with the day-of-month and mark the month change.
- **Heat/intensity** in the calendar: 5 steps, relative to the period's own max day; 0 = empty cell.

**Implementation:**

- Aggregation happens **in SQL** (`GROUP BY`, `SUM`) in Room DAOs, never by loading all transactions and looping in Kotlin. Expose `Flow<AnalysisSnapshot>` so the page updates live when a transaction is added or edited.
- Domain layer (pure Kotlin, in `:core:domain`): `AnalysisSnapshot(period, totals, accountRows, expenseRollup, incomeRollup, expenseDaily, incomeDaily)` and the pure functions for ranking, Other-grouping, largest-remainder %, and calendar layout. These are unit-tested without Android.
- Money is `Long` paise throughout; floats never touch money. Chart pixel maths may use floats only at draw time.

**Tests (named, passing, listed in `progress.md`):** empty period; single category (100%); two categories 50/50 with an odd total (sum = 100.00); 20 categories (Other n = 12); category merged mid-period; archived category; transfer present (excluded); transaction without account; refund as income; 31-day, 28-day and month-straddling periods; day with zero spend; DST/time-zone edge at midnight; 10,000-transaction performance (query < 50 ms on a mid device, state your measured figure).

**Exit gate:** domain + DAO tests green, performance number recorded, `specs.md` updated. **Stop and show me the definitions as implemented.**

---

## SESSION D — Analysis: UI

Build `feature/analysis` using only `:core:ui` components plus the chart composables below. Reference screens: `design/reference/html/<theme>/analysis-*.png` for the five panes.

**Header:** period navigator; three totals Expense / Income / Total; a dropdown selector (Account Analysis, Expense Overview, Expense Flow, Income Flow, Income Overview). **Default pane: Expense Overview.** Remember the last-selected pane per session, not across launches.

**[DECIDED] Charts are hand-drawn with Compose `Canvas`, no chart library.** There are three shapes, the design needs pixel control, and it keeps the four theme palettes exact.

1. **Donut** (`DonutChart`): top-8 + Other, stroke width as in the comp, 1.5dp gap between slices in `bg` colour, total in the centre, colours from the donut ramp `d1..d8` (Other = `dim`). Legend beside it. Slices thinner than the gap are not labelled. Tapping a slice or list row highlights both.
2. **Grouped bars** (`AccountBarChart`): expense in `neg`, income in `pos`, one pair per account, y-axis labels left (no overlap with bars), max label never overlapping the first bar.
3. **Line** (`FlowLineChart`): daily values, thin 2dp line in `neg` (expense) or `pos` (income), y-axis ticks at nice round numbers using the user's currency format, x labels at start / middle / end only, last label never clipped. Handle all-zero and single-point series.
4. **Calendar grid** (`FlowCalendar`): per-day amount, intensity from the heat ramp; amounts abbreviated (`12.4k`) so a cell never overflows; today outlined; empty days dimmed.

**Rules for charts:** all colours from theme roles (never hard-coded); every chart has a text alternative (`semantics { contentDescription }` summarising the figures), and the list below each chart carries the same data in text; no information by colour alone (status and series are always labelled); respect large font scale: the legend and list wrap, the chart does not break.

**States:** loading (skeleton, no spinner flash under 150ms); empty period ("Nothing recorded in this period" + link to Add); error (retry); single-category; very long category names (ellipsis); huge amounts (`₹99,99,99,999.99` fits).

**Screenshot tests:** all five panes × four themes, plus empty-state in Midnight and Parchment. Fix until the difference table is empty (5-step loop).

**Exit gate:** on a real device with real data, all five panes render, switching theme re-skins them live, adding an expense from the + page changes the Analysis numbers immediately when you return. Update `progress.md`. **Stop and show me.**

---

## SESSION E — Hardening and the final sweep

1. Run the full test suite, ktlint, detekt, `check-no-sample-data.sh`. Report numbers.
2. Walk every screen in all four themes on the device. For each, record a pass/fail line with a screenshot path.
3. Accessibility: touch targets ≥ 48dp, text contrast checked per theme against the roles (report any pair under 4.5:1 for body text, 3:1 for large text; do not silently change a palette, report it), TalkBack reads each Analysis pane sensibly.
4. Large font scale (1.3×) and small screen (360×640): nothing clipped or overlapping on Home, Budget, Analysis.
5. Process death on Analysis restores the selected pane and period (C-29 pattern).
6. Update `progress.md` (status table, session log, every S-AN-* requirement ticked only with a test or screenshot as proof) and `specs.md`. Commit.

**Final report format:** what changed, the list of anything that deviates from the comp and why, any remaining difference-table rows, open questions.

---

### Definition of done for P6

- All 9 screens match the rendered targets in all four themes, with passing screenshot tests.
- Theme picker works, persists, and has no first-frame flash.
- Analysis shows the five views from live Room data; numbers reconcile with Records and Budget for the same period (transfers excluded, merged categories rolled up).
- Zero sample values in `src/main`; hooks and CI enforce it.
- `progress.md` and `specs.md` updated; nothing marked done without proof.

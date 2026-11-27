# Visual spec v2: the forecast line and the month-end cards (P17 parts E and E2, LLD 23 §6.4–6.5)

v2 adds variants to [visual spec v1](README.md). No kind was added or changed, and every
v1 spec reads as before. The sample is locked by `VisualFormatTest` (`android/core/formats/src/test/resources/visuals/line_forecast.json`).
A phone older than P17 skips the new keys. Such a phone never builds these charts, because charts are built on the phone that draws them.

## New keys

| Key | Meaning |
|---|---|
| `variant` | `"forecast"`; absent or null on every other chart. A forecast needs `v` ≥ 2. |
| `todayIndex` | Axis position of today. It is always the last actual point. |
| `todayLabel` | The word shown at today. |
| `marks` | `[{ "label", "index" }]`: captioned due dates. `index` is null when the date is beyond the drawn axis (a chart with nothing to project). |
| `note` | One line under the chart. |

## Series roles

All series share the spec's unit. Y is a running total in minor units.

| Role | Count | Points |
|---|---|---|
| `PRIMARY` | exactly 1 | Actual spending, from the first day of the period to today. |
| `FORECAST` | 0 or 1 | Today to the end of the period, drawn dashed. Its first x is the last actual x. Without it, nothing is projected. |
| `WHAT_IF` | 0 or 1 | Same days as `FORECAST`, drawn dashed in a second colour. |
| `RANGE_LOW`, `RANGE_HIGH` | both or neither | Same days as `FORECAST`; drawn as a light band. |
| `LIMIT` | 0 to 2 | One point each, a horizontal line: the budget, and a reserve if one ever exists. |

The axis is the actual points followed by the forecast points after today, at most 60 in total.

## One source for chart and text

The phone builds the chart (`ForecastVisual`) and the sentences (`ForecastFindings`) from the same `ForecastResult`. The
chart's `FORECAST` line ends at the total the text states, and `ForecastVisualTest` asserts it. `alt` is written from the same
result.

## Month-end cards (P17 part E2)

The comp is [`design/forecast-cards/comp.html`](../../design/forecast-cards/comp.html), approved by Udit on 28 Nov 2026.
`ForecastCards` returns the specs in this order: the forecast chart, the split bar, up to two category cards, at most one habit
card, and the changes list. Everything after the chart appears only when something is projected to be over. A question about
one category has no category card, because the chart already is one. The cards are display only.

| Variant | Kind | What it uses |
|---|---|---|
| `split` | `HBAR` | One series, the parts of the excess (at most 8). `greyIndex` is the grey "Everything else". `lines` says what other limits take back. |
| `forecast` with no `todayLabel` | `LINE` | A category card: the small chart with no axis, plus `badge` (status), `subtitle` and `lines` (highest days or purchases, and days above the allowance). |
| `habit` | `CALENDAR` | One point per day of the period with the amount paid. `todayIndex`, `leadingBlanks` (empty cells before day one; Monday first), 7 `columns` headings, `stats` (`label`, `value`), `subtitle`, and `note` as the legend. |
| `changes` | `TABLE` | One point per change with its saving. The series name is the phrase around it (`save {value}`). `lines`: the total first, then where it leaves you. |

| New key | Meaning |
|---|---|
| `subtitle`, `badge` | Under the title, and the status word beside it. |
| `lines` | Sentences under the drawing. |
| `stats`, `columns`, `leadingBlanks`, `greyIndex` | As in the table above. |

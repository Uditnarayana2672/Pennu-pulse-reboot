# Visual spec v2: the forecast line (P17 part E, LLD 23 §6.4)

v2 adds one thing to [visual spec v1](README.md): a `LINE` with `"variant": "forecast"`. No kind was added or changed, and every
v1 spec reads as before. The sample is locked by `VisualFormatTest` (`android/core/formats/src/test/resources/visuals/line_forecast.json`).
A phone older than P17 skips the new keys. Such a phone never builds this chart, because charts are built on the phone that draws them.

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

# Content section (v1)

The `content` section of the signed config, and the copy bundled in the app (`app/src/main/assets/content/bundled.json`). Reader: `core/formats` `Content.kt` (`ContentParser`), model in `core/domain` (`ContentItem`). Design: LLD 18 §1-§2, Quote Engine, Post-Log Insights.

```json
{
  "version": 1,
  "items": [
    {
      "id": "q-franklin-leak",
      "type": "quote",
      "lang": "en",
      "tags": { "situation": ["small_leaks"], "tone": "cautionary" },
      "body": "Beware of little expenses; a small leak will sink a great ship.",
      "source": "Benjamin Franklin, The Way to Wealth (1758)"
    }
  ]
}
```

| Field | Rule |
| --- | --- |
| `id` | Unique, stable. A repeated id keeps the first. `content_shown` remembers rotation by id, so never reuse one for different text. |
| `type` | `quote`, `insight_text` or `tip`. Any other type (`lesson`, `ad`, ...) is ignored until the code that uses it exists. |
| `lang` | Language code, lower-cased. The phone's language is preferred; English is the fallback. |
| `tags.situation` | One or more situation keys (below). Required. |
| `tags.tone` | `encouraging`, `cautionary`, `celebratory` or `reflective`. **Required for a quote.** |
| `body` | Up to 400 characters. An `insight_text` body may hold `{placeholders}`. |
| `source` | **Required for a quote** (the attribution, FC-119). Original lines are `"Penny Pulse"`. |

## Situations the rules ask for
- Quotes: `essential`, `budget_crossed`, `big_purchase`, `small_leaks`, `income`, `milestone`. There is no default situation; the default never fills the slot.
- Insight wording: `pace_over`, `pace_on`, `pace_under`, `vs_last_month_less`, `vs_last_month_more`, `repetition`, `streak`, `first_expense`, `first_income`, `no_spend`.
- Placeholders per insight: pace `{category} {percent} {elapsed}`; last month `{amount} {category}`; repetition `{count} {category} {days}`; streak `{days}`; firsts `{category}`; no-spend `{count}`. Wording that names a value its insight does not supply is skipped, never shown half-filled.
- An `essential` quote must never be `cautionary` (the rule also enforces it).

## Reading rules (P9-C6, S4-C5)
A section that is not `version` 1 gives nothing. A bad item is skipped on its own; the rest applies. For each type with no valid item in the config, the bundled copy is used instead, so a missing or broken section never leaves a slot empty and never crashes. `ConfigSourceFilesTest` keeps `prod.json`, `test.json` and the bundled copy identical, and the seed to the Franklin quote plus original "Penny Pulse" lines until Udit adds verified ones.

## Limits that go with it (`limits` in the config)
`mistakeCheck`, `budgetWarning` (`thresholds`), `quotes` and `insights`: whole numbers only, each field falls back to the decided default when missing or bad. The published values are the defaults; `ContentRepositoryTest.thePublishedLimitsAreTheDecidedDefaults` locks that.

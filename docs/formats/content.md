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
| `type` | `quote`, `insight_text`, `tip` or `template` (from P13 part F). Any other type (`lesson`, `ad`, ...) is ignored until the code that uses it exists; an older app ignores `template` the same way. |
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

## Templates (P13 part F, PP-D103 R6)
A `template` item is one fixed line Penny says without a model: a workflow's answer, an ask-back, a refusal, a reply. Its first `situation` is its key; there is one item per key and language, with ids like `t-<key>-<lang>`. A workflow's `explain.template` names the key (`tmpl.spend_in_period`).
- Keys: `tmpl.<workflow>` and its variants `tmpl.<workflow>.<variant>` (template answers and, for an explanation workflow, the line shown when the explanation is not available), `title.<workflow>` (chart titles); Penny's own lines `ask.<TEMPLATE>`, `chip.paid`, `chip.paid_different`, `chip.not_paid`, `chip.savings`, `refuse.<kind>`, `reply.<kind>` (including `reply.no_data`, `reply.no_budget`, `reply.step_failed`, `reply.explain_unavailable`, `reply.no_advice`), `suggest.1`..`suggest.3`, `note.not_paid`, `note.waiting`.
- Variants: a step result can ask for a variant (`over`, `none`, `all`, `up`, `down`, `share`, `negative`, `within`, ...); the variant line is tried first, then the plain key.
- `{placeholders}` are filled by code from the workflow's step results (amounts as `₹1,234`, percentages as `66%`, dates as `3 Jul`), under the plain name or `s<step>.<name>`. `{name|one|many}` picks `one` when the value is exactly 1 and `many` otherwise, so a count reads right in every language (`{count} {count|account|accounts}`, Hindi `{count|खाते|खातों}`); the verb can sit inside the forms (`{n|है|हैं}`), and `#` inside a form stands for the value (`{n|the entry|the # entries}`). Add this only where the singular differs; a line whose singular and plural are the same needs nothing. A line that names a value the results do not hold falls back to English, then to the plain key, then to the built-in line; it is never shown half-filled.
- Resolution: the user's language, else English, else the line built into the app. No tone or source. `ConfigSourceFilesTest` checks the templates exist in en, hinglish and hi; `WorkflowRunnerTest` runs every starting workflow against them.

## Reading rules (P9-C6, S4-C5)
A section that is not `version` 1 gives nothing. A bad item is skipped on its own; the rest applies. For each type with no valid item in the config, the bundled copy is used instead, so a missing or broken section never leaves a slot empty and never crashes. `ConfigSourceFilesTest` keeps `prod.json`, `test.json` and the bundled copy identical, and the seed to the Franklin quote plus original "Penny Pulse" lines until Udit adds verified ones.

## Limits that go with it (`limits` in the config)
`mistakeCheck`, `budgetWarning` (`thresholds`), `quotes` and `insights`: whole numbers only, each field falls back to the decided default when missing or bad. The published values are the defaults; `ContentRepositoryTest.thePublishedLimitsAreTheDecidedDefaults` locks that.

## Affordability templates (`tmpl.afford.*`, P19 part D)

One item per key and language, id `t-tmpl.afford.<key>-<lang>` (`en`, `hinglish`, `hi`), body at most 400 characters. The keys are every entry of `ReportKeys.ALL` (verdicts, why, past, when, options, envelope, risk, change, chips, confidence, assumptions) plus `distress`, `security` and `chip.contribution`. Money in the report is a reference token (`{r1.rep.m3_free}`); a template never puts a currency sign before it, because `privacy.fill` writes the amount on the phone. `AffordTemplatesShippedTest` checks that the keys exist in all three languages and that `test.json`, `prod.json` and `bundled.json` agree.

# Answer brief (v1)

The answer brief is what code tells the composer about one answer (LLD 24 §21.4, P19 part E). It is built on the phone for every Penny answer, goes to the server as `body.brief` of purpose `compose`, and is written by `AnswerBrief.toJson()`. A brief never holds a balance, an income or a goal amount as a number: money is a reference such as `{r1.low}` or `{G1.target}` (AF-C9). Adding a key is fine; removing or renaming one, or changing a value's meaning, needs a new `v`. A phone that reads a brief with another `v` ignores it.

| Key | Type | Meaning |
| --- | --- | --- |
| `v` | int | Format version, `1`. |
| `intent` | string | What was asked: the playbook or workflow id (`afford_purchase`, `total_spent`, ...). |
| `shape` | string | `QUICK_FACT`, `VERDICT`, `DIAGNOSIS`, `PLAN`, `COMPARISON`, `HEADS_UP`, `PROGRESS` or `TOUGH_MOMENT` (LLD 24 §21.7). Chosen by code. |
| `headline` | object | `code` (the engine's verdict code), `polarity` (`POSITIVE`, `NEGATIVE`, `NEUTRAL`; the verdict guard compares the lead sentence with it), `refs` (references the lead uses) and `text` (the code-written lead sentence, references included). |
| `facts` | array | Each `{id, text_key, text?, ref?, date?, role?, meaning}`. `text` is the code's own wording with references; `meaning` is plain (`vs_plan_pct`, `vs_usual_pct`, `trend`, `rank_in_month`, `share_of_income_pct`, `days_to_salary`, counts, dates); `role` says where it sits in the shape (`why`, `option`, `risk`, `change`, `goal`, `cause`, `meaning`, `lever`, `step`, `safe`, `diff`, `fix`, `number`, `unlock`, `support`, `heads_up`, `context`). |
| `person` | object | `goals` (`{name_ref, target_ref?, due?}`), `preferences`, `context`, `thread_links` (what was found earlier in this chat). Money only as references. |
| `mood` | array | Signals worked out by code: `near_broke`, `over_budget`, `doing_well`, `distress`, `first_time`, `repeat_topic` (§21.5). |
| `must_include`, `may_include` | array | Fact ids the answer must or may cover. |
| `visual` | object? | `{kind, variant?, from?}` when the shape has a visual. |
| `followups` | array | Chip labels the app will show (at most 3). The composer does not write them. |
| `length` | object | `{min_words, max_words}` of the shape (config `voice.lengths.<shape>` can change them). |
| `language` | string | `en`, `hinglish` or `hi`. |
| `heads_up_prefix` | bool? | Present and true when a one-line heads-up opens the answer (near broke). |
| `basis` | string? | Present only when estimates or defaults were used; then, and only then, an italic basis line is allowed. |

The compose call body is `{brief, thread, exemplars, language}` plus `repair` (`[{sentence, reason}]`, one repair call), or `rewrite` (`[{rule, detail}]`) with `previous`, under the same request id. `thread` is the masked session thread (≤ 400 tokens). `exemplars` are `[{question, brief, answer}]` for the shape and language.

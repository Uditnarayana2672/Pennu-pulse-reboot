# Playbook file, workflow format v2 (P16a part D)

A playbook is a workflow the agent may follow, check and change (LLD 22 §6). Code runs the opening steps; then the cloud agent may add
reads, ask, propose and revise the rest of the plan within the limits in `agent`. Defined in `core/formats` `Playbook.kt`, run by `core/ai`
`playbook/PlaybookRunner`, locked by `PlaybookFormatTest` (frozen samples in `core/formats/src/test/resources/playbooks`) and the shipped files
in `config/source/test.json` by `ShippedPlaybooksTest`.

## Where it ships
In its **own** signed-config section, `playbooks` (an array), next to `workflows`. A phone from before v2 ignores the key and keeps running
the v1 file of the same id from `workflows`; that is why each converted playbook keeps its v1 file. (A v2 file read as a v1 file has no
`steps`, so even if one landed in `workflows` it would be skipped, not mis-run.) The v1 runner is unchanged and answers every v1 file.

## Fields
| Field | Meaning |
| --- | --- |
| `format` | `2`. (`version` is still the file's own revision, as in v1.) |
| `id`, `version`, `minAppVersion`, `featureKey`, `examples` | As v1 (`featureKey` and a flat `examples` list, not the LLD sketch's `feature` and per-language map, so one shortlist and one gate serve both formats). |
| `goal`, `returns` | One line each, for the model's playbook card: what the playbook is for and what a finished answer contains. |
| `slots[]` | `{name, type, required, default, resolve, ask}`. `type` is a v1 `SlotType`. `resolve` names a code resolver that fills the slot from the user's data before anyone is asked: `over_pace_categories`, `top_categories`, `default_period`, `default_account`, `last_entries`, `profile_income`. `ask` is the ask template when nothing resolves. |
| `open[]` | `{id, action, args}`: read tools run on the phone before any model turn, ids `r1`, `r2`, ... in order. `$slot` takes the slot's value; a blank value drops the argument. They only read and never depend on each other, so they run together. |
| `agent.mode` | `none` (template only, no model), `explain` (one turn writes the answer) or `investigate` (may add reads). |
| `agent.extraTools`, `agent.maxExtraSteps` | Reads the agent may add, and how many calls it may make on top of `open` (0 to 6). |
| `agent.mayAsk`, `agent.mayRevisePlan` | May the model ask the user (look-before-ask still applies); may it skip or replace pending steps (the plan's revision budget still applies). |
| `agent.mayPropose` | Write actions it may propose: `set_budget` and `copy_budgets_from_last_month`. They land as rows in the review form, never as writes. Needs `mode: investigate`. |
| `agent.guidance` | One to three lines on what a good answer contains. |
| `answer.template` | Content-library key used when the agent cannot run (offline, no uses left, cloud down). Required. |
| `answer.visual`, `answer.maxWords`, `answer.followups` | As the LLD; `visual` is not used yet (the model's answer carries its own visual spec). |

## Reading v1 as v2
`Playbooks.fromV1(file)`: `steps` become `open` (`r1`...), `explain.instruction` becomes `guidance` and `mode: explain` (no instruction: `mode: none`),
`explain.template` becomes `answer.template`; no extra tools, no ask, no proposal, no plan revision.

## Rules
- A file is runnable only when it validates (`PlaybookValidator`), its `minAppVersion` is not newer than the app, every `open` action and
  `extraTools` entry is a read tool of this build, every step argument is one that tool takes, and every `mayPropose` action is one the loop
  can turn into review rows. Otherwise it is skipped and the question falls back to its v1 workflow.
- Adding fields is fine (unknown keys are ignored). Removing or renaming one needs `format: 3`.
- A proposal's money is always a reference (`{r1.row3.limit}`) the phone fills in; a literal number from the model is refused twice and then the
  plan falls back to the free "Copy last month's budget" row (BG-10).

## Shipped in `config/source/test.json` (test channel only, as the v1 workflows are)
`overspend_why`, `budget_health`, `month_summary`, `can_i_spend`, `compare_last_month` (converted from v1; their v1 files stay) and the new
`plan_budget`. The other 21 workflows stay v1.

`diagnose_spending` (P17 part F, LLD 23 §8.3) is new and has no v1 twin. It answers the overspending questions of `overspend_why`
and `budget_tight` on phones that can run it; their v1 files stay for older phones (SB14). It differs from the others:
- its opening step has no `args`: the phone builds the question frame from the user's words and hands it to the tool beside the
  arguments, because a follow-up can exclude entry ids and those never leave the phone;
- the phone's own answer is complete before the model turn, and replaces a model reply that fails a guard;
- it has no `extraTools`: with any other card beside its own, the turn doesn't fit the tool-card context budget.

## Shipped: `afford_purchase` (P19 part D)

`afford_purchase` ships in `config/source/test.json`: mode `explain`, opens on `afford_check` (args `amount`, `deadline`, `emi`), `extraTools` empty, `maxExtraSteps` 0, `mayAsk` false, `mayPropose` empty, `answer.template` `tmpl.afford`. `mayPropose` stays empty until part G: the validator only allows `set_budget` and `copy_budgets_from_last_month`, and only in `mode: investigate`. The answer is built on the phone from the layered report and the `tmpl.afford.*` content keys, so a template-only answer needs no model call.

## `answer.shape` (P19 part E)

`answer.shape` names the response shape of the playbook's answer (`quick_fact`, `verdict`, `diagnosis`, `plan`, `comparison`, `heads_up`, `progress` or `tough_moment`, LLD 24 §21.7). It replaces `answer.maxWords`: with a shape the model is told the shape and its word range, and `maxWords` is ignored. `maxWords` is still read so v1 and v2 files keep loading. An unknown shape is `unknown_shape`. A playbook with no shape gets one from the table in `ShapeSelector` (or config `voice.shapes`). Per-shape template keys are the answer brief's fact `text_key`s; a playbook's `answer.template` stays the offline fallback line.


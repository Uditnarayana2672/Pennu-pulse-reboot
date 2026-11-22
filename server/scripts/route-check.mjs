// P13 part J2: 100 handwritten messages (en, hinglish, hi) through the server's `route` purpose: the same prompt, tools and
// ICA adapter the hosted ai-converse uses (functions/_shared/relay.ts), called directly because the hosted function needs a
// signed-in phone with Play Integrity. Scores intent, amount and workflow accuracy. Not a pass bar yet (P13 part J2).
//
//   1. cd android && ./gradlew :core:aicloud:testDebugUnitTest --tests '*RouteCheckBodiesTest'
//        writes android/core/aicloud/build/route-check/bodies.json: each message as the exact body the phone would send
//        (prepared and masked on the phone's own code; ids and spans, never amounts or account names).
//   2. ICA_ENDPOINT=... ICA_API_KEY=... ICA_MODEL=... \
//        deno run --config server/supabase/deno.json --allow-env --allow-read --allow-write --allow-net server/scripts/route-check.mjs
//      or with --dry-run: a fake model that answers exactly as expected, to check the script itself (must print 100%).
//
// Writes server/scripts/route-check/last-run.md (copy the table into docs/progress.md). Only invented messages are sent;
// the key is read from the environment and never printed.

import { modelRelay } from "../supabase/functions/_shared/relay.ts";
import { icaHaiku } from "../supabase/functions/_shared/model/ica_haiku.ts";
import { PROMPTS } from "../supabase/functions/_shared/prompts/prompts.ts";

const here = new URL(".", import.meta.url);
const BODIES = new URL("../../android/core/aicloud/build/route-check/bodies.json", here);
const OUT = new URL("route-check/last-run.md", here);
const dryRun = Deno.args.includes("--dry-run");
const CONCURRENCY = 4;

const TOOL_INTENT = {
  log_entry: "LOG",
  setup: "SETUP",
  edit_entry: "EDIT",
  delete_item: "DELETE",
  undo: "UNDO",
  answer_question: "QUESTION",
  change_setting: "SETTING",
  open_screen: "NAVIGATE",
  help: "HELP",
  learned: "LEARNED",
  answer_ask: "ANSWER_TO_ASK",
};
const INTENT_TOOL = Object.fromEntries(Object.entries(TOOL_INTENT).map(([t, i]) => [i, t]));
const SHORT = { chitchat: "CHITCHAT", not_a_log: "NOT_A_LOG", out_of_scope: "OUT_OF_SCOPE", unclear: "UNCLEAR" };

function load() {
  try {
    return JSON.parse(Deno.readTextFileSync(BODIES));
  } catch {
    console.error("No bodies.json yet. Run step 1 in the header of this file first.");
    Deno.exit(2);
  }
}

/** The fake model for --dry-run: the calls the expectation describes, with amount ids looked up by value. */
function expectedCalls(item) {
  const amounts = [...(item.expect.amounts ?? [])];
  const last = item.body.words.length - 1;
  return item.expect.intents.map((intent) => {
    const words = [0, last];
    if (intent === "LOG") {
      const rupees = amounts.shift();
      if (rupees === null || rupees === undefined) {
        return {
          name: "log_entry",
          args: { words, direction: "expense", amount: "none_said", ask: { template: "ASK_MISSING_AMOUNT", slot_words: [0, 0] } },
        };
      }
      const id = Object.entries(item.amountPaise).find(([, p]) => p === rupees * 100)?.[0] ?? "none_said";
      return { name: "log_entry", args: { words, direction: "expense", amount: id } };
    }
    if (intent === "QUESTION") return { name: "answer_question", args: { words, workflow: item.expect.workflow ?? "none_fits" } };
    const kind = Object.entries(SHORT).find(([, i]) => i === intent)?.[0];
    if (kind) return { name: "reply_short", args: { words, kind } };
    return { name: INTENT_TOOL[intent] ?? "reply_short", args: { words, kind: "unclear" } };
  });
}

function provider(items) {
  if (!dryRun) {
    const need = (k) => Deno.env.get(k) ?? (console.error(`Set ${k} (see the header of this file).`), Deno.exit(2));
    return icaHaiku({ endpoint: need("ICA_ENDPOINT"), apiKey: need("ICA_API_KEY"), model: need("ICA_MODEL") });
  }
  const byWords = new Map(items.map((i) => [JSON.stringify(i.body), i]));
  return {
    id: "dry-run",
    async *call(req) {
      const item = byWords.get(req.messages[0].content);
      for (const c of expectedCalls(item)) yield { type: "tool_call", name: c.name, arguments: JSON.stringify(c.args) };
    },
  };
}

/** What the model said, read the way the phone reads it: intents in order, log amounts in rupees (null = asked), the workflow. */
function read(calls, item) {
  const intents = [];
  const amounts = [];
  let workflow = null;
  for (const c of calls) {
    let a = {};
    try {
      a = JSON.parse(c.arguments);
    } catch { /* a malformed call is UNCLEAR on the phone */ }
    if (c.name === "reply_short") {
      intents.push(SHORT[a.kind] ?? "UNCLEAR");
      continue;
    }
    intents.push(TOOL_INTENT[c.name] ?? "UNCLEAR");
    if (c.name === "log_entry") {
      const paise = item.amountPaise[a.amount];
      amounts.push(a.ask || paise === undefined ? null : paise / 100);
    }
    if (c.name === "answer_question" && workflow === null) workflow = a.workflow ?? null;
  }
  return { intents, amounts, workflow };
}

const same = (x, y) => JSON.stringify(x) === JSON.stringify(y);

async function run(relay, item) {
  const started = Date.now();
  try {
    const r = relay({ purpose: "route", body: item.body });
    let text = "";
    for await (const chunk of r.chunks) text += chunk;
    return { got: read(JSON.parse(text).calls, item), ms: Date.now() - started, tokens: r.tokens() };
  } catch (e) {
    return { got: { intents: ["ERROR"], amounts: [], workflow: null }, ms: Date.now() - started, tokens: 0, error: e?.name ?? "Error" };
  }
}

async function main() {
  const items = load();
  const relay = modelRelay({
    provider: (() => {
      const p = provider(items);
      return () => p;
    })(),
    templateWorkflows: new Set(),
  });
  const results = new Array(items.length);
  let next = 0;
  await Promise.all(Array.from({ length: CONCURRENCY }, async () => {
    while (next < items.length) {
      const i = next++;
      results[i] = { item: items[i], ...(await run(relay, items[i])) };
      Deno.stderr.writeSync(new TextEncoder().encode("."));
    }
  }));
  Deno.stderr.writeSync(new TextEncoder().encode("\n"));

  const score = (pick) => {
    const rows = results.filter((r) => pick(r) !== undefined);
    const right = rows.filter((r) => pick(r));
    return { right: right.length, total: rows.length };
  };
  const byLang = (lang) => (f) => (r) => r.item.expect.language === lang ? f(r) : undefined;
  const intentOk = (r) => same(r.got.intents, r.item.expect.intents);
  const amountOk = (r) => (r.item.expect.amounts ? same(r.got.amounts, r.item.expect.amounts) : undefined);
  const workflowOk = (r) => (r.item.expect.workflow ? r.got.workflow === r.item.expect.workflow : undefined);
  const pct = ({ right, total }) => (total ? `${right}/${total} (${Math.round((100 * right) / total)}%)` : "–");

  const sorted = results.map((r) => r.ms).sort((a, b) => a - b);
  const lines = [
    `Route check, ${new Date().toISOString().slice(0, 10)}, prompt ${PROMPTS.route.id}, model ${
      dryRun ? "dry-run (expected answers)" : Deno.env.get("ICA_MODEL")
    }`,
    "",
    "| | all | en | hinglish | hi |",
    "|---|---|---|---|---|",
    ...[["intent (every part, in order)", intentOk], ["amount (every log part; asked = none)", amountOk], ["workflow", workflowOk]].map(
      ([name, f]) => `| ${name} | ${pct(score(f))} | ${["en", "hinglish", "hi"].map((l) => pct(score(byLang(l)(f)))).join(" | ")} |`,
    ),
    "",
    `Median ${sorted[Math.floor(sorted.length / 2)]} ms, slowest ${sorted.at(-1)} ms, ${
      results.reduce((s, r) => s + r.tokens, 0)
    } tokens, ${results.filter((r) => r.error).length} errors.`,
    "",
    "Misses:",
    ...results.filter((r) => intentOk(r) === false || amountOk(r) === false || workflowOk(r) === false).map((r) =>
      `- ${r.item.id} "${r.item.text}": expected ${
        JSON.stringify({ i: r.item.expect.intents, a: r.item.expect.amounts, w: r.item.expect.workflow })
      }, got ${JSON.stringify({ i: r.got.intents, a: r.got.amounts, w: r.got.workflow })}${r.error ? ` (${r.error})` : ""}`
    ),
  ];
  Deno.writeTextFileSync(OUT, lines.join("\n") + "\n");
  console.log(lines.join("\n"));
}

await main();

// The tools offered for purpose `route` (LLD 21 §5.4, P13 Phase 0 list 2): one tool per intent family, one call per
// segment of the message. Every argument is an id from a list the phone sent, or a [from, to] span of word indexes;
// never a number and never free text (the one exception, `why`, is display-only and number-guarded on the phone).
// The phone parses and validates every call into its Understanding (S7-C7); the server only passes them on.

import type { ModelTool } from "./provider.ts";

const span = {
  type: "array",
  items: { type: "integer", minimum: 0 },
  minItems: 2,
  maxItems: 2,
  description: "[from, to] word indexes of the message, inclusive",
};
const id = (description: string) => ({ type: "string", description });
const words = { words: { ...span, description: "the part of the message this call covers, [from, to] word indexes" } };
const ask = {
  type: "object",
  properties: {
    template: { enum: ["ASK_PAID_AMOUNT", "ASK_WHICH_AMOUNT", "ASK_MISSING_AMOUNT", "ASK_DIRECTION", "ASK_DID_PAY", "ASK_UNIT_OR_TOTAL"] },
    slot_words: { ...span, description: "the user's word(s) naming the item, copied into the question" },
  },
  required: ["template", "slot_words"],
  description: "only when the money itself is unclear (asked, quoted, future, two numbers); never for category, account or date",
};
const tool = (name: string, description: string, properties: Record<string, unknown>, required: string[]): ModelTool => ({
  name,
  description,
  parameters: { type: "object", properties: { ...words, ...properties }, required: ["words", ...required], additionalProperties: false },
});

export const LOG_ENTRY = tool("log_entry", "Record one expense, income or transfer the user made.", {
  direction: { enum: ["expense", "income", "transfer"] },
  amount: id("an amount candidate id (a1, a2, ...), or none_said, or not_paid"),
  category: id("a category id from the list, or new (named by new_category_words), or none"),
  new_category_words: span,
  account: id("an account id from the list, or not_said"),
  to_account: id("for a transfer: the destination account id, or not_said"),
  date: id("a date candidate id (d1, ...), or not_said"),
  note_words: { type: "array", items: { type: "integer", minimum: 0 }, description: "word indexes to keep as the note" },
  ask,
}, ["direction", "amount"]);

export const ANSWER_ASK = tool("answer_ask", "The message answers Penny's open question (pending_ask).", {
  reply: { enum: ["amount", "paid_as_asked", "not_paid", "defer", "restated"] },
  amount: id("for reply=amount: an amount candidate id"),
}, ["reply"]);

export const REPLY_SHORT = tool("reply_short", "Greeting or thanks, money mentioned but nothing to record, out of scope, or unclear.", {
  kind: { enum: ["chitchat", "not_a_log", "out_of_scope", "unclear"] },
  scope: { enum: ["advice", "move_money", "non_money", "other_person"] },
}, ["kind"]);

export const ROUTE_TOOLS: ModelTool[] = [
  LOG_ENTRY,
  tool("setup", "Create categories, set monthly limits, copy last month's limits, create an account, or set the income split.", {
    kind: { enum: ["create_category", "set_limit", "copy_last_month", "create_account", "set_income_split"] },
    name_words: span,
    category: id("a category id from the list"),
    amount: id("an amount candidate id"),
    account_type: { enum: ["bank", "cash", "card", "wallet", "other"] },
  }, ["kind"]),
  tool("edit_entry", "Change one field of a saved entry.", {
    target: id("a recent entry id (e1, ...) or last"),
    search_words: span,
    field: { enum: ["amount", "category", "account", "date", "note"] },
    amount: id("an amount candidate id"),
    category: id("a category id"),
    account: id("an account id"),
    date: id("a date candidate id"),
    note_words: { type: "array", items: { type: "integer", minimum: 0 } },
  }, ["target", "field"]),
  tool("delete_item", "Delete an entry, category, account or limit (the user always confirms on the phone).", {
    kind: { enum: ["entry", "category", "account", "limit"] },
    target: id("a recent entry, category or account id"),
    search_words: span,
    date: id("a date candidate id"),
  }, ["kind"]),
  tool("undo", "Undo the last save.", {}, []),
  tool("answer_question", "A question about the user's money: pick the workflow from the shortlist and fill its slots.", {
    workflow: id("a workflow id from the shortlist, or none_fits"),
    match: {
      enum: ["high", "medium", "low"],
      description: "How well the chosen workflow fits. Use medium for a plausible but ambiguous match.",
    },
    slots: { type: "object", additionalProperties: id("an id from the slot's options, or same_as_last") },
    slot_words: { type: "object", additionalProperties: span },
    simple_read: { type: "boolean", description: "true when one plain read answers it (a balance, a total)" },
    why: { type: "string", maxLength: 140, description: "one short line on why this workflow fits; no numbers" },
  }, ["workflow"]),
  tool("change_setting", "Change how the app behaves.", {
    setting: id("a setting key from the settings list"),
    value: id("one of that setting's value ids, or an amount, date or time candidate id"),
  }, ["setting", "value"]),
  tool("open_screen", "Open a screen.", {
    screen: id("a screen id from the screens list"),
    period: id("a period id"),
    category: id("a category id"),
  }, ["screen"]),
  tool("help", "How to use the app.", { topic: id("a help topic id") }, ["topic"]),
  tool("learned", "See or forget what Penny learned from the user's edits.", {
    action: { enum: ["list", "forget_one", "forget_all"] },
    item: id("a learned word id (l1, ...)"),
  }, ["action"]),
  ANSWER_ASK,
  REPLY_SHORT,
];

/** Purpose `log` (typed logging): only what a log message can be. */
export const LOG_TOOLS: ModelTool[] = [LOG_ENTRY, ANSWER_ASK, REPLY_SHORT];

/**
 * Calls that never cost a use when the cloud understood them (PP-D103 item 5, PP-Q45): settings, navigation, help,
 * learned words and short replies. A question is free when the model marks it a simple read or picks a template
 * workflow (H6); see relay.ts.
 */
export const FREE_TOOLS = new Set(["change_setting", "open_screen", "help", "learned", "reply_short"]);

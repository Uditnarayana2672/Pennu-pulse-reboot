// System prompt for purpose `log` (typed logging understood by the cloud). Never question-logged (typed logs are not
// questions); its id is still reported for the trace.
//
// v2 (22 Dec 2026): Home's note box asks only when the phone could not place the line, so "none" leaves the person stuck.
// v1 answered none for everyday lines (gym membership, laundry, temple donation).

import { ROUTE_V1 } from "./route.v1.ts";

export const LOG_V2 = {
  id: "log.v2",
  text: `${ROUTE_V1.text}

This message came from the logger: the person wants to record entries. Use log_entry for each entry, answer_ask when it
answers Penny's open question, and reply_short for anything else.
Every log_entry has a category: pick the closest one from the list, even when the fit is loose. Use none only when no
category could hold it, and never new.`,
};

// System prompt for purpose `log` (typed logging understood by the cloud). Never question-logged (typed logs are not
// questions); its id is still reported for the trace.

import { ROUTE_V1 } from "./route.v1.ts";

export const LOG_V1 = {
  id: "log.v1",
  text: `${ROUTE_V1.text}

This message came from the logger: the person wants to record entries. Use log_entry for each entry, answer_ask when it
answers Penny's open question, and reply_short for anything else.`,
};

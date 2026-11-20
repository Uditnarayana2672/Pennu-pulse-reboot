// POST (session) -> { deleted: true }. Removes the app_user, purchases, grants, usage and refresh
// tokens for the sid (LLD 14 §6). Question-log rows have no sid and need no deletion.
// Local data on the phone is untouched. Deleting the Google/Play subscription itself is the
// user's to cancel in Play; the app says so.

import type { Deps } from "../_shared/deps.ts";
import { json, requirePost } from "../_shared/errors.ts";
import { bearer, verifySession } from "../_shared/session.ts";

export async function handle(req: Request, d: Deps): Promise<Response> {
  requirePost(req);
  const { sid } = await verifySession(d.env.sessionSecret, bearer(req), d.now());
  await d.store.deleteAccount(sid);
  return json({ deleted: true });
}

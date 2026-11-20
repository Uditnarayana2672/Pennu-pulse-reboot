// Admin check for config-publish (PP-D80, PP-D95): a Supabase login with two-factor, and the
// email must be on the ADMIN_EMAILS list (Udit only for now). The token is validated by Supabase
// Auth itself (GET /auth/v1/user), so its claims can be trusted after that.

import { fromB64, fromUtf8 } from "./bytes.ts";
import { AppError } from "./errors.ts";
import { bearer } from "./session.ts";

export type VerifyAdmin = (req: Request) => Promise<{ email: string }>;

export function supabaseAdminVerifier(opts: { url: string; anonKey: string; adminEmails: string[]; fetchFn?: typeof fetch }): VerifyAdmin {
  const fetchFn = opts.fetchFn ?? fetch;
  return async (req) => {
    const token = bearer(req);
    const res = await fetchFn(`${opts.url}/auth/v1/user`, { headers: { apikey: opts.anonKey, authorization: `Bearer ${token}` } });
    if (!res.ok) {
      await res.body?.cancel();
      throw new AppError("Unauthorized", "Sign in as an admin.");
    }
    const user = await res.json() as { email?: string; is_anonymous?: boolean };
    const email = user.email?.toLowerCase();
    if (!email || user.is_anonymous || !opts.adminEmails.includes(email)) throw new AppError("Forbidden", "Not an admin.");

    let aal: unknown;
    try {
      aal = (JSON.parse(fromUtf8(fromB64(token.split(".")[1]))) as { aal?: unknown }).aal;
    } catch {
      throw new AppError("Unauthorized", "Sign in as an admin.");
    }
    if (aal !== "aal2") throw new AppError("Forbidden", "Two-factor sign-in is required.");
    return { email };
  };
}

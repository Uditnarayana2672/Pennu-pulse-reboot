-- A refresh whose reply never reached the phone (app closed or killed mid-request) must not sign the user out.
--
-- Before: the phone still held the spent token; presenting it after 30 s revoked the whole sign-in.
-- After: a spent token is accepted again as long as nothing issued from it has ever been used, and those unused
-- successors are revoked. If one of them turns up later (two holders of one sign-in: a copied token), the whole
-- sign-in is revoked, as before.
create or replace function public.fn_refresh_rotate(
  p_old_hash text, p_new_hash text, p_expires timestamptz, p_reuse_window interval default '00:00:30'
) returns jsonb
language plpgsql
set search_path to 'pg_catalog', 'public'
as $function$
declare t refresh_token;
begin
  select * into t from refresh_token where token_hash = p_old_hash for update;
  if not found then return jsonb_build_object('status', 'unknown'); end if;
  if t.revoked_at is not null then
    update refresh_token set revoked_at = now() where family_id = t.family_id and revoked_at is null;
    return jsonb_build_object('status', 'reused');
  end if;
  if t.expires_at <= now() then return jsonb_build_object('status', 'expired'); end if;
  if t.used_at is not null and t.used_at < now() - p_reuse_window then
    -- Tokens issued from this one carry a created_at at or after its used_at (both are now() of that transaction).
    if exists (select 1 from refresh_token
               where family_id = t.family_id and id <> t.id and created_at >= t.used_at and used_at is not null) then
      update refresh_token set revoked_at = now() where family_id = t.family_id and revoked_at is null;
      return jsonb_build_object('status', 'reused');
    end if;
    update refresh_token set revoked_at = now()
      where family_id = t.family_id and id <> t.id and created_at >= t.used_at and revoked_at is null;
  end if;
  if t.used_at is null then update refresh_token set used_at = now() where id = t.id; end if;
  insert into refresh_token (sid, family_id, token_hash, expires_at)
  values (t.sid, t.family_id, p_new_hash, p_expires);
  return jsonb_build_object('status', 'ok', 'sid', t.sid);
end $function$;

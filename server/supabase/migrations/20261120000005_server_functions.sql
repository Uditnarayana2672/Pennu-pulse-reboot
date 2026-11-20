-- P12 part B. Tables and functions the Edge Functions call. Every function here is callable only
-- by the service role (S6-C3); the logic lives in SQL so it is atomic and tested with pgTAP.

-- ------------------------------------------------------------------ new tables
-- Rotating refresh tokens, hashed at rest. A family is one sign-in; reusing a spent token
-- revokes the whole family.
create table refresh_token (
  id         uuid primary key default gen_random_uuid(),
  sid        text not null references app_user (sid) on delete cascade,
  family_id  uuid not null,
  token_hash text not null unique,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null,
  used_at    timestamptz,
  revoked_at timestamptz
);
create index refresh_token_sid_idx on refresh_token (sid);
create index refresh_token_family_idx on refresh_token (family_id);

-- Requests per sid per minute (fixed one-minute buckets).
create table rate_bucket (
  sid    text not null references app_user (sid) on delete cascade,
  minute timestamptz not null,
  n      int not null default 0,
  primary key (sid, minute)
);

-- Admin-editable server switches (audited): the spend circuit breaker and the daily cap.
create table server_setting (
  key        text primary key,
  value      jsonb not null,
  updated_at timestamptz not null default now()
);
insert into server_setting (key, value) values
  ('ai_circuit_open', 'false'::jsonb),   -- true = every AI call is refused with ServiceBusy
  ('ai_daily_cap',    '5000'::jsonb);    -- counted uses a day across all users (India day); null = no cap

-- Count-only record left by account deletion: how many uses the sid had this month. Without it,
-- deleting the account and signing in again would hand out a fresh Free allowance. No foreign key
-- (it must survive the deletion), no other data, purged when the month rolls over.
create table usage_tombstone (
  sid          text not null,
  usage_period date not null,
  uses         int  not null check (uses > 0),
  primary key (sid, usage_period)
);

-- Calls that share one requestId (route, then workflow_explain, retries, open-loop round trips).
alter table usage_event add column calls int not null default 1;

do $$
declare t text;
begin
  foreach t in array array['refresh_token','rate_bucket','server_setting','usage_tombstone']
  loop
    execute format('alter table public.%I enable row level security', t);
    execute format('alter table public.%I force row level security', t);
    execute format('revoke all on public.%I from anon, authenticated', t);
  end loop;
end $$;

create trigger server_setting_audit after insert or update or delete on server_setting
  for each row execute function audit_row();

-- ------------------------------------------------------------------ cron
select cron.schedule('rate-bucket-purge', '*/30 * * * *',
  $$ delete from public.rate_bucket where minute < now() - interval '1 hour' $$);
select cron.schedule('usage-tombstone-purge', '20 18 1 * *',
  $$ delete from public.usage_tombstone where usage_period < public.current_usage_period() $$);
select cron.schedule('refresh-token-purge', '45 21 * * *',
  $$ delete from public.refresh_token where expires_at < now() - interval '7 days' $$);

-- ------------------------------------------------------------------ helpers
-- Start of the current usage period (1st of the month, India time) as a moment.
create function usage_period_start(at timestamptz default now())
returns timestamptz language sql immutable
as $$ select (current_usage_period(at)::timestamp) at time zone 'Asia/Kolkata' $$;

-- ------------------------------------------------------------------ sign-in
-- Upsert by scrambled id; no other column is ever written from the app (S6-C2).
create function fn_sign_in(p_sid text, p_sid_version int)
returns jsonb language plpgsql
as $$
declare u app_user;
begin
  insert into app_user (sid, sid_version) values (p_sid, p_sid_version)
  on conflict (sid) do nothing;
  select * into u from app_user where sid = p_sid;
  return jsonb_build_object(
    'sid', u.sid,
    'plan', case when u.plan = 'free' or u.plan_valid_until is null or u.plan_valid_until > now()
                 then u.plan else 'free' end);
end $$;

-- ------------------------------------------------------------------ entitlement inputs
-- Everything the server needs to build one user's entitlement token (S6-C6, S6-C8):
--  * plan, from app_user, free once plan_valid_until has passed
--  * matrix version in force: a payer keeps the version they paid for until the period ends
--    (app_user.matrix_version, null = follow current); Free follows the version that was in
--    force at the start of this usage period, so changes land at the next monthly reset
--    (before the first version took effect: the first version)
--  * the plan's features at that version, the lifetime pack's features at the pack's version,
--    admin overrides and active campaigns
create function fn_entitlement_inputs(p_sid text)
returns jsonb language plpgsql stable
as $$
declare
  u        app_user;
  eff_plan text;
  paid     boolean;
  ver      int;
  current_ver int := plan_version_at(now());
begin
  select * into u from app_user where sid = p_sid;
  if not found then return null; end if;

  paid := u.plan <> 'free' and (u.plan_valid_until is null or u.plan_valid_until > now());
  eff_plan := case when paid then u.plan else 'free' end;
  ver := case
           when paid and u.matrix_version is not null then u.matrix_version
           when paid then current_ver
           else coalesce(plan_version_at(usage_period_start()),
                         (select id from plan_version order by effective_from, id limit 1))
         end;

  return jsonb_build_object(
    'serverTime',     now(),
    'sid',            u.sid,
    'plan',           eff_plan,
    'planValidUntil', case when paid then u.plan_valid_until end,
    'matrixVersion',  ver,
    'currentVersion', current_ver,
    'planFeatures', coalesce((
      select jsonb_agg(jsonb_build_object('key', f.feature_key, 'enabled', f.enabled, 'limit', f.monthly_limit)
                       order by f.feature_key)
      from plan_feature f where f.plan = eff_plan and f.version = ver), '[]'::jsonb),
    'packs', coalesce((
      select jsonb_agg(jsonb_build_object(
               'plan', x.product_id,
               'features', coalesce((
                 select jsonb_agg(jsonb_build_object('key', f.feature_key, 'enabled', f.enabled, 'limit', f.monthly_limit)
                                  order by f.feature_key)
                 from plan_feature f where f.plan = x.product_id and f.version = x.ver), '[]'::jsonb)))
      from (select distinct on (p.product_id) p.product_id,
                   coalesce(p.matrix_version, current_ver) as ver
            from purchase p
            where p.sid = p_sid and p.product_id = 'slm_pack' and p.state = 'active'
            order by p.product_id, p.created_at) x), '[]'::jsonb),
    'overrides', coalesce((
      select jsonb_agg(jsonb_build_object('key', g.feature_key, 'source', g.source,
                                          'limit', g.monthly_limit, 'validUntil', g.valid_until)
                       order by g.created_at)
      from "grant" g
      where g.sid = p_sid and (g.valid_until is null or g.valid_until > now())), '[]'::jsonb),
    'campaigns', coalesce((
      select jsonb_agg(jsonb_build_object('key', c.feature_key, 'limit', c.monthly_limit,
                                          'validUntil', c.ends_at) order by c.starts_at)
      from campaign c
      where c.enabled and c.starts_at <= now() and c.ends_at > now()
        and (c.plan is null or c.plan = eff_plan)), '[]'::jsonb));
end $$;

-- ------------------------------------------------------------------ refresh tokens
create function fn_refresh_issue(p_sid text, p_token_hash text, p_family uuid, p_expires timestamptz)
returns void language sql
as $$ insert into refresh_token (sid, family_id, token_hash, expires_at)
      values (p_sid, p_family, p_token_hash, p_expires) $$;

-- Rotate: spend the old token, store the new one in the same family.
-- Returns {status, sid}: ok | unknown | expired | reused.
-- A token spent less than p_reuse_window ago is accepted again (the reply may have been lost);
-- an older spent token means theft: the family is revoked.
create function fn_refresh_rotate(p_old_hash text, p_new_hash text, p_expires timestamptz,
                                  p_reuse_window interval default interval '30 seconds')
returns jsonb language plpgsql
as $$
declare t refresh_token;
begin
  select * into t from refresh_token where token_hash = p_old_hash for update;
  if not found then return jsonb_build_object('status', 'unknown'); end if;
  if t.revoked_at is not null then return jsonb_build_object('status', 'reused'); end if;
  if t.used_at is not null and t.used_at < now() - p_reuse_window then
    update refresh_token set revoked_at = now() where family_id = t.family_id and revoked_at is null;
    return jsonb_build_object('status', 'reused');
  end if;
  if t.expires_at <= now() then return jsonb_build_object('status', 'expired'); end if;
  if t.used_at is null then update refresh_token set used_at = now() where id = t.id; end if;
  insert into refresh_token (sid, family_id, token_hash, expires_at)
  values (t.sid, t.family_id, p_new_hash, p_expires);
  return jsonb_build_object('status', 'ok', 'sid', t.sid);
end $$;

-- ------------------------------------------------------------------ AI allowance
-- Uses this period: counted events plus what an earlier, deleted account of the same sid left.
create function fn_usage_used(p_sid text, p_period date)
returns int language sql stable
as $$
  select (select count(*)::int from usage_event where sid = p_sid and usage_period = p_period)
       + coalesce((select uses from usage_tombstone where sid = p_sid and usage_period = p_period), 0)
$$;

-- true = this request is within the per-minute limit.
create function fn_rate_hit(p_sid text, p_limit int)
returns boolean language plpgsql
as $$
declare hits int;
begin
  insert into rate_bucket (sid, minute, n) values (p_sid, date_trunc('minute', now()), 1)
  on conflict (sid, minute) do update set n = rate_bucket.n + 1
  returning n into hits;
  return hits <= p_limit;
end $$;

-- State the AI function needs before it answers. requestState:
--   new    never counted: normal allowance check applies
--   open   already counted (within 10 minutes and under 12 calls): a later call of the same
--          question, always allowed
--   closed counted before but stale, over 12 calls, or belongs to another user: refused
create function fn_ai_state(p_sid text, p_request_id text)
returns jsonb language plpgsql stable
as $$
declare
  ev        usage_event;
  state     text := 'new';
  period    date := current_usage_period();
  circuit   boolean;
  cap       jsonb;
  day_start timestamptz := (date_trunc('day', now() at time zone 'Asia/Kolkata')) at time zone 'Asia/Kolkata';
begin
  select * into ev from usage_event where request_id = p_request_id;
  if found then
    state := case when ev.sid = p_sid and ev.counted_at > now() - interval '10 minutes' and ev.calls < 12
                  then 'open' else 'closed' end;
  end if;
  select coalesce((value)::boolean, false) into circuit from server_setting where key = 'ai_circuit_open';
  select value into cap from server_setting where key = 'ai_daily_cap';
  return jsonb_build_object(
    'requestState', state,
    'used',         fn_usage_used(p_sid, period),
    'resetsOn',     (period + interval '1 month')::date,
    'circuitOpen',  coalesce(circuit, false),
    'dailyUsed',    (select count(*) from usage_event where counted_at >= day_start),
    'dailyCap',     case when cap is null or cap = 'null'::jsonb then null else cap end);
end $$;

-- Count one use, once per requestId (PP-D48). The limit is checked again here under a per-user
-- lock so two parallel questions cannot both take the last use.
-- Returns {counted, used, status}: counted | repeat | over_limit | closed.
create function fn_count_use(p_sid text, p_request_id text, p_feature text, p_purpose text, p_limit int)
returns jsonb language plpgsql
as $$
declare
  ev     usage_event;
  period date := current_usage_period();
  used   int;
begin
  perform pg_advisory_xact_lock(hashtextextended(p_sid, 0));
  insert into usage_period (period) values (period) on conflict do nothing;

  select * into ev from usage_event where request_id = p_request_id;
  if found then
    if ev.sid <> p_sid or ev.counted_at <= now() - interval '10 minutes' or ev.calls >= 12 then
      return jsonb_build_object('counted', false, 'status', 'closed', 'used', null);
    end if;
    update usage_event set calls = calls + 1 where request_id = p_request_id;
    used := fn_usage_used(p_sid, period);
    return jsonb_build_object('counted', false, 'status', 'repeat', 'used', used);
  end if;

  used := fn_usage_used(p_sid, period);
  if p_limit is not null and used >= p_limit then
    return jsonb_build_object('counted', false, 'status', 'over_limit', 'used', used);
  end if;
  insert into usage_event (request_id, sid, feature_key, purpose, usage_period)
  values (p_request_id, p_sid, p_feature, p_purpose, period);
  return jsonb_build_object('counted', true, 'status', 'counted', 'used', used + 1);
end $$;

-- ------------------------------------------------------------------ question log
-- No sid, no requestId, no link to any user; the date is filled by the table default (S6-C11).
create function fn_log_question(p jsonb)
returns void language sql
as $$
  insert into question_log (masked_question, actions_run, workflow_id, replies, success, rephrased, language, app_version)
  values (p ->> 'maskedQuestion',
          coalesce(p -> 'actions', '[]'::jsonb),
          p ->> 'workflowId',
          coalesce(p -> 'replies', '[]'::jsonb),
          coalesce((p ->> 'success')::boolean, false),
          coalesce((p ->> 'rephrased')::boolean, false),
          p ->> 'language',
          p ->> 'appVersion')
$$;

-- ------------------------------------------------------------------ account deletion
-- Removes the app_user and, by cascade, purchases, grants, usage, refresh tokens, rate buckets.
-- Audit rows that mention the sid are removed too, after the cascade has written its own.
-- refund_log stays on purpose: deleting the account must not earn a second refund (S6-C14).
-- usage_tombstone keeps this month's count so deleting does not reset the Free allowance.
create function fn_account_delete(p_sid text)
returns void language plpgsql
as $$
declare used int := fn_usage_used(p_sid, current_usage_period());
begin
  if used > 0 then
    insert into usage_tombstone (sid, usage_period, uses) values (p_sid, current_usage_period(), used)
    on conflict (sid, usage_period) do update set uses = excluded.uses;
  end if;
  delete from app_user where sid = p_sid;
  delete from audit_log where old_value ->> 'sid' = p_sid or new_value ->> 'sid' = p_sid;
end $$;

-- ------------------------------------------------------------------ privileges
do $$
declare f record;
begin
  for f in select p.oid::regprocedure as sig from pg_proc p join pg_namespace n on n.oid = p.pronamespace
           where n.nspname = 'public' and (p.proname like 'fn\_%' or p.proname = 'usage_period_start')
  loop
    execute format('revoke execute on function %s from public, anon, authenticated', f.sig);
    execute format('grant execute on function %s to service_role', f.sig);
  end loop;
end $$;

alter function usage_period_start(timestamptz) set search_path = pg_catalog, public;
do $$
declare f record;
begin
  for f in select p.oid::regprocedure as sig from pg_proc p join pg_namespace n on n.oid = p.pronamespace
           where n.nspname = 'public' and p.proname like 'fn\_%'
  loop
    execute format('alter function %s set search_path = pg_catalog, public', f.sig);
  end loop;
end $$;

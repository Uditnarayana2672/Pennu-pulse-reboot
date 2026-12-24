-- P12 part B. SQL functions behind the Edge Functions. Run with: supabase test db
begin;
select plan(54);

-- ------------------------------------------------------------ privileges (S6-C3)
select is((select count(*)::int from pg_proc p join pg_namespace n on n.oid = p.pronamespace
           where n.nspname = 'public' and p.proname like 'fn\_%'
             and (has_function_privilege('anon', p.oid, 'execute') or has_function_privilege('authenticated', p.oid, 'execute'))),
          0, 'no fn_ function is executable by anon or authenticated');
select is((select count(*)::int from pg_proc p join pg_namespace n on n.oid = p.pronamespace
           where n.nspname = 'public' and p.proname like 'fn\_%' and not has_function_privilege('service_role', p.oid, 'execute')),
          0, 'every fn_ function is executable by the service role');

create function pg_temp.denied(role_name text, tbl text) returns boolean language plpgsql as $f$
declare ok boolean := false;
begin
  execute format('set local role %I', role_name);
  begin execute format('select 1 from public.%I limit 1', tbl);
  exception when insufficient_privilege then ok := true; end;
  reset role;
  return ok;
end $f$;
grant execute on function pg_temp.denied(text, text) to public;
select ok(pg_temp.denied('anon', t) and pg_temp.denied('authenticated', t), 'app roles denied: ' || t)
from unnest(array['refresh_token', 'rate_bucket', 'server_setting']) t;

-- ------------------------------------------------------------ sign-in
select is((fn_sign_in('sid-a', 1)) ->> 'plan', 'free', 'sign-in creates a free user');
select is((fn_sign_in('sid-a', 1)) ->> 'sid', 'sid-a', 'sign-in again returns the same user');
select is((select count(*)::int from app_user where sid = 'sid-a'), 1, 'one row per sid');
update app_user set plan = 'pro', plan_valid_until = now() - interval '1 hour' where sid = 'sid-a';
select is((fn_sign_in('sid-a', 1)) ->> 'plan', 'free', 'an expired paid plan reads as free');

-- ------------------------------------------------------------ entitlement inputs and matrix versions (S6-C8)
select is(fn_entitlement_inputs('nobody'), null, 'unknown sid has no entitlement');
select is((fn_entitlement_inputs('sid-a') ->> 'plan'), 'free', 'expired plan: free');


-- v1 is old; v2 was already in force when this usage period began; v3 started an hour ago.
-- (ids come from a sequence that transactions do not roll back, so they are looked up by note)
update plan_version set effective_from = '2020-01-01' where notes like 'v1%';
insert into plan_version (effective_from, notes) values (usage_period_start() - interval '1 day', 'v2');
insert into plan_version (effective_from, notes) values (now() - interval '1 hour', 'v3');
create temp table ver as select (select id from plan_version where notes like 'v1%') as v1,
                                 (select id from plan_version where notes = 'v2') as v2,
                                 (select id from plan_version where notes = 'v3') as v3;
grant select on ver to public;
-- Free question limit 10 -> 20 -> 40, Pro 250 -> 500 -> 700.
insert into plan_feature (plan, version, feature_key, enabled, monthly_limit)
select plan, (select v2 from ver), feature_key, enabled,
       case when feature_key = 'cloud_allowance' and plan = 'free' then 20
            when feature_key = 'cloud_allowance' and plan = 'pro'  then 500
            else monthly_limit end
from plan_feature where version = (select v1 from ver);
insert into plan_feature (plan, version, feature_key, enabled, monthly_limit)
select plan, (select v3 from ver), feature_key, enabled,
       case when feature_key = 'cloud_allowance' and plan = 'free' then 40
            when feature_key = 'cloud_allowance' and plan = 'pro'  then 700
            else monthly_limit end
from plan_feature where version = (select v1 from ver);

create function pg_temp.limit_of(inputs jsonb, k text) returns int language sql as $f$
  select (e ->> 'limit')::int from jsonb_array_elements(inputs -> 'planFeatures') e where e ->> 'key' = k $f$;

-- Free follows the version in force at the START of the usage period: v3 began mid-period,
-- so Free still has v2 (20) and gets v3 (40) at the next monthly reset.
select is(pg_temp.limit_of(fn_entitlement_inputs('sid-a'), 'cloud_allowance'), 20, 'Free keeps the matrix of the period start');
select is((fn_entitlement_inputs('sid-a') ->> 'matrixVersion')::int, (select v2 from ver), 'Free matrix version is the one in force at period start');
select is((fn_entitlement_inputs('sid-a') ->> 'currentVersion')::int, (select v3 from ver), 'current version is the latest effective one');

-- A payer who bought under v1 keeps v1 until the period ends; a payer with no stored version follows current.
select fn_sign_in('sid-pro', 1);
update app_user set plan = 'pro', plan_valid_until = now() + interval '20 days', matrix_version = (select v1 from ver) where sid = 'sid-pro';
select is(pg_temp.limit_of(fn_entitlement_inputs('sid-pro'), 'cloud_allowance'), 250, 'Pro keeps the v1 limit until renewal');
select is((fn_entitlement_inputs('sid-pro') ->> 'planValidUntil')::timestamptz > now(), true, 'plan period is returned');
update app_user set matrix_version = (select v2 from ver) where sid = 'sid-pro';
select is(pg_temp.limit_of(fn_entitlement_inputs('sid-pro'), 'cloud_allowance'), 500, 'renewed onto v2: the v2 limit');
update app_user set matrix_version = null where sid = 'sid-pro';
select is(pg_temp.limit_of(fn_entitlement_inputs('sid-pro'), 'cloud_allowance'), 700, 'no stored version: follows the current one');
update plan_version set effective_from = now() + interval '1 day' where id = (select v1 from ver);
select is((fn_entitlement_inputs('sid-a') ->> 'matrixVersion')::int, (select v2 from ver), 'sanity: unrelated version moves do not change Free');
update plan_version set effective_from = '2020-01-01' where id = (select v1 from ver);
update app_user set plan_valid_until = now() - interval '1 minute' where sid = 'sid-pro';
select is((fn_entitlement_inputs('sid-pro') ->> 'plan'), 'free', 'plan ended: free');
select is((fn_entitlement_inputs('sid-pro') -> 'planValidUntil'), 'null'::jsonb, 'no plan period for Free');

-- Pack: lifetime, only while the purchase is active.
insert into purchase (sid, product_id, token_hash, state) values ('sid-pro', 'slm_pack', 'h1', 'active');
select is(fn_entitlement_inputs('sid-pro') #>> '{packs,0,plan}', 'slm_pack', 'an active pack is listed');
select is(fn_entitlement_inputs('sid-pro') #>> '{packs,0,features,0,key}', 'slm_logging', 'with its features');
update purchase set state = 'refunded' where token_hash = 'h1';
select is(jsonb_array_length(fn_entitlement_inputs('sid-pro') -> 'packs'), 0, 'a refunded pack is gone');

-- Overrides and campaigns.
insert into "grant" (sid, feature_key, source, monthly_limit, valid_until) values
  ('sid-pro', 'cloud_allowance', 'override', 999, now() + interval '5 days'),
  ('sid-pro', 'voice_cloud',     'override', null, now() - interval '1 day');
select is(jsonb_array_length(fn_entitlement_inputs('sid-pro') -> 'overrides'), 1, 'expired override is left out');
insert into campaign (name, plan, feature_key, monthly_limit, starts_at, ends_at) values
  ('all',  null,  'sms_reader', null, now() - interval '1 day', now() + interval '1 day'),
  ('pro',  'pro', 'quotes',     null, now() - interval '1 day', now() + interval '1 day'),
  ('past', null,  'tips',       null, now() - interval '3 day', now() - interval '2 day');
insert into campaign (name, feature_key, enabled, starts_at, ends_at) values ('off', 'learn', false, now() - interval '1 day', now() + interval '1 day');
select is((select array_agg(e ->> 'key' order by e ->> 'key') from jsonb_array_elements(fn_entitlement_inputs('sid-pro') -> 'campaigns') e),
          array['sms_reader'], 'only active, enabled campaigns for this plan (user is Free now)');

-- ------------------------------------------------------------ refresh tokens
select fn_refresh_issue('sid-a', 'r-old', '00000000-0000-0000-0000-000000000001', now() + interval '60 days');
select is(fn_refresh_rotate('r-old', 'r-1', now() + interval '60 days'), '{"status":"ok","sid":"sid-a"}'::jsonb, 'rotate ok');
select is(fn_refresh_rotate('r-old', 'r-1b', now() + interval '60 days') ->> 'status', 'ok', 'old token accepted again inside the grace');
update refresh_token set used_at = now() - interval '2 minutes' where token_hash = 'r-old';
select is(fn_refresh_rotate('r-old', 'r-2', now() + interval '60 days') ->> 'status', 'ok', 'a lost reply: the old token works while nothing issued from it was used');
select is((select array_agg(token_hash order by token_hash) from refresh_token
           where family_id = '00000000-0000-0000-0000-000000000001' and revoked_at is not null),
          array['r-1', 'r-1b'], 'the lost tokens are revoked');
select is(fn_refresh_rotate('r-2', 'r-3', now() + interval '60 days') ->> 'status', 'ok', 'the replacement works');
select is(fn_refresh_rotate('r-old', 'r-3b', now() + interval '60 days') ->> 'status', 'reused', 'old token after its successor was used is reuse');
select is((select count(*)::int from refresh_token where family_id = '00000000-0000-0000-0000-000000000001' and revoked_at is null),
          0, 'the whole family is revoked');
select is(fn_refresh_rotate('r-3', 'r-3c', now() + interval '60 days') ->> 'status', 'reused', 'the newest token of a revoked family is dead');
select fn_refresh_issue('sid-a', 'r-c-old', '00000000-0000-0000-0000-000000000002', now() + interval '60 days');
select fn_refresh_rotate('r-c-old', 'r-c-1', now() + interval '60 days');
update refresh_token set used_at = now() - interval '2 minutes' where token_hash = 'r-c-old';
select fn_refresh_rotate('r-c-old', 'r-c-2', now() + interval '60 days');
select is(fn_refresh_rotate('r-c-1', 'r-c-3', now() + interval '60 days') ->> 'status', 'reused', 'a replaced token turning up later is a copied sign-in');
select is((select count(*)::int from refresh_token where family_id = '00000000-0000-0000-0000-000000000002' and revoked_at is null),
          0, 'and it ends that sign-in');
select is(fn_refresh_rotate('missing', 'r-4', now() + interval '60 days') ->> 'status', 'unknown', 'unknown token');
select fn_refresh_issue('sid-a', 'r-exp', gen_random_uuid(), now() - interval '1 minute');
select is(fn_refresh_rotate('r-exp', 'r-5', now() + interval '60 days') ->> 'status', 'expired', 'expired token');
select is((select count(*)::int from refresh_token where token_hash not like 'r-%'), 0, 'tokens are only ever stored as the hash passed in');

-- ------------------------------------------------------------ rate limit
select is(array[fn_rate_hit('sid-a', 3), fn_rate_hit('sid-a', 3), fn_rate_hit('sid-a', 3), fn_rate_hit('sid-a', 3)],
          array[true, true, true, false], 'rate limit: 3 allowed, the 4th refused');

-- ------------------------------------------------------------ counting
select is(fn_count_use('sid-a', 'req-1', 'cloud_allowance', 'route', 2) ->> 'status', 'counted', 'first use counted');
select is(fn_count_use('sid-a', 'req-1', 'cloud_allowance', 'workflow_explain', 2) ->> 'status', 'repeat', 'same requestId: counted once');
select is((select count(*)::int from usage_event where sid = 'sid-a'), 1, 'still one usage row');
select is(fn_count_use('sid-a', 'req-2', 'cloud_allowance', 'route', 2) ->> 'used', '2', 'second use is the last');
select is(fn_count_use('sid-a', 'req-3', 'cloud_allowance', 'route', 2) ->> 'status', 'over_limit', 'third use refused at count time too');
select is((fn_ai_state('sid-a', 'req-1') ->> 'requestState') || '/' || (fn_ai_state('sid-a', 'req-9') ->> 'requestState'),
          'open/new', 'request states');
select is(fn_ai_state('sid-b', 'req-1') ->> 'requestState', 'closed', 'another user cannot reuse a request id');
update usage_event set counted_at = now() - interval '11 minutes' where request_id = 'req-1';
select is(fn_count_use('sid-a', 'req-1', 'cloud_allowance', 'route', 2) ->> 'status', 'closed', 'stale request id is closed');
select is(fn_ai_state('sid-a', 'x') ->> 'resetsOn', (current_usage_period() + interval '1 month')::date::text, 'resetsOn is the 1st of next month');
select is((fn_ai_state('sid-a', 'x') ->> 'used')::int, 2, 'used this period');
insert into usage_period (period) values ('2000-01-01');
update usage_event set usage_period = '2000-01-01' where request_id = 'req-2';
select is((fn_ai_state('sid-a', 'x') ->> 'used')::int, 1, 'usage is counted per period: last month does not count');

update server_setting set value = 'true'::jsonb where key = 'ai_circuit_open';
update server_setting set value = '0'::jsonb where key = 'ai_daily_cap';
select is((fn_ai_state('sid-a', 'x') ->> 'circuitOpen')::boolean, true, 'circuit breaker flag is read');
select is((fn_ai_state('sid-a', 'x') ->> 'dailyCap')::int, 0, 'daily cap is read');
select is((select count(*)::int from audit_log where table_name = 'server_setting' and op = 'UPDATE'), 2, 'setting changes are audited');

select * from finish();
rollback;

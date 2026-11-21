-- P12 part A4. Run with: supabase test db
begin;
select plan(18);

-- RLS on, forced, and denied to the app roles on every table.
select is((select count(*)::int from pg_tables t join pg_class c on c.relname = t.tablename
           where t.schemaname = 'public' and not c.relrowsecurity), 0, 'every table has RLS on');

create function pg_temp.denied(role_name text, tbl text) returns boolean language plpgsql as $f$
declare ok boolean := false;
begin
  execute format('set local role %I', role_name);
  begin
    execute format('select 1 from public.%I limit 1', tbl);
  exception when insufficient_privilege then ok := true;
  end;
  reset role;
  return ok;
end $f$;
grant execute on function pg_temp.denied(text, text) to public;

select ok(pg_temp.denied('anon', t) and pg_temp.denied('authenticated', t), 'anon/authenticated denied: ' || t)
from unnest(array['app_user','purchase','grant','usage_event','plan_feature','question_log']) t;

-- usage_event.request_id is unique: a retry never counts twice.
insert into app_user (sid) values ('sid-a');
insert into usage_event (request_id, sid, feature_key, purpose) values ('r1', 'sid-a', 'cloud_allowance', 'open_loop');
select throws_ok($$ insert into usage_event (request_id, sid, feature_key, purpose)
                    values ('r1', 'sid-a', 'cloud_allowance', 'open_loop') $$, '23505', null, 'duplicate requestId refused');
select is((select count(*)::int from usage_event where sid = 'sid-a'), 1, 'one count for the retried request');
select is((select usage_period from usage_event where request_id = 'r1'), current_usage_period(), 'event lands in the current period');

-- Audit rows are written on admin-edited tables.
update plan_feature set monthly_limit = 20 where plan = 'free' and version = 1 and feature_key = 'cloud_allowance';
select is((select count(*)::int from audit_log where table_name = 'plan_feature' and op = 'UPDATE'
           and (old_value ->> 'monthly_limit') = '10' and (new_value ->> 'monthly_limit') = '20'), 1, 'plan_feature update audited');
insert into "grant" (sid, feature_key, source) values ('sid-a', 'cloud_allowance', 'override');
select is((select count(*)::int from audit_log where table_name = 'grant' and op = 'INSERT'), 1, 'grant insert audited');
insert into campaign (name, feature_key, starts_at, ends_at) values ('c', 'voice_cloud', now(), now() + interval '1 day');
select is((select count(*)::int from audit_log where table_name = 'campaign'), 1, 'campaign insert audited');
insert into plan_version (effective_from, notes) values ('2027-01-01T00:00:00Z', 'v2');
select is((select count(*)::int from audit_log where table_name = 'plan_version'), 3, 'plan_version inserts audited (seed v1, step 7 v2 from migration 7, new)');

-- plan_version selection by effective date.
select is(plan_version_at('2026-11-25T00:00:00Z'), (select min(id) from plan_version), 'before any later version takes effect -> v1');
-- (id looked up: identity sequences are not rolled back, so other test files can move it)
select is(plan_version_at('2027-01-01T00:00:00Z'), (select id from plan_version where notes = 'v2'), 'on v2 effective date -> v2');
select is(plan_version_at('2026-01-01T00:00:00Z'), null, 'before any version -> none');

-- Seed sanity: Free allowance and the pack.
select is((select count(*)::int from plan_feature where version = 1 and feature_key = 'slm_logging' and enabled), 1, 'only the pack has slm_logging');

select finish();
rollback;

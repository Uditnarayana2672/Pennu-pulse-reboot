-- Give a test account Max-level access until a date, so the server never blocks a test (S7-C2, PP-D89).
-- Run in Supabase Studio (SQL editor) on the hosted project. Every row is audited.
--
-- 1. Put the tester's Support ID (Settings -> Account, the first 8 characters of the scrambled id) in :prefix and the
--    end date in :until below, then run. It refuses unless exactly one account matches.
-- 2. For the "real Free limits" test account, use the second block instead: cloud allowance capped at 10.
-- 3. To end a grant early: update "grant" set valid_until = now() where sid = '<sid>' and source = 'override';
--
-- Grants are per feature key (override > campaign > plan > pack), so "Max" means one override row per key.

do $$
declare
  prefix text := 'abcd1234';                 -- <- the Support ID
  until  timestamptz := '2026-12-31T18:30:00Z'; -- <- end of access (here: 1 Jan 2027, 00:00 India time)
  the_sid text;
  n int;
begin
  select count(*), min(sid) into n, the_sid from app_user where sid like prefix || '%';
  if n <> 1 then raise exception 'expected exactly one account for Support ID %, found %', prefix, n; end if;

  insert into "grant" (sid, feature_key, source, monthly_limit, valid_until)
  select the_sid, k, 'override', null, until
  from unnest(array['cloud_allowance', 'workflows', 'open_loop', 'voice_cloud', 'reads_basic', 'screens_all',
                    'mistake_check', 'insights', 'quotes', 'tips', 'sms_reader', 'learn',
                    'chat_logging', 'chat_setup', 'chat_settings', 'ai_trace_detail', 'voice_local']) k;
  raise notice 'granted % keys to % until %', 17, the_sid, until;
end $$;

-- Real Free limits on a second account: an override that caps the shared cloud allowance at 10 a month.
-- do $$
-- declare prefix text := 'efgh5678'; the_sid text; n int;
-- begin
--   select count(*), min(sid) into n, the_sid from app_user where sid like prefix || '%';
--   if n <> 1 then raise exception 'expected exactly one account, found %', n; end if;
--   insert into "grant" (sid, feature_key, source, monthly_limit, valid_until)
--   values (the_sid, 'cloud_allowance', 'override', 10, '2026-12-31T18:30:00Z');
-- end $$;

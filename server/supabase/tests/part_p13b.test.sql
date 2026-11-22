-- P13 part B, migration 7: prompt version in the question log, tokens per day and their cap, and plan matrix v2
-- (step 7 free for everyone from 1 Dec 2026, Phase 0 answer f).
-- Run with: supabase test db
begin;
select plan(16);

-- question log keeps the prompt version
select fn_log_question('{"maskedQuestion":"q-p13","success":true,"promptVersion":"route.v1"}'::jsonb);
select is((select prompt_version from question_log where masked_question = 'q-p13'), 'route.v1', 'question log stores the prompt version');

-- tokens add up per India day (measured from what the local database already holds today, so a reused stack still passes)
create temp table tokens_before as
  select coalesce((select tokens from ai_token_day where day = (now() at time zone 'Asia/Kolkata')::date), 0)::bigint as n;
select fn_add_tokens(700);
select fn_add_tokens(50);
select fn_add_tokens(-5);
select is((select tokens from ai_token_day where day = (now() at time zone 'Asia/Kolkata')::date), 750 + (select n from tokens_before),
  'tokens add up per day; a negative count adds nothing');

insert into app_user (sid, sid_version, plan) values ('sid-p13b', 1, 'free');
select is((fn_ai_state('sid-p13b', 'req-p13b') ->> 'tokensToday')::bigint, 750 + (select n from tokens_before), 'fn_ai_state reports tokens spent today');
select is((fn_ai_state('sid-p13b', 'req-p13b') ->> 'tokenCap')::bigint, 2000000::bigint, 'the default daily token cap is 2,000,000');
update server_setting set value = 'null'::jsonb where key = 'ai_daily_token_cap';
select ok((fn_ai_state('sid-p13b', 'req-p13b') -> 'tokenCap') = 'null'::jsonb, 'a null cap means no cap');
select is((fn_ai_state('sid-p13b', 'req-p13b') ->> 'requestState'), 'new', 'the rest of the state is unchanged');

-- the token table is closed to clients, like every other table
select ok((select relforcerowsecurity from pg_class where relname = 'ai_token_day'), 'ai_token_day forces row level security');
select ok(not has_function_privilege('anon', 'fn_add_tokens(int)', 'execute'), 'anon cannot add tokens');
select ok(has_function_privilege('service_role', 'fn_add_tokens(int)', 'execute'), 'the service role can add tokens');

-- the purge job keeps 90 days
select is((select count(*)::int from cron.job where jobname = 'ai-token-day-purge'), 1, 'the token purge job is scheduled');

-- matrix v2: starts 1 Dec 2026 India time; v1 still in force before that
select is(plan_version_at('2026-11-30T18:29:59Z'), 1, 'v1 is in force until the end of 30 Nov (India time)');
select is(plan_version_at('2026-11-30T18:30:00Z'), (select max(id) from plan_version), 'v2 starts at 00:00 on 1 Dec (India time)');
select ok(not exists (
  select 1 from plan_feature where version = (select max(id) from plan_version) and feature_key = 'cloud_allowance' and monthly_limit is not null
), 'v2: no plan has a monthly cloud limit');
select is((select count(*)::int from plan_feature where version = (select max(id) from plan_version)
           and feature_key in ('chat_logging', 'chat_setup', 'chat_settings', 'ai_trace_detail') and enabled
           and plan in ('free', 'pro', 'max')), 12, 'v2: the four step 7 keys are on for Free, Pro and Max');
select is((select count(*)::int from plan_feature v2 join plan_feature v1
             on v1.plan = v2.plan and v1.feature_key = v2.feature_key and v1.version = 1
           where v2.version = (select max(id) from plan_version)
             and v2.feature_key <> 'cloud_allowance' and v2.enabled is distinct from v1.enabled), 0,
  'v2 keeps every other v1 feature as it was');
select is((select monthly_limit from plan_feature where version = 1 and plan = 'free' and feature_key = 'cloud_allowance'), 10,
  'v1 is untouched (Free 10)');

select * from finish();
rollback;

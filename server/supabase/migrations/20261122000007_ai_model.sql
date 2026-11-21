-- P13 part B: the real model relay (step 7).
--   1. question_log.prompt_version: which server prompt produced the logged replies (S7-C3).
--   2. ai_token_day + setting ai_daily_token_cap: provider tokens spent per India day, across all users.
--      The spend breaker refuses new answers once the day's tokens reach the cap (null = no cap).
--   3. fn_ai_state also returns tokensToday and tokenCap; fn_log_question stores the prompt version.
--   4. Plan matrix version 2 (Phase 0 answer f): step 7 is free for everyone. cloud_allowance has no
--      monthly limit on any plan, and the four step 7 feature keys are on for Free, Pro and Max. It takes
--      effect on 1 Dec 2026 (India time): Free follows the version in force at the start of the month,
--      so until then the team uses override grants (server/scripts/grant-tester.sql). Moving a feature
--      to paid later is a new version, edited in Studio, then a config publish (S7-C14).

-- ------------------------------------------------------------------ 1. prompt version
alter table question_log add column prompt_version text;

-- ------------------------------------------------------------------ 2. tokens per day
create table ai_token_day (
  day    date primary key,                 -- India calendar day
  tokens bigint not null default 0 check (tokens >= 0)
);
alter table ai_token_day enable row level security;
alter table ai_token_day force row level security;
revoke all on ai_token_day from anon, authenticated;

insert into server_setting (key, value) values
  ('ai_daily_token_cap', '2000000'::jsonb);   -- provider tokens a day across all users; null = no cap

select cron.schedule('ai-token-day-purge', '15 3 * * *',
  $$delete from ai_token_day where day < (now() at time zone 'Asia/Kolkata')::date - 90$$);

-- Adds what one model call spent. Called after the call, success or not (tokens are spent either way).
create function fn_add_tokens(p_tokens int)
returns void language sql
as $$
  insert into ai_token_day (day, tokens)
  values ((now() at time zone 'Asia/Kolkata')::date, greatest(p_tokens, 0))
  on conflict (day) do update set tokens = ai_token_day.tokens + excluded.tokens
$$;

-- ------------------------------------------------------------------ 3. state and log
create or replace function fn_ai_state(p_sid text, p_request_id text)
returns jsonb language plpgsql stable
as $$
declare
  ev        usage_event;
  state     text := 'new';
  period    date := current_usage_period();
  circuit   boolean;
  cap       jsonb;
  tcap      jsonb;
  day_start timestamptz := (date_trunc('day', now() at time zone 'Asia/Kolkata')) at time zone 'Asia/Kolkata';
begin
  select * into ev from usage_event where request_id = p_request_id;
  if found then
    state := case when ev.sid = p_sid and ev.counted_at > now() - interval '10 minutes' and ev.calls < 12
                  then 'open' else 'closed' end;
  end if;
  select coalesce((value)::boolean, false) into circuit from server_setting where key = 'ai_circuit_open';
  select value into cap from server_setting where key = 'ai_daily_cap';
  select value into tcap from server_setting where key = 'ai_daily_token_cap';
  return jsonb_build_object(
    'requestState', state,
    'used',         fn_usage_used(p_sid, period),
    'resetsOn',     (period + interval '1 month')::date,
    'circuitOpen',  coalesce(circuit, false),
    'dailyUsed',    (select count(*) from usage_event where counted_at >= day_start),
    'dailyCap',     case when cap is null or cap = 'null'::jsonb then null else cap end,
    'tokensToday',  coalesce((select tokens from ai_token_day where day = (now() at time zone 'Asia/Kolkata')::date), 0),
    'tokenCap',     case when tcap is null or tcap = 'null'::jsonb then null else tcap end);
end $$;

create or replace function fn_log_question(p jsonb)
returns void language sql
as $$
  insert into question_log (masked_question, actions_run, workflow_id, replies, success, rephrased, language, app_version,
                            prompt_version)
  values (p ->> 'maskedQuestion',
          coalesce(p -> 'actions', '[]'::jsonb),
          p ->> 'workflowId',
          coalesce(p -> 'replies', '[]'::jsonb),
          coalesce((p ->> 'success')::boolean, false),
          coalesce((p ->> 'rephrased')::boolean, false),
          p ->> 'language',
          p ->> 'appVersion',
          p ->> 'promptVersion')
$$;

revoke execute on function fn_add_tokens(int) from public, anon, authenticated;
grant execute on function fn_add_tokens(int) to service_role;
revoke execute on function fn_ai_state(text, text) from public, anon, authenticated;
grant execute on function fn_ai_state(text, text) to service_role;
revoke execute on function fn_log_question(jsonb) from public, anon, authenticated;
grant execute on function fn_log_question(jsonb) to service_role;

-- ------------------------------------------------------------------ 4. matrix version 2
insert into plan_version (effective_from, notes)
values ('2026-11-30T18:30:00Z', 'v2: step 7 free for everyone (cloud allowance unlimited, step 7 keys on)');

insert into plan_feature (plan, version, feature_key, enabled, monthly_limit)
select plan, (select max(id) from plan_version), feature_key, enabled, monthly_limit
from plan_feature where version = 1;

update plan_feature set monthly_limit = null
where version = (select max(id) from plan_version) and feature_key = 'cloud_allowance';

insert into plan_feature (plan, version, feature_key, enabled, monthly_limit)
select p, (select max(id) from plan_version), k, true, null
from unnest(array['free','pro','max']) p,
     unnest(array['chat_logging','chat_setup','chat_settings','ai_trace_detail']) k;

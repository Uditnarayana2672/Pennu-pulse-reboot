-- Reserve provider attempts before calling the gateway, including retries and concurrent calls.
create table agent_turn_attempt (
  request_id text primary key,
  sid text not null references app_user(sid) on delete cascade,
  attempts integer not null,
  created_at timestamptz not null default now(),
  prompt_version text not null
);
alter table agent_turn_attempt enable row level security;
revoke all on agent_turn_attempt from public, anon, authenticated;
grant select, insert, update, delete on agent_turn_attempt to service_role;

create function fn_reserve_agent_turn(p_sid text, p_request_id text, p_cap integer, p_version text)
returns boolean language sql set search_path = public
as $$
  with reserved as (
    insert into agent_turn_attempt(request_id, sid, attempts, prompt_version)
    values(p_request_id, p_sid, 1, p_version)
    on conflict (request_id) do update set attempts = agent_turn_attempt.attempts + 1
    where agent_turn_attempt.sid = excluded.sid and agent_turn_attempt.attempts < least(p_cap,12)
      and agent_turn_attempt.created_at > now() - interval '10 minutes'
    returning 1
  ) select exists(select from reserved)
$$;
revoke execute on function fn_reserve_agent_turn(text,text,integer,text) from public, anon, authenticated;
grant execute on function fn_reserve_agent_turn(text,text,integer,text) to service_role;
select cron.schedule('agent-turn-purge', '15 * * * *', $$delete from agent_turn_attempt where created_at < now() - interval '1 day'$$);

create or replace function fn_count_use(p_sid text, p_request_id text, p_feature text, p_purpose text, p_limit int)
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
    if ev.sid <> p_sid or ev.counted_at <= now() - interval '10 minutes' or (p_purpose <> 'agent_turn' and ev.calls >= 12) then
      return jsonb_build_object('counted', false, 'status', 'closed', 'used', null);
    end if;
    update usage_event set calls = calls + case when p_purpose = 'agent_turn' then 0 else 1 end where request_id = p_request_id;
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

-- Reuse the breaker, quota and calendar checks; only the legacy per-id call bound differs.
create function fn_agent_state(p_sid text, p_request_id text)
returns jsonb language sql stable set search_path = public
as $$
  select fn_ai_state(p_sid,p_request_id) || case when exists (
    select from usage_event where request_id = p_request_id and sid = p_sid and counted_at > now() - interval '10 minutes'
  ) then '{"requestState":"open"}'::jsonb else '{}'::jsonb end
$$;
revoke execute on function fn_agent_state(text,text) from public, anon, authenticated;
grant execute on function fn_agent_state(text,text) to service_role;

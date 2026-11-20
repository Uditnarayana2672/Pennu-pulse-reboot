-- P12 part A2. Deny everything to the app roles; only the service role (functions) may touch data.

do $$
declare t text;
begin
  foreach t in array array['plan','plan_version','plan_feature','campaign','app_user','purchase',
                           'grant','usage_period','usage_event','question_log','audit_log','refund_log']
  loop
    execute format('alter table public.%I enable row level security', t);
    execute format('alter table public.%I force row level security', t);
    execute format('revoke all on public.%I from anon, authenticated', t);
  end loop;
end $$;

-- Helper functions are not callable through the public API either.
revoke execute on function current_usage_period(timestamptz) from public, anon, authenticated;
revoke execute on function plan_version_at(timestamptz)       from public, anon, authenticated;

-- Who/when/old/new for admin-edited tables.
create function audit_row() returns trigger
language plpgsql security definer set search_path = public
as $$
begin
  insert into audit_log (admin, table_name, op, old_value, new_value)
  values (
    coalesce(nullif(current_setting('request.jwt.claims', true), '')::jsonb ->> 'email', current_user),
    tg_table_name, tg_op,
    case when tg_op in ('UPDATE', 'DELETE') then to_jsonb(old) end,
    case when tg_op in ('INSERT', 'UPDATE') then to_jsonb(new) end
  );
  return coalesce(new, old);
end $$;
revoke execute on function audit_row() from public, anon, authenticated;

create trigger plan_feature_audit  after insert or update or delete on plan_feature
  for each row execute function audit_row();
create trigger grant_audit         after insert or update or delete on "grant"
  for each row execute function audit_row();
create trigger campaign_audit      after insert or update or delete on campaign
  for each row execute function audit_row();
create trigger plan_version_audit  after insert or update or delete on plan_version
  for each row execute function audit_row();

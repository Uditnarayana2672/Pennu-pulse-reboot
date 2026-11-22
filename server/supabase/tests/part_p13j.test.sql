-- P13 part J4 (S7-C14): moving `workflows` to Pro-only is a change to the plan matrix rows, nothing else. After the edit a Free
-- user's next entitlement and the next config build no longer give Free the key; Pro keeps it. The phone half (the same gate
-- locks Free after the refresh) is android/core/config/.../PlanSwitchProofTest.kt.
-- Run with: supabase test db
begin;
select plan(6);

insert into app_user (sid, sid_version, plan) values ('sid-j4-free', 1, 'free');
insert into app_user (sid, sid_version, plan, plan_valid_until) values ('sid-j4-pro', 1, 'pro', now() + interval '30 days');

create function pg_temp.has_key(inputs jsonb, k text) returns boolean language sql as $f$
  select coalesce((select (e ->> 'enabled')::boolean from jsonb_array_elements(inputs -> 'planFeatures') e where e ->> 'key' = k), false) $f$;

-- Plans that have the key in the matrix version the next config build uses for "now".
create function pg_temp.config_plans(k text) returns text[] language sql as $f$
  select coalesce(array_agg(p ->> 'id' order by p ->> 'id'), '{}')
  from jsonb_array_elements(fn_config_inputs() -> 'versions') v,
       jsonb_array_elements(v -> 'plans') p,
       jsonb_array_elements(p -> 'features') f
  where (v ->> 'version')::int = plan_version_at(now()) and f ->> 'key' = k and (f ->> 'enabled')::boolean $f$;

select ok(pg_temp.has_key(fn_entitlement_inputs('sid-j4-free'), 'workflows'), 'before: Free has workflows');
select is(pg_temp.config_plans('workflows'), array['free', 'max', 'pro'], 'before: the config lists Free, Pro and Max');

-- The admin change: one column of the matrix, every version, no function or code touched.
update plan_feature set enabled = false where plan = 'free' and feature_key = 'workflows';

select ok(not pg_temp.has_key(fn_entitlement_inputs('sid-j4-free'), 'workflows'), 'after: Free''s next entitlement has no workflows');
select ok(pg_temp.has_key(fn_entitlement_inputs('sid-j4-pro'), 'workflows'), 'after: Pro keeps workflows');
select is(pg_temp.config_plans('workflows'), array['max', 'pro'], 'after: the next config lists Pro and Max only');
select ok(pg_temp.has_key(fn_entitlement_inputs('sid-j4-free'), 'cloud_allowance'), 'after: nothing else moved for Free');

select * from finish();
rollback;

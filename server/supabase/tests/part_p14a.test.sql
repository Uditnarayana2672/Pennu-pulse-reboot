-- P14 part A, migration 8: `voice_local` is granted to every plan and the pack in matrix v2, and only there.
-- Run with: supabase test db
begin;
select plan(4);

select is(
  (select array_agg(plan order by plan) from plan_feature
   where feature_key = 'voice_local' and enabled and version = (select max(id) from plan_version)),
  array['free', 'max', 'pro', 'slm_pack'],
  'v2: free, pro, max and the pack have voice_local');
select is((select count(*)::int from plan_feature where feature_key = 'voice_local' and version = 1), 0, 'v1 is untouched');
select ok(not exists (select 1 from plan_feature where feature_key = 'voice_local' and monthly_limit is not null), 'no monthly limit');

-- the next config build lists the key for every plan once v2 is in force
select is(
  (select array_agg(p ->> 'id' order by p ->> 'id')
   from jsonb_array_elements(fn_config_inputs() -> 'versions') v,
        jsonb_array_elements(v -> 'plans') p,
        jsonb_array_elements(p -> 'features') f
   where (v ->> 'version')::int = (select max(id) from plan_version) and f ->> 'key' = 'voice_local' and (f ->> 'enabled')::boolean),
  array['free', 'max', 'pro', 'slm_pack'],
  'the config inputs list voice_local for every plan');

select * from finish();
rollback;

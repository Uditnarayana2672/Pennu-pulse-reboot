-- P12 part A3. Seed: plans and version 1 of the matrix (today's config/source/prod.json plus the
-- paid tiers of Subscription Tiers.md), and the two scheduled jobs.

insert into plan (plan, kind, sort_order) values
  ('free', 'plan', 1), ('pro', 'plan', 2), ('max', 'plan', 3), ('slm_pack', 'pack', 4);

insert into plan_version (effective_from, notes) values ('2026-11-20T00:00:00Z', 'v1: launch matrix');

-- Everyone: manual screens and on-device engines.
insert into plan_feature (plan, version, feature_key, enabled, monthly_limit)
select p, 1, k, true, null
from unnest(array['free','pro','max']) p,
     unnest(array['screens_all','reads_basic','mistake_check','insights','quotes','tips',
                   'sms_reader','learn']) k;

-- Cloud allowance: one shared pool of uses a month (PP-D86). Pro and Max numbers are
-- admin-editable placeholders (Udit, 2026-11-20).
insert into plan_feature (plan, version, feature_key, enabled, monthly_limit) values
  ('free', 1, 'cloud_allowance', true, 10),
  ('pro',  1, 'cloud_allowance', true, 250),
  ('max',  1, 'cloud_allowance', true, 300);

-- Questions and typed cloud logging: Free within the allowance, Pro and Max too.
insert into plan_feature (plan, version, feature_key, enabled, monthly_limit)
select p, 1, k, true, null
from unnest(array['free','pro','max']) p, unnest(array['workflows','open_loop']) k;

insert into plan_feature (plan, version, feature_key, enabled, monthly_limit) values
  ('free', 1, 'voice_cloud', false, null),
  ('pro',  1, 'voice_cloud', true,  null),
  ('max',  1, 'voice_cloud', true,  null),
  ('free', 1, 'ads', true,  null),
  ('pro',  1, 'ads', false, null),
  ('max',  1, 'ads', false, null),
  -- Local model: only the lifetime pack (PP-D82); Pro and Max do not include it.
  ('free',     1, 'slm_logging', false, null),
  ('pro',      1, 'slm_logging', false, null),
  ('max',      1, 'slm_logging', false, null),
  ('slm_pack', 1, 'slm_logging', true,  null);

insert into usage_period (period) values (current_usage_period());

-- Monthly usage roll-over: counting is by usage_period, nothing is deleted. A new month's row
-- appears at 18:31 UTC every day (00:01 India time) and is a no-op after the first run.
select cron.schedule('usage-period-rollover', '31 18 * * *',
  $$ insert into public.usage_period (period) values (public.current_usage_period())
     on conflict do nothing $$);

-- Question log: purge rows older than 90 days (PP-D60).
select cron.schedule('question-log-purge', '15 21 * * *',
  $$ delete from public.question_log where logged_on < (now() at time zone 'Asia/Kolkata')::date - 90 $$);

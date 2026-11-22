-- P14 step 8: feature key `voice_local` (download and use of the on-device voice model).
-- Data only: no new table or function. Granted to every plan and to the slm_pack in matrix v2 (from 1 Dec 2026, India time).
-- Moving it to "pack only" later = delete the free/pro/max rows (a config change, no app update).
insert into plan_feature (plan, version, feature_key, enabled, monthly_limit)
select p, (select max(id) from plan_version), 'voice_local', true, null
from unnest(array['free','pro','max','slm_pack']) p;

-- P12 part C. Purchases, plan state, matrix versions, pack refund, config inputs. Run with: supabase test db
begin;
select plan(41);

create function pg_temp.denied(role_name text, tbl text) returns boolean language plpgsql as $f$
declare ok boolean := false;
begin
  execute format('set local role %I', role_name);
  begin execute format('select 1 from public.%I limit 1', tbl);
  exception when insufficient_privilege then ok := true; end;
  reset role;
  return ok;
end $f$;
grant execute on function pg_temp.denied(text, text) to public;
select ok(pg_temp.denied('anon', t) and pg_temp.denied('authenticated', t), 'app roles denied: ' || t)
from unnest(array['rtdn_message', 'config_release']) t;

create function pg_temp.buy(p_sid text, p_product text, p_token text, p_state text, p_expires interval, p_order text default 'GPA.1')
returns jsonb language sql as $f$
  select fn_billing_apply(jsonb_build_object('sid', p_sid, 'productId', p_product, 'tokenHash', p_token, 'orderId', p_order,
         'state', p_state, 'expiresAt', case when p_expires is null then null else (now() + p_expires)::text end, 'acknowledged', true)) $f$;

update plan_version set effective_from = '2020-01-01' where notes like 'v1%';
create temp table ver as select id as v1 from plan_version where notes like 'v1%';
grant select on ver to public;

-- ------------------------------------------------------------ first purchase
select is(pg_temp.buy('nobody', 'pro_monthly', 't0', 'active', interval '30 days') ->> 'status', 'no_user', 'no purchase without a signed-in user');
select fn_sign_in('s1', 1);
select is(pg_temp.buy('s1', 'pro_monthly', 't1', 'active', interval '30 days') ->> 'plan', 'pro', 'an active Pro purchase makes the plan Pro');
select is((select matrix_version from app_user where sid = 's1'), (select v1 from ver), 'the payer keeps the matrix version in force when they bought');
select ok((select plan_valid_until from app_user where sid = 's1') > now() + interval '29 days', 'plan period = the purchase expiry');
select is((select acknowledged_at is not null from purchase where token_hash = 't1'), true, 'acknowledgement is recorded');
select is((fn_purchase_lookup('t1')) ->> 'sid', 's1', 'a notification can find the user from the token');
select is(fn_purchase_lookup('unknown'), null, 'an unknown token is unknown');

-- ------------------------------------------------------------ matrix version moves at renewal only (S6-C8)
insert into plan_version (effective_from, notes) values (now() - interval '1 hour', 'v2');
create temp table ver2 as select id as v2 from plan_version where notes = 'v2';
grant select on ver2 to public;
select pg_temp.buy('s1', 'pro_monthly', 't1', 'cancelled', interval '30 days');
select is((select matrix_version from app_user where sid = 's1'), (select v1 from ver), 'cancelling mid-period keeps the old matrix');
select is((select plan from app_user where sid = 's1'), 'pro', 'a cancelled subscription keeps access until the period ends');
select pg_temp.buy('s1', 'pro_monthly', 't1', 'active', interval '60 days');
select is((select matrix_version from app_user where sid = 's1'), (select v2 from ver2), 'renewal moves the payer to the current matrix');
select pg_temp.buy('s1', 'pro_monthly', 't1', 'grace', interval '60 days');
select is((select matrix_version from app_user where sid = 's1'), (select v2 from ver2), 'grace does not change the matrix again');

-- ------------------------------------------------------------ the state machine (LLD 05 section 4)
select is(pg_temp.buy('s1', 'pro_monthly', 't1', 'grace', interval '3 days') ->> 'plan', 'pro', 'grace keeps access');
select is(pg_temp.buy('s1', 'pro_monthly', 't1', 'on_hold', interval '-1 day') ->> 'plan', 'free', 'on hold: back to Free');
select is((select matrix_version from app_user where sid = 's1'), null, 'Free follows the current matrix (no stored version)');
select is(pg_temp.buy('s1', 'pro_monthly', 't1', 'active', interval '30 days') ->> 'plan', 'pro', 'payment fixed: Pro again');
select is(pg_temp.buy('s1', 'pro_monthly', 't1', 'expired', interval '-1 day') ->> 'plan', 'free', 'expired: Free');
select is(pg_temp.buy('s1', 'pro_monthly', 't1', 'refunded', interval '-1 day') ->> 'state', 'refunded', 'refunded');
select is(pg_temp.buy('s1', 'pro_monthly', 't1', 'active', interval '30 days') ->> 'state', 'refunded', 'a refund is final: a late "active" does not bring it back');
select is((select plan from app_user where sid = 's1'), 'free', 'and the plan stays Free');

-- ------------------------------------------------------------ two subscriptions, one pack, one thief
select fn_sign_in('s2', 1);
select pg_temp.buy('s2', 'pro_yearly', 't2a', 'active', interval '300 days');
select is(pg_temp.buy('s2', 'max_monthly', 't2b', 'active', interval '10 days') ->> 'plan', 'max', 'the higher tier wins');
select is((select plan_valid_until from app_user where sid = 's2') < now() + interval '11 days', true, 'with the period of that purchase');
select pg_temp.buy('s2', 'max_monthly', 't2b', 'expired', interval '-1 day');
select is((select plan from app_user where sid = 's2'), 'pro', 'when Max ends the remaining Pro applies');
select is(pg_temp.buy('s1', 'pro_yearly', 't2a', 'active', interval '300 days') ->> 'status', 'owned_by_other', 'a token cannot be claimed by another user');

select is(pg_temp.buy('s2', 'slm_pack', 't2p', 'active', null, 'GPA.PACK') ->> 'plan', 'pro', 'the pack does not change the plan');
select is(fn_entitlement_inputs('s2') #>> '{packs,0,plan}', 'slm_pack', 'but it appears as a pack');
select is((select matrix_version from purchase where token_hash = 't2p'), (select v2 from ver2), 'the pack keeps the version it was bought under, for life');

-- ------------------------------------------------------------ refund once per sid (S6-C14)
select is(fn_pack_for_refund('s2') ->> 'orderId', 'GPA.PACK', 'the active pack is refundable');
select is(fn_refund_claim('s2', 'slm_pack', 'GPA.PACK'), true, 'first claim wins');
select is(fn_refund_claim('s2', 'slm_pack', 'GPA.PACK'), false, 'the second is refused');
select fn_refund_release('s2', 'slm_pack');
select is(fn_refund_claim('s2', 'slm_pack', 'GPA.PACK'), true, 'after Google failed, the claim can be taken again');
select fn_refund_done('s2', 't2p');
select is(jsonb_array_length(fn_entitlement_inputs('s2') -> 'packs'), 0, 'a refunded pack is gone from the entitlement');
select fn_account_delete('s2');
select is(fn_refund_claim('s2', 'slm_pack', 'GPA.PACK'), false, 'deleting the account does not earn a second refund');

-- ------------------------------------------------------------ notifications and config
select is(fn_rtdn_seen('m1'), false, 'new message');
select fn_rtdn_mark('m1');
select is(fn_rtdn_seen('m1'), true, 'replayed message is recognised');

insert into plan_version (effective_from, notes) values (now() + interval '10 days', 'v3 announced');
select fn_sign_in('s3', 1);
select pg_temp.buy('s3', 'max_yearly', 't3', 'active', interval '300 days');
update app_user set matrix_version = (select v1 from ver) where sid = 's3';
select is((select array_agg((e ->> 'version')::int order by (e ->> 'version')::int) from jsonb_array_elements(fn_config_inputs() -> 'versions') e),
          -- every version up to the next announced one (only the NEXT future version is announced; migration 7 adds one)
          (select array_agg(id order by id) from plan_version
            where effective_from <= (select min(effective_from) from plan_version where effective_from > now())),
          'config carries current, announced and still-held versions');
select is((fn_config_inputs() ->> 'currentVersion')::int, (select v2 from ver2), 'current version');
update server_setting set value = '{"slm_logging": true}'::jsonb where key = 'kill_switches';
select is(fn_config_inputs() -> 'killSwitches', '{"slm_logging": true}'::jsonb, 'admin kill switches are returned');

select is(fn_config_next_version('test', 5), 6::bigint, 'next version is above the floor');
select fn_config_record('test', 6, null, 'admin@example.com', 'abc');
select is(fn_config_next_version('test', 2), 7::bigint, 'and above anything already released');

select * from finish();
rollback;

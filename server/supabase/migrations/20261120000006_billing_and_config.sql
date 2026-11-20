-- P12 part C. Purchases, Play notifications, pack refund and config publishing.
-- Same rules as part B: tables denied to the app roles, functions callable only by the service role.

-- ------------------------------------------------------------------ new tables
-- Pub/Sub message ids already handled, so a replayed notification is a no-op.
create table rtdn_message (
  message_id text primary key,
  seen_at    timestamptz not null default now()
);

-- Every config file the server published: the version only goes up (FC-31).
create table config_release (
  channel        text   not null check (channel in ('test', 'prod')),
  config_version bigint not null,
  matrix_version int references plan_version (id),
  admin          text   not null,
  payload_sha256 text   not null,
  released_at    timestamptz not null default now(),
  primary key (channel, config_version)
);

do $$
declare t text;
begin
  foreach t in array array['rtdn_message', 'config_release']
  loop
    execute format('alter table public.%I enable row level security', t);
    execute format('alter table public.%I force row level security', t);
    execute format('revoke all on public.%I from anon, authenticated', t);
  end loop;
end $$;

-- Admin-editable kill switches merged into the published config: {"feature_key": true}.
insert into server_setting (key, value) values ('kill_switches', '{}'::jsonb);

select cron.schedule('rtdn-message-purge', '30 21 * * *',
  $$ delete from public.rtdn_message where seen_at < now() - interval '7 days' $$);

-- ------------------------------------------------------------------ plan from purchases
-- The plan is the best subscription tier that still gives access (active, grace, or cancelled
-- but not yet ended). Its period end and matrix version come from that purchase (S6-C8).
create function fn_recompute_plan(p_sid text)
returns void language plpgsql
as $$
declare best record;
begin
  select split_part(product_id, '_', 1) as tier, expires_at, matrix_version
    into best
  from purchase
  where sid = p_sid and product_id <> 'slm_pack'
    and state in ('active', 'grace', 'cancelled') and expires_at > now()
  order by (split_part(product_id, '_', 1) = 'max') desc, expires_at desc
  limit 1;

  if found then
    update app_user set plan = best.tier, plan_valid_until = best.expires_at, matrix_version = best.matrix_version
    where sid = p_sid;
  else
    update app_user set plan = 'free', plan_valid_until = null, matrix_version = null where sid = p_sid;
  end if;
end $$;

-- ------------------------------------------------------------------ purchase upsert
-- p: {sid, productId, tokenHash, orderId, state, expiresAt, acknowledged}
-- Returns {status: ok | no_user | owned_by_other, state, plan, planValidUntil, matrixVersion}.
-- refunded and revoked are final: a later notification cannot bring them back.
-- A payer's matrix version is fixed when they buy and moves to the current one when the paid
-- period renews (monthly: each renewal, yearly: at the year end); the lifetime pack keeps its own.
create function fn_billing_apply(p jsonb)
returns jsonb language plpgsql
as $$
declare
  v_sid     text := p ->> 'sid';
  v_hash    text := p ->> 'tokenHash';
  v_state   text := p ->> 'state';
  v_expires timestamptz := nullif(p ->> 'expiresAt', '')::timestamptz;
  old       purchase;
  v_version int;
  u         app_user;
begin
  perform pg_advisory_xact_lock(hashtextextended(v_sid, 1));
  select * into u from app_user where sid = v_sid;
  if not found then return jsonb_build_object('status', 'no_user'); end if;

  select * into old from purchase where token_hash = v_hash;
  if found and old.sid <> v_sid then return jsonb_build_object('status', 'owned_by_other'); end if;

  if found and old.state in ('refunded', 'revoked') then
    v_state := old.state;
    v_expires := old.expires_at;
  end if;

  if not found then
    v_version := plan_version_at(now());
  elsif v_state = 'active' and v_expires is not null and old.expires_at is not null and v_expires > old.expires_at then
    v_version := plan_version_at(now());           -- renewed: the new period gets today's matrix
  else
    v_version := old.matrix_version;
  end if;

  insert into purchase (sid, product_id, token_hash, order_id, state, expires_at, matrix_version, acknowledged_at)
  values (v_sid, p ->> 'productId', v_hash, p ->> 'orderId', v_state, v_expires, v_version,
          case when (p ->> 'acknowledged')::boolean then now() end)
  on conflict (token_hash) do update set
    order_id        = coalesce(excluded.order_id, purchase.order_id),
    state           = excluded.state,
    expires_at      = excluded.expires_at,
    matrix_version  = excluded.matrix_version,
    acknowledged_at = coalesce(purchase.acknowledged_at, excluded.acknowledged_at),
    updated_at      = now();

  perform fn_recompute_plan(v_sid);
  select * into u from app_user where sid = v_sid;
  return jsonb_build_object('status', 'ok', 'state', v_state, 'plan', u.plan,
                            'planValidUntil', u.plan_valid_until, 'matrixVersion', u.matrix_version);
end $$;

create function fn_billing_acked(p_token_hash text)
returns void language sql
as $$ update purchase set acknowledged_at = coalesce(acknowledged_at, now()) where token_hash = p_token_hash $$;

-- Who owns a purchase token, if we have seen it: lets a notification find its user.
create function fn_purchase_lookup(p_token_hash text)
returns jsonb language sql stable
as $$
  select jsonb_build_object('sid', sid, 'productId', product_id, 'state', state, 'orderId', order_id,
                            'acknowledged', acknowledged_at is not null)
  from purchase where token_hash = p_token_hash
$$;

create function fn_user_exists(p_sid text)
returns boolean language sql stable
as $$ select exists (select 1 from app_user where sid = p_sid) $$;

-- ------------------------------------------------------------------ notifications
create function fn_rtdn_seen(p_message_id text)
returns boolean language sql stable
as $$ select exists (select 1 from rtdn_message where message_id = p_message_id) $$;

create function fn_rtdn_mark(p_message_id text)
returns void language sql
as $$ insert into rtdn_message (message_id) values (p_message_id) on conflict do nothing $$;

-- ------------------------------------------------------------------ pack refund (S6-C14)
-- The user's active local model pack, if any.
create function fn_pack_for_refund(p_sid text)
returns jsonb language sql stable
as $$
  select jsonb_build_object('orderId', order_id, 'tokenHash', token_hash)
  from purchase where sid = p_sid and product_id = 'slm_pack' and state = 'active'
  order by created_at desc limit 1
$$;

-- Once per sid and product, for ever: true = this call took the refund.
create function fn_refund_claim(p_sid text, p_product_id text, p_order_id text)
returns boolean language plpgsql
as $$
declare n int;
begin
  insert into refund_log (sid, product_id, order_id) values (p_sid, p_product_id, p_order_id)
  on conflict do nothing;
  get diagnostics n = row_count;
  return n = 1;
end $$;

-- Google refused or was unreachable: give the claim back so the user can try again.
create function fn_refund_release(p_sid text, p_product_id text)
returns void language sql
as $$ delete from refund_log where sid = p_sid and product_id = p_product_id $$;

create function fn_refund_done(p_sid text, p_token_hash text)
returns void language plpgsql
as $$
begin
  update purchase set state = 'refunded', updated_at = now() where token_hash = p_token_hash and sid = p_sid;
  perform fn_recompute_plan(p_sid);
end $$;

-- ------------------------------------------------------------------ config publishing
-- The plan matrix for the config's `plans` section (S6-C12): the version in force now, the next
-- one that is announced, the one Free is on, and every version a payer still holds (S6-C8, so the
-- phone can show "your plan" for an older version). Plus admin kill switches.
create function fn_config_inputs()
returns jsonb language plpgsql stable
as $$
declare cur int := plan_version_at(now());
begin
  return jsonb_build_object(
    'currentVersion', cur,
    'killSwitches', coalesce((select value from server_setting where key = 'kill_switches'), '{}'::jsonb),
    'versions', coalesce((
      with wanted as (
        select cur as id
        union select id from (select id from plan_version where effective_from > now() order by effective_from limit 1) nx
        union select coalesce(plan_version_at(usage_period_start()), cur)
        union select matrix_version from app_user
              where plan <> 'free' and (plan_valid_until is null or plan_valid_until > now()) and matrix_version is not null
        union select matrix_version from purchase where product_id = 'slm_pack' and state = 'active' and matrix_version is not null
      )
      select jsonb_agg(jsonb_build_object(
               'version', v.id, 'effectiveFrom', v.effective_from,
               'plans', (select jsonb_agg(jsonb_build_object(
                           'id', p.plan, 'kind', p.kind, 'order', p.sort_order,
                           'features', coalesce((select jsonb_agg(jsonb_build_object('key', f.feature_key, 'enabled', f.enabled, 'limit', f.monthly_limit)
                                                        order by f.feature_key)
                                                 from plan_feature f where f.plan = p.plan and f.version = v.id), '[]'::jsonb))
                         order by p.sort_order) from plan p)) order by v.id)
      from plan_version v where v.id in (select id from wanted where id is not null)), '[]'::jsonb));
end $$;

-- Next config version for a channel: above the highest we released and above `floor` (the version
-- already in the repo or in the bundled source file).
create function fn_config_next_version(p_channel text, p_floor bigint)
returns bigint language sql stable
as $$ select greatest(p_floor, coalesce((select max(config_version) from config_release where channel = p_channel), 0)) + 1 $$;

create function fn_config_record(p_channel text, p_version bigint, p_matrix_version int, p_admin text, p_sha text)
returns void language sql
as $$ insert into config_release (channel, config_version, matrix_version, admin, payload_sha256)
      values (p_channel, p_version, p_matrix_version, p_admin, p_sha) $$;

-- ------------------------------------------------------------------ privileges
do $$
declare f record;
begin
  for f in select p.oid::regprocedure as sig from pg_proc p join pg_namespace n on n.oid = p.pronamespace
           where n.nspname = 'public' and p.proname like 'fn\_%'
  loop
    execute format('revoke execute on function %s from public, anon, authenticated', f.sig);
    execute format('grant execute on function %s to service_role', f.sig);
    execute format('alter function %s set search_path = pg_catalog, public', f.sig);
  end loop;
end $$;

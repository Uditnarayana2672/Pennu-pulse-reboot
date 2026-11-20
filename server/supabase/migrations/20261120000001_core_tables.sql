-- P12 part A1. Penny Pulse server schema. No financial data, no identity (S6-C2):
-- only the scrambled id (sid), plan, purchases, grants, usage counts, question log.

create extension if not exists pg_cron with schema pg_catalog;

-- ---------------------------------------------------------------- plan matrix
create table plan (
  plan       text primary key,
  kind       text not null default 'plan' check (kind in ('plan', 'pack')),
  sort_order int  not null default 0
);

create table plan_version (
  id             int generated always as identity primary key,
  effective_from timestamptz not null,
  notes          text not null default ''
);

create table plan_feature (
  plan          text not null references plan (plan),
  version       int  not null references plan_version (id),
  feature_key   text not null,
  enabled       boolean not null,
  monthly_limit int check (monthly_limit is null or monthly_limit >= 0),
  primary key (plan, version, feature_key)
);

create table campaign (
  id            uuid primary key default gen_random_uuid(),
  name          text not null,
  plan          text references plan (plan),            -- null = every plan
  feature_key   text not null,
  enabled       boolean not null default true,
  monthly_limit int check (monthly_limit is null or monthly_limit >= 0),
  starts_at     timestamptz not null,
  ends_at       timestamptz not null,
  check (ends_at > starts_at)
);

-- ---------------------------------------------------------------------- users
create table app_user (
  sid               text primary key,                   -- HMAC-SHA256(sid_v1, Google sub)
  sid_version       int  not null default 1,
  plan              text not null default 'free' references plan (plan),
  plan_valid_until  timestamptz,
  matrix_version    int references plan_version (id),   -- version a payer keeps (S6-C8); null = follow current
  created_at        timestamptz not null default now(),
  deleted_at        timestamptz
);

create table purchase (
  id              uuid primary key default gen_random_uuid(),
  sid             text not null references app_user (sid) on delete cascade,
  product_id      text not null check (product_id in
                    ('pro_monthly', 'pro_yearly', 'max_monthly', 'max_yearly', 'slm_pack')),
  token_hash      text not null unique,               -- SHA-256 of the purchase token
  order_id        text,
  state           text not null check (state in
                    ('active', 'grace', 'on_hold', 'cancelled', 'expired', 'refunded', 'revoked')),
  expires_at      timestamptz,                         -- null for the lifetime pack
  matrix_version  int references plan_version (id),
  acknowledged_at timestamptz,
  created_at      timestamptz not null default now(),
  updated_at      timestamptz not null default now()
);
create index purchase_sid_idx on purchase (sid);

create table "grant" (
  id            uuid primary key default gen_random_uuid(),
  sid           text not null references app_user (sid) on delete cascade,
  feature_key   text not null,
  source        text not null check (source in ('plan', 'pack', 'override', 'campaign')),
  monthly_limit int check (monthly_limit is null or monthly_limit >= 0),
  valid_until   timestamptz,                           -- null = lifetime
  created_at    timestamptz not null default now()
);
create index grant_sid_idx on "grant" (sid);

-- ---------------------------------------------------------------------- usage
create table usage_period (
  period     date primary key,                         -- first day of the month, India time
  started_at timestamptz not null default now()
);

-- First day of the month in India time: the allowance resets on the 1st there.
create function current_usage_period(at timestamptz default now())
returns date language sql immutable
as $$ select date_trunc('month', at at time zone 'Asia/Kolkata')::date $$;

create table usage_event (
  request_id   text primary key,                       -- a retry can never count twice (PP-D48)
  sid          text not null references app_user (sid) on delete cascade,
  feature_key  text not null,
  purpose      text not null,
  usage_period date not null default current_usage_period() references usage_period (period),
  counted_at   timestamptz not null default now()
);
create index usage_event_sid_period_idx on usage_event (sid, usage_period);

-- --------------------------------------------------------------- question log
-- No sid, no link to any user, date only (PP-D60, PP-D91, S6-C11).
create table question_log (
  id              uuid primary key default gen_random_uuid(),
  masked_question text not null,
  actions_run     jsonb not null default '[]',
  workflow_id     text,
  replies         jsonb not null default '[]',         -- every cloud reply in order, placeholder text
  success         boolean not null,
  rephrased       boolean not null default false,
  language        text,
  app_version     text,
  logged_on       date not null default (now() at time zone 'Asia/Kolkata')::date
);
create index question_log_logged_on_idx on question_log (logged_on);

-- ------------------------------------------------------------- audit / refund
create table audit_log (
  id         uuid primary key default gen_random_uuid(),
  at         timestamptz not null default now(),
  admin      text not null,
  table_name text not null,
  op         text not null,
  old_value  jsonb,
  new_value  jsonb
);

-- Once per sid (S6-C14). No foreign key: it must survive account deletion, or a
-- user could delete the account and get a second refund.
create table refund_log (
  sid         text not null,
  product_id  text not null,
  order_id    text,
  refunded_at timestamptz not null default now(),
  primary key (sid, product_id)
);

-- ---------------------------------------------------------------------- helpers
-- Matrix version in force at a moment: the latest one whose effective date has passed.
create function plan_version_at(at timestamptz default now())
returns int language sql stable
as $$
  select id from plan_version where effective_from <= at order by effective_from desc, id desc limit 1
$$;

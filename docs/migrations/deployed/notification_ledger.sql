-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: notification_ledger

-- [table]
CREATE TABLE public.notification_ledger (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    slot text NOT NULL,
    kind text NOT NULL,
    local_date date NOT NULL,
    local_week date GENERATED ALWAYS AS ((date_trunc('week'::text, (local_date)::timestamp without time zone))::date) STORED NOT NULL,
    week_slot_index smallint,
    title text NOT NULL,
    body text NOT NULL,
    action_deeplink text,
    insight_id uuid,
    rupee_impact_minor bigint,
    push_subscription_id uuid,
    sent_at timestamp with time zone DEFAULT now() NOT NULL,
    read_at timestamp with time zone,
    delivery_status text DEFAULT 'sent'::text NOT NULL,
    consumes_budget boolean DEFAULT true NOT NULL,
    CONSTRAINT event_index_required CHECK ((((slot = 'event'::text) AND ((week_slot_index >= 1) AND (week_slot_index <= 2))) OR ((slot <> 'event'::text) AND (week_slot_index IS NULL)))),
    CONSTRAINT notification_ledger_delivery_status_check CHECK ((delivery_status = ANY (ARRAY['sent'::text, 'failed'::text, 'suppressed_quiet_hours'::text]))),
    CONSTRAINT notification_ledger_slot_check CHECK ((slot = ANY (ARRAY['daily'::text, 'event'::text, 'weekly'::text])))
);

-- [constraint]
ALTER TABLE ONLY public.notification_ledger
    ADD CONSTRAINT notification_ledger_pkey PRIMARY KEY (id);

-- [constraint]
ALTER TABLE ONLY public.notification_ledger
    ADD CONSTRAINT notification_ledger_insight_id_fkey FOREIGN KEY (insight_id) REFERENCES public.insight(id) ON DELETE SET NULL;

-- [constraint]
ALTER TABLE ONLY public.notification_ledger
    ADD CONSTRAINT notification_ledger_push_subscription_id_fkey FOREIGN KEY (push_subscription_id) REFERENCES public.push_subscription(id) ON DELETE SET NULL;

-- [constraint]
ALTER TABLE ONLY public.notification_ledger
    ADD CONSTRAINT notification_ledger_user_id_fkey FOREIGN KEY (user_id) REFERENCES auth.users(id) ON DELETE CASCADE;

-- [index]
CREATE UNIQUE INDEX notif_cap_daily ON public.notification_ledger USING btree (user_id, local_date) WHERE ((slot = 'daily'::text) AND consumes_budget);

-- [index]
CREATE UNIQUE INDEX notif_cap_event ON public.notification_ledger USING btree (user_id, local_week, week_slot_index) WHERE ((slot = 'event'::text) AND consumes_budget);

-- [index]
CREATE UNIQUE INDEX notif_cap_weekly ON public.notification_ledger USING btree (user_id, local_week) WHERE ((slot = 'weekly'::text) AND consumes_budget);

-- [index]
CREATE INDEX notif_unread ON public.notification_ledger USING btree (user_id, sent_at DESC) WHERE (read_at IS NULL);

-- [index]
CREATE INDEX notif_user_all ON public.notification_ledger USING btree (user_id);


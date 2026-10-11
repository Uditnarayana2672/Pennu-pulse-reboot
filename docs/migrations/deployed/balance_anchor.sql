-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: balance_anchor

-- [table]
CREATE TABLE public.balance_anchor (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    account_id uuid NOT NULL,
    amount_minor bigint NOT NULL,
    observed_at timestamp with time zone NOT NULL,
    observed_on_local date NOT NULL,
    source text NOT NULL,
    is_opening boolean DEFAULT false NOT NULL,
    estimated_at_time_minor bigint,
    gap_minor bigint,
    adjustment_txn_id uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT anchor_gap_required_unless_opening CHECK ((is_opening OR ((estimated_at_time_minor IS NOT NULL) AND (gap_minor IS NOT NULL)))),
    CONSTRAINT balance_anchor_source_check CHECK ((source = ANY (ARRAY['manual'::text, 'statement'::text, 'notification'::text, 'opening'::text])))
);

-- [constraint]
ALTER TABLE ONLY public.balance_anchor
    ADD CONSTRAINT balance_anchor_pkey PRIMARY KEY (id);

-- [constraint]
ALTER TABLE ONLY public.balance_anchor
    ADD CONSTRAINT balance_anchor_account_id_fkey FOREIGN KEY (account_id) REFERENCES public.account(id) ON DELETE CASCADE;

-- [constraint]
ALTER TABLE ONLY public.balance_anchor
    ADD CONSTRAINT balance_anchor_adjustment_txn_id_fkey FOREIGN KEY (adjustment_txn_id) REFERENCES public.txn(id) ON DELETE SET NULL;

-- [constraint]
ALTER TABLE ONLY public.balance_anchor
    ADD CONSTRAINT balance_anchor_user_id_fkey FOREIGN KEY (user_id) REFERENCES auth.users(id) ON DELETE CASCADE;

-- [index]
CREATE INDEX anchor_account ON public.balance_anchor USING btree (account_id, observed_at DESC);

-- [index]
CREATE UNIQUE INDEX anchor_one_opening_per_account ON public.balance_anchor USING btree (account_id) WHERE is_opening;

-- [index]
CREATE INDEX balance_anchor_user ON public.balance_anchor USING btree (user_id);


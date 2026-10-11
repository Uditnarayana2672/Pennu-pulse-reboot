-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: account

-- [table]
CREATE TABLE public.account (
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    household_id uuid,
    name text NOT NULL,
    name_normalized text NOT NULL,
    type text NOT NULL,
    icon text,
    is_liability boolean DEFAULT false NOT NULL,
    include_in_spendable boolean DEFAULT true NOT NULL,
    currency_code character(3) DEFAULT 'INR'::bpchar NOT NULL,
    institution_name text,
    last4 character(4),
    credit_limit_minor bigint,
    statement_day smallint,
    statement_on_last_day boolean DEFAULT false NOT NULL,
    due_day smallint,
    due_on_last_day boolean DEFAULT false NOT NULL,
    principal_outstanding_minor bigint,
    interest_rate_bps integer,
    lender_name text,
    opened_on date,
    matures_on date,
    is_default boolean DEFAULT false NOT NULL,
    is_archived boolean DEFAULT false NOT NULL,
    archived_at timestamp with time zone,
    sort_order smallint,
    metadata jsonb DEFAULT '{}'::jsonb NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    deleted_at timestamp with time zone,
    version integer DEFAULT 1 NOT NULL,
    CONSTRAINT account_credit_limit_minor_check CHECK ((credit_limit_minor >= 0)),
    CONSTRAINT account_due_day_check CHECK (((due_day >= 1) AND (due_day <= 31))),
    CONSTRAINT account_interest_rate_bps_check CHECK ((interest_rate_bps >= 0)),
    CONSTRAINT account_statement_day_check CHECK (((statement_day >= 1) AND (statement_day <= 31))),
    CONSTRAINT account_type_check CHECK ((type = ANY (ARRAY['cash'::text, 'bank'::text, 'wallet'::text, 'credit_card'::text, 'loan'::text, 'investment'::text])))
);

-- [constraint]
ALTER TABLE ONLY public.account
    ADD CONSTRAINT account_pkey PRIMARY KEY (id);

-- [constraint]
ALTER TABLE ONLY public.account
    ADD CONSTRAINT account_currency_code_fkey FOREIGN KEY (currency_code) REFERENCES public.currency(code);

-- [constraint]
ALTER TABLE ONLY public.account
    ADD CONSTRAINT account_household_fk FOREIGN KEY (household_id) REFERENCES public.household(id) ON DELETE SET NULL;

-- [constraint]
ALTER TABLE ONLY public.account
    ADD CONSTRAINT account_user_id_fkey FOREIGN KEY (user_id) REFERENCES auth.users(id) ON DELETE CASCADE;

-- [index]
CREATE UNIQUE INDEX account_one_default ON public.account USING btree (user_id) WHERE (is_default AND (deleted_at IS NULL) AND (is_archived = false));

-- [index]
CREATE UNIQUE INDEX account_unique_name ON public.account USING btree (user_id, name_normalized) WHERE ((deleted_at IS NULL) AND (is_archived = false));

-- [index]
CREATE INDEX account_user ON public.account USING btree (user_id) WHERE (deleted_at IS NULL);

-- [index]
CREATE INDEX account_user_all ON public.account USING btree (user_id);

-- [trigger (NOT ported - see architecture F-prime3)]
CREATE TRIGGER account_touch BEFORE UPDATE ON public.account FOR EACH ROW EXECUTE FUNCTION public.touch_row();


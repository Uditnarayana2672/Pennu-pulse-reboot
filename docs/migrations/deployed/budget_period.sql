-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: budget_period

-- [table]
CREATE TABLE public.budget_period (
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    household_id uuid,
    starts_on date NOT NULL,
    ends_on date NOT NULL,
    currency_code character(3) DEFAULT 'INR'::bpchar NOT NULL,
    expected_income_minor bigint DEFAULT 0 NOT NULL,
    pct_needs smallint DEFAULT 50 NOT NULL,
    pct_wants smallint DEFAULT 30 NOT NULL,
    pct_future smallint DEFAULT 20 NOT NULL,
    pct_debt smallint DEFAULT 0 NOT NULL,
    carried_from_budget_period_id uuid,
    review_dismissed_at timestamp with time zone,
    metadata jsonb DEFAULT '{}'::jsonb NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    deleted_at timestamp with time zone,
    version integer DEFAULT 1 NOT NULL,
    CONSTRAINT budget_period_expected_income_minor_check CHECK ((expected_income_minor >= 0)),
    CONSTRAINT budget_period_pct_debt_check CHECK (((pct_debt >= 0) AND (pct_debt <= 100))),
    CONSTRAINT budget_period_pct_future_check CHECK (((pct_future >= 0) AND (pct_future <= 100))),
    CONSTRAINT budget_period_pct_needs_check CHECK (((pct_needs >= 0) AND (pct_needs <= 100))),
    CONSTRAINT budget_period_pct_wants_check CHECK (((pct_wants >= 0) AND (pct_wants <= 100))),
    CONSTRAINT period_dates_ordered CHECK ((ends_on >= starts_on)),
    CONSTRAINT period_pct_sums_to_100 CHECK (((((pct_needs + pct_wants) + pct_future) + pct_debt) = 100))
);

-- [constraint]
ALTER TABLE ONLY public.budget_period
    ADD CONSTRAINT budget_period_pkey PRIMARY KEY (id);

-- [constraint]
ALTER TABLE ONLY public.budget_period
    ADD CONSTRAINT period_no_overlap EXCLUDE USING gist (user_id WITH =, daterange(starts_on, ends_on, '[]'::text) WITH &&) WHERE ((deleted_at IS NULL)) DEFERRABLE;

-- [constraint]
ALTER TABLE ONLY public.budget_period
    ADD CONSTRAINT budget_period_carried_from_budget_period_id_fkey FOREIGN KEY (carried_from_budget_period_id) REFERENCES public.budget_period(id);

-- [constraint]
ALTER TABLE ONLY public.budget_period
    ADD CONSTRAINT budget_period_currency_code_fkey FOREIGN KEY (currency_code) REFERENCES public.currency(code);

-- [constraint]
ALTER TABLE ONLY public.budget_period
    ADD CONSTRAINT budget_period_household_fk FOREIGN KEY (household_id) REFERENCES public.household(id) ON DELETE SET NULL;

-- [constraint]
ALTER TABLE ONLY public.budget_period
    ADD CONSTRAINT budget_period_user_id_fkey FOREIGN KEY (user_id) REFERENCES auth.users(id) ON DELETE CASCADE;

-- [index]
CREATE INDEX budget_period_carried ON public.budget_period USING btree (carried_from_budget_period_id) WHERE (carried_from_budget_period_id IS NOT NULL);

-- [index]
CREATE INDEX budget_period_user_all ON public.budget_period USING btree (user_id);

-- [index]
CREATE INDEX budget_period_user_range ON public.budget_period USING btree (user_id, starts_on, ends_on) WHERE (deleted_at IS NULL);

-- [trigger (NOT ported - see architecture F-prime3)]
CREATE TRIGGER budget_period_touch BEFORE UPDATE ON public.budget_period FOR EACH ROW EXECUTE FUNCTION public.touch_row();


-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: recurring

-- [table]
CREATE TABLE public.recurring (
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    name text NOT NULL,
    category_id uuid NOT NULL,
    account_id uuid,
    merchant_normalized text,
    amount_minor bigint NOT NULL,
    currency_code character(3) DEFAULT 'INR'::bpchar NOT NULL,
    day_of_month smallint,
    on_last_day boolean DEFAULT false NOT NULL,
    interval_days smallint,
    next_due_on date NOT NULL,
    last_posted_on date,
    bucket text,
    auto_post boolean DEFAULT false NOT NULL,
    end_on date,
    is_active boolean DEFAULT true NOT NULL,
    is_subscription boolean DEFAULT false NOT NULL,
    annualised_cost_minor bigint,
    previous_amount_minor bigint,
    price_last_changed_on date,
    review_due_on date,
    last_reviewed_on date,
    last_review_outcome text,
    cancel_url text,
    detected_from_candidate_id uuid,
    metadata jsonb DEFAULT '{}'::jsonb NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    deleted_at timestamp with time zone,
    version integer DEFAULT 1 NOT NULL,
    CONSTRAINT recurring_amount_minor_check CHECK ((amount_minor > 0)),
    CONSTRAINT recurring_bucket_check CHECK ((bucket = ANY (ARRAY['NEEDS'::text, 'WANTS'::text, 'FUTURE'::text, 'DEBT'::text, 'EXCLUDED'::text]))),
    CONSTRAINT recurring_day_of_month_check CHECK (((day_of_month >= 1) AND (day_of_month <= 31))),
    CONSTRAINT recurring_has_a_cadence CHECK (((day_of_month IS NOT NULL) OR on_last_day OR (interval_days IS NOT NULL))),
    CONSTRAINT recurring_last_review_outcome_check CHECK ((last_review_outcome = ANY (ARRAY['keep'::text, 'cancel'::text, 'remind_later'::text])))
);

-- [constraint]
ALTER TABLE ONLY public.recurring
    ADD CONSTRAINT recurring_pkey PRIMARY KEY (id);

-- [constraint]
ALTER TABLE ONLY public.recurring
    ADD CONSTRAINT recurring_account_id_fkey FOREIGN KEY (account_id) REFERENCES public.account(id) ON DELETE SET NULL;

-- [constraint]
ALTER TABLE ONLY public.recurring
    ADD CONSTRAINT recurring_candidate_fk FOREIGN KEY (detected_from_candidate_id) REFERENCES public.recurring_candidate(id) ON DELETE SET NULL;

-- [constraint]
ALTER TABLE ONLY public.recurring
    ADD CONSTRAINT recurring_category_id_fkey FOREIGN KEY (category_id) REFERENCES public.category(id);

-- [constraint]
ALTER TABLE ONLY public.recurring
    ADD CONSTRAINT recurring_currency_code_fkey FOREIGN KEY (currency_code) REFERENCES public.currency(code);

-- [constraint]
ALTER TABLE ONLY public.recurring
    ADD CONSTRAINT recurring_user_id_fkey FOREIGN KEY (user_id) REFERENCES auth.users(id) ON DELETE CASCADE;

-- [index]
CREATE INDEX recurring_due ON public.recurring USING btree (user_id, next_due_on) WHERE (is_active AND (deleted_at IS NULL));

-- [index]
CREATE INDEX recurring_user_all ON public.recurring USING btree (user_id);

-- [trigger (NOT ported - see architecture F-prime3)]
CREATE TRIGGER recurring_touch BEFORE UPDATE ON public.recurring FOR EACH ROW EXECUTE FUNCTION public.touch_row();


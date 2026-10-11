-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: budget_limit

-- [table]
CREATE TABLE public.budget_limit (
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    household_id uuid,
    budget_period_id uuid NOT NULL,
    category_id uuid NOT NULL,
    limit_minor bigint DEFAULT 0 NOT NULL,
    carried_in_minor bigint DEFAULT 0 NOT NULL,
    flexibility_override smallint,
    rollover text DEFAULT 'none'::text NOT NULL,
    rollover_cap_minor bigint,
    metadata jsonb DEFAULT '{}'::jsonb NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    deleted_at timestamp with time zone,
    version integer DEFAULT 1 NOT NULL,
    CONSTRAINT budget_limit_carried_in_minor_check CHECK ((carried_in_minor >= 0)),
    CONSTRAINT budget_limit_flexibility_override_check CHECK (((flexibility_override >= 1) AND (flexibility_override <= 5))),
    CONSTRAINT budget_limit_limit_minor_check CHECK ((limit_minor >= 0)),
    CONSTRAINT budget_limit_rollover_cap_minor_check CHECK ((rollover_cap_minor >= 0)),
    CONSTRAINT budget_limit_rollover_check CHECK ((rollover = ANY (ARRAY['none'::text, 'carry'::text, 'carry_capped'::text]))),
    CONSTRAINT rollover_cap_required CHECK (((rollover <> 'carry_capped'::text) OR (rollover_cap_minor IS NOT NULL)))
);

-- [constraint]
ALTER TABLE ONLY public.budget_limit
    ADD CONSTRAINT budget_limit_pkey PRIMARY KEY (id);

-- [constraint]
ALTER TABLE ONLY public.budget_limit
    ADD CONSTRAINT budget_limit_budget_period_id_fkey FOREIGN KEY (budget_period_id) REFERENCES public.budget_period(id) ON DELETE CASCADE;

-- [constraint]
ALTER TABLE ONLY public.budget_limit
    ADD CONSTRAINT budget_limit_category_id_fkey FOREIGN KEY (category_id) REFERENCES public.category(id) ON DELETE RESTRICT;

-- [constraint]
ALTER TABLE ONLY public.budget_limit
    ADD CONSTRAINT budget_limit_household_fk FOREIGN KEY (household_id) REFERENCES public.household(id) ON DELETE SET NULL;

-- [constraint]
ALTER TABLE ONLY public.budget_limit
    ADD CONSTRAINT budget_limit_user_id_fkey FOREIGN KEY (user_id) REFERENCES auth.users(id) ON DELETE CASCADE;

-- [index]
CREATE INDEX budget_limit_category ON public.budget_limit USING btree (category_id);

-- [index]
CREATE UNIQUE INDEX budget_limit_one_per_category_per_period ON public.budget_limit USING btree (budget_period_id, category_id) WHERE (deleted_at IS NULL);

-- [index]
CREATE INDEX budget_limit_period ON public.budget_limit USING btree (budget_period_id) WHERE (deleted_at IS NULL);

-- [index]
CREATE INDEX budget_limit_user_all ON public.budget_limit USING btree (user_id);

-- [trigger (NOT ported - see architecture F-prime3)]
CREATE TRIGGER budget_limit_budgetable BEFORE INSERT OR UPDATE OF category_id ON public.budget_limit FOR EACH ROW EXECUTE FUNCTION public.budget_limit_category_is_budgetable();

-- [trigger (NOT ported - see architecture F-prime3)]
CREATE TRIGGER budget_limit_touch BEFORE UPDATE ON public.budget_limit FOR EACH ROW EXECUTE FUNCTION public.touch_row();


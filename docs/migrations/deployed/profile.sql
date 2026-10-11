-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: profile

-- [table]
CREATE TABLE public.profile (
    user_id uuid NOT NULL,
    display_name text,
    timezone text DEFAULT 'Asia/Kolkata'::text NOT NULL,
    locale text DEFAULT 'en-IN'::text NOT NULL,
    preferred_currency_code character(3) DEFAULT 'INR'::bpchar NOT NULL,
    monthly_income_minor bigint,
    month_start_day smallint DEFAULT 1 NOT NULL,
    month_start_day_effective_from date,
    notify_time_local time without time zone,
    quiet_hours_start_local time without time zone,
    quiet_hours_end_local time without time zone,
    implementation_intention text,
    theme text DEFAULT 'system'::text NOT NULL,
    role text DEFAULT 'user'::text NOT NULL,
    household_id uuid,
    onboarding_completed_at timestamp with time zone,
    onboarding_first_completed_at timestamp with time zone,
    metadata jsonb DEFAULT '{}'::jsonb NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    deleted_at timestamp with time zone,
    version integer DEFAULT 1 NOT NULL,
    CONSTRAINT profile_month_start_day_check CHECK (((month_start_day >= 1) AND (month_start_day <= 28))),
    CONSTRAINT profile_monthly_income_minor_check CHECK ((monthly_income_minor >= 0)),
    CONSTRAINT profile_role_check CHECK ((role = ANY (ARRAY['user'::text, 'admin'::text]))),
    CONSTRAINT profile_theme_check CHECK ((theme = ANY (ARRAY['system'::text, 'light'::text, 'dark'::text])))
);

-- [constraint]
ALTER TABLE ONLY public.profile
    ADD CONSTRAINT profile_pkey PRIMARY KEY (user_id);

-- [constraint]
ALTER TABLE ONLY public.profile
    ADD CONSTRAINT profile_household_fk FOREIGN KEY (household_id) REFERENCES public.household(id) ON DELETE SET NULL;

-- [constraint]
ALTER TABLE ONLY public.profile
    ADD CONSTRAINT profile_preferred_currency_code_fkey FOREIGN KEY (preferred_currency_code) REFERENCES public.currency(code);

-- [constraint]
ALTER TABLE ONLY public.profile
    ADD CONSTRAINT profile_user_id_fkey FOREIGN KEY (user_id) REFERENCES auth.users(id) ON DELETE CASCADE;

-- [trigger (NOT ported - see architecture F-prime3)]
CREATE TRIGGER profile_role_guard BEFORE UPDATE ON public.profile FOR EACH ROW WHEN ((CURRENT_USER = ANY (ARRAY['authenticated'::name, 'anon'::name]))) EXECUTE FUNCTION public.profile_role_is_immutable();

-- [trigger (NOT ported - see architecture F-prime3)]
CREATE TRIGGER profile_touch BEFORE UPDATE ON public.profile FOR EACH ROW EXECUTE FUNCTION public.touch_row();


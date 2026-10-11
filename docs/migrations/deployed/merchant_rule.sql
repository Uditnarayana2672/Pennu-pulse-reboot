-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: merchant_rule

-- [table]
CREATE TABLE public.merchant_rule (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    merchant_pattern text NOT NULL,
    category_id uuid NOT NULL,
    bucket text,
    confidence numeric(5,4) DEFAULT 1.0 NOT NULL,
    source text DEFAULT 'user'::text NOT NULL,
    hit_count integer DEFAULT 0 NOT NULL,
    last_used_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT merchant_rule_bucket_check CHECK ((bucket = ANY (ARRAY['NEEDS'::text, 'WANTS'::text, 'FUTURE'::text, 'DEBT'::text, 'EXCLUDED'::text]))),
    CONSTRAINT merchant_rule_source_check CHECK ((source = ANY (ARRAY['user'::text, 'seed'::text, 'learned'::text])))
);

-- [constraint]
ALTER TABLE ONLY public.merchant_rule
    ADD CONSTRAINT merchant_rule_pkey PRIMARY KEY (id);

-- [constraint]
ALTER TABLE ONLY public.merchant_rule
    ADD CONSTRAINT merchant_rule_user_id_merchant_pattern_key UNIQUE (user_id, merchant_pattern);

-- [constraint]
ALTER TABLE ONLY public.merchant_rule
    ADD CONSTRAINT merchant_rule_category_id_fkey FOREIGN KEY (category_id) REFERENCES public.category(id) ON DELETE CASCADE;

-- [constraint]
ALTER TABLE ONLY public.merchant_rule
    ADD CONSTRAINT merchant_rule_user_id_fkey FOREIGN KEY (user_id) REFERENCES auth.users(id) ON DELETE CASCADE;

-- [index]
CREATE INDEX merchant_rule_category ON public.merchant_rule USING btree (category_id);

-- [index]
CREATE INDEX merchant_rule_user ON public.merchant_rule USING btree (user_id);


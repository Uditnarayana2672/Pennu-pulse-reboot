-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: category

-- [table]
CREATE TABLE public.category (
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    household_id uuid,
    parent_id uuid,
    name text NOT NULL,
    name_normalized text NOT NULL,
    short_label text,
    icon text NOT NULL,
    colour text DEFAULT '#889096'::text NOT NULL,
    kind text NOT NULL,
    default_bucket text,
    flexibility smallint,
    is_pinned boolean DEFAULT false NOT NULL,
    is_system boolean DEFAULT false NOT NULL,
    template_key text,
    included_in_category_id uuid,
    merged_into_category_id uuid,
    sort_order smallint,
    is_archived boolean DEFAULT false NOT NULL,
    archived_at timestamp with time zone,
    metadata jsonb DEFAULT '{}'::jsonb NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    deleted_at timestamp with time zone,
    version integer DEFAULT 1 NOT NULL,
    CONSTRAINT category_bucket_matches_kind CHECK ((((kind = 'expense'::text) AND (default_bucket IS NOT NULL)) OR ((kind = 'income'::text) AND (default_bucket IS NULL)))),
    CONSTRAINT category_default_bucket_check CHECK ((default_bucket = ANY (ARRAY['NEEDS'::text, 'WANTS'::text, 'FUTURE'::text, 'DEBT'::text, 'EXCLUDED'::text]))),
    CONSTRAINT category_flexibility_check CHECK (((flexibility >= 1) AND (flexibility <= 5))),
    CONSTRAINT category_kind_check CHECK ((kind = ANY (ARRAY['income'::text, 'expense'::text]))),
    CONSTRAINT category_not_merged_into_self CHECK (((merged_into_category_id IS NULL) OR (merged_into_category_id <> id))),
    CONSTRAINT category_not_own_parent CHECK (((parent_id IS NULL) OR (parent_id <> id)))
);

-- [constraint]
ALTER TABLE ONLY public.category
    ADD CONSTRAINT category_pkey PRIMARY KEY (id);

-- [constraint]
ALTER TABLE ONLY public.category
    ADD CONSTRAINT category_household_fk FOREIGN KEY (household_id) REFERENCES public.household(id) ON DELETE SET NULL;

-- [constraint]
ALTER TABLE ONLY public.category
    ADD CONSTRAINT category_included_in_category_id_fkey FOREIGN KEY (included_in_category_id) REFERENCES public.category(id);

-- [constraint]
ALTER TABLE ONLY public.category
    ADD CONSTRAINT category_merged_into_category_id_fkey FOREIGN KEY (merged_into_category_id) REFERENCES public.category(id);

-- [constraint]
ALTER TABLE ONLY public.category
    ADD CONSTRAINT category_parent_id_fkey FOREIGN KEY (parent_id) REFERENCES public.category(id);

-- [constraint]
ALTER TABLE ONLY public.category
    ADD CONSTRAINT category_template_key_fkey FOREIGN KEY (template_key) REFERENCES public.category_template(template_key);

-- [constraint]
ALTER TABLE ONLY public.category
    ADD CONSTRAINT category_user_id_fkey FOREIGN KEY (user_id) REFERENCES auth.users(id) ON DELETE CASCADE;

-- [index]
CREATE INDEX category_included_in ON public.category USING btree (included_in_category_id) WHERE (included_in_category_id IS NOT NULL);

-- [index]
CREATE INDEX category_merged_into ON public.category USING btree (merged_into_category_id) WHERE (merged_into_category_id IS NOT NULL);

-- [index]
CREATE INDEX category_name_trgm ON public.category USING gin (name_normalized extensions.gin_trgm_ops);

-- [index]
CREATE INDEX category_parent ON public.category USING btree (parent_id) WHERE (parent_id IS NOT NULL);

-- [index]
CREATE INDEX category_template_fk ON public.category USING btree (template_key) WHERE (template_key IS NOT NULL);

-- [index]
CREATE UNIQUE INDEX category_unique_name ON public.category USING btree (user_id, kind, name_normalized) WHERE ((deleted_at IS NULL) AND (is_archived = false));

-- [index]
CREATE INDEX category_user_all ON public.category USING btree (user_id);

-- [index]
CREATE INDEX category_user_kind ON public.category USING btree (user_id, kind) WHERE ((deleted_at IS NULL) AND (is_archived = false));

-- [trigger (NOT ported - see architecture F-prime3)]
CREATE TRIGGER category_budgetable_guard BEFORE UPDATE OF kind, default_bucket ON public.category FOR EACH ROW EXECUTE FUNCTION public.category_stays_budgetable();

-- [trigger (NOT ported - see architecture F-prime3)]
CREATE TRIGGER category_depth_check BEFORE INSERT OR UPDATE OF parent_id ON public.category FOR EACH ROW EXECUTE FUNCTION public.category_one_level_deep();

-- [trigger (NOT ported - see architecture F-prime3)]
CREATE TRIGGER category_pin_limit_check BEFORE INSERT OR UPDATE OF is_pinned, is_archived, deleted_at, kind ON public.category FOR EACH ROW WHEN ((new.is_pinned AND (NOT new.is_archived) AND (new.deleted_at IS NULL))) EXECUTE FUNCTION public.category_pin_limit();

-- [trigger (NOT ported - see architecture F-prime3)]
CREATE TRIGGER category_touch BEFORE UPDATE ON public.category FOR EACH ROW EXECUTE FUNCTION public.touch_row();


-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: txn

-- [table]
CREATE TABLE public.txn (
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    household_id uuid,
    category_id uuid,
    account_id uuid,
    budget_period_id uuid,
    amount_minor bigint NOT NULL,
    currency_code character(3) DEFAULT 'INR'::bpchar NOT NULL,
    base_amount_minor bigint,
    fx_rate numeric(18,8),
    direction text NOT NULL,
    bucket text,
    occurred_at timestamp with time zone DEFAULT now() NOT NULL,
    occurred_on_local date NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    created_on_local date NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    deleted_at timestamp with time zone,
    instrument text,
    merchant text,
    merchant_normalized text,
    note text,
    why text,
    is_excluded boolean DEFAULT false NOT NULL,
    is_adjustment boolean DEFAULT false NOT NULL,
    is_refund boolean DEFAULT false NOT NULL,
    refunds_txn_id uuid,
    transfer_role text,
    transfer_peer_txn_id uuid,
    split_parent_txn_id uuid,
    external_ref text,
    source text DEFAULT 'manual'::text NOT NULL,
    entry_method text,
    entry_duration_ms integer,
    edited_before_save boolean DEFAULT false NOT NULL,
    metadata jsonb DEFAULT '{}'::jsonb NOT NULL,
    version integer DEFAULT 1 NOT NULL,
    CONSTRAINT txn_adjustment_is_excluded CHECK (((NOT is_adjustment) OR is_excluded)),
    CONSTRAINT txn_amount_minor_check CHECK ((amount_minor > 0)),
    CONSTRAINT txn_bucket_check CHECK ((bucket = ANY (ARRAY['NEEDS'::text, 'WANTS'::text, 'FUTURE'::text, 'DEBT'::text, 'EXCLUDED'::text]))),
    CONSTRAINT txn_bucket_matches_direction CHECK ((((direction = 'in'::text) AND (bucket IS NULL)) OR ((direction = 'transfer'::text) AND (bucket IS NULL)) OR ((direction = 'out'::text) AND (bucket IS NOT NULL)))),
    CONSTRAINT txn_category_required_unless_transfer CHECK (((direction = 'transfer'::text) OR (category_id IS NOT NULL))),
    CONSTRAINT txn_direction_check CHECK ((direction = ANY (ARRAY['in'::text, 'out'::text, 'transfer'::text]))),
    CONSTRAINT txn_entry_duration_ms_check CHECK ((entry_duration_ms >= 0)),
    CONSTRAINT txn_entry_method_check CHECK ((entry_method = ANY (ARRAY['keypad'::text, 'quick_add'::text, 'voice'::text, 'nl_text'::text, 'recurring_confirm'::text, 'inbox_accept'::text, 'import'::text]))),
    CONSTRAINT txn_instrument_check CHECK ((instrument = ANY (ARRAY['cash'::text, 'debit_card'::text, 'credit_card'::text, 'upi'::text, 'netbanking'::text, 'auto_debit'::text]))),
    CONSTRAINT txn_not_own_parent CHECK (((split_parent_txn_id IS NULL) OR (split_parent_txn_id <> id))),
    CONSTRAINT txn_not_own_peer CHECK (((transfer_peer_txn_id IS NULL) OR (transfer_peer_txn_id <> id))),
    CONSTRAINT txn_refund_is_inbound CHECK (((NOT is_refund) OR (direction = 'in'::text))),
    CONSTRAINT txn_source_check CHECK ((source = ANY (ARRAY['manual'::text, 'voice'::text, 'nl_text'::text, 'recurring'::text, 'inbox'::text, 'import'::text, 'adjustment'::text, 'transfer'::text]))),
    CONSTRAINT txn_transfer_is_excluded CHECK (((direction <> 'transfer'::text) OR (is_excluded = true))),
    CONSTRAINT txn_transfer_role_check CHECK ((transfer_role = ANY (ARRAY['from'::text, 'to'::text]))),
    CONSTRAINT txn_transfer_role_required CHECK ((((direction = 'transfer'::text) AND (transfer_role IS NOT NULL)) OR ((direction <> 'transfer'::text) AND (transfer_role IS NULL)))),
    CONSTRAINT txn_why_check CHECK ((why = ANY (ARRAY['planned'::text, 'impulse'::text, 'social'::text, 'emergency'::text]))),
    CONSTRAINT txn_why_only_on_spend CHECK (((why IS NULL) OR (direction = 'out'::text)))
);

-- [constraint]
ALTER TABLE ONLY public.txn
    ADD CONSTRAINT txn_pkey PRIMARY KEY (id);

-- [constraint]
ALTER TABLE ONLY public.txn
    ADD CONSTRAINT txn_account_id_fkey FOREIGN KEY (account_id) REFERENCES public.account(id);

-- [constraint]
ALTER TABLE ONLY public.txn
    ADD CONSTRAINT txn_budget_period_id_fkey FOREIGN KEY (budget_period_id) REFERENCES public.budget_period(id);

-- [constraint]
ALTER TABLE ONLY public.txn
    ADD CONSTRAINT txn_category_id_fkey FOREIGN KEY (category_id) REFERENCES public.category(id);

-- [constraint]
ALTER TABLE ONLY public.txn
    ADD CONSTRAINT txn_currency_code_fkey FOREIGN KEY (currency_code) REFERENCES public.currency(code);

-- [constraint]
ALTER TABLE ONLY public.txn
    ADD CONSTRAINT txn_household_fk FOREIGN KEY (household_id) REFERENCES public.household(id) ON DELETE SET NULL;

-- [constraint]
ALTER TABLE ONLY public.txn
    ADD CONSTRAINT txn_refunds_txn_id_fkey FOREIGN KEY (refunds_txn_id) REFERENCES public.txn(id) DEFERRABLE INITIALLY DEFERRED;

-- [constraint]
ALTER TABLE ONLY public.txn
    ADD CONSTRAINT txn_split_parent_txn_id_fkey FOREIGN KEY (split_parent_txn_id) REFERENCES public.txn(id) DEFERRABLE INITIALLY DEFERRED;

-- [constraint]
ALTER TABLE ONLY public.txn
    ADD CONSTRAINT txn_transfer_peer_txn_id_fkey FOREIGN KEY (transfer_peer_txn_id) REFERENCES public.txn(id) DEFERRABLE INITIALLY DEFERRED;

-- [constraint]
ALTER TABLE ONLY public.txn
    ADD CONSTRAINT txn_user_id_fkey FOREIGN KEY (user_id) REFERENCES auth.users(id) ON DELETE CASCADE;

-- [index]
CREATE INDEX txn_account ON public.txn USING btree (account_id, occurred_on_local DESC) WHERE ((deleted_at IS NULL) AND (account_id IS NOT NULL));

-- [index]
CREATE INDEX txn_budget_period ON public.txn USING btree (budget_period_id) WHERE (budget_period_id IS NOT NULL);

-- [index]
CREATE INDEX txn_category_recent ON public.txn USING btree (user_id, category_id, created_on_local DESC) WHERE (deleted_at IS NULL);

-- [index]
CREATE INDEX txn_dup_window ON public.txn USING btree (user_id, merchant_normalized, amount_minor, occurred_at) WHERE (deleted_at IS NULL);

-- [index]
CREATE INDEX txn_external_ref ON public.txn USING btree (user_id, external_ref) WHERE (external_ref IS NOT NULL);

-- [index]
CREATE INDEX txn_merchant_trgm ON public.txn USING gin (merchant_normalized extensions.gin_trgm_ops);

-- [index]
CREATE INDEX txn_note_trgm ON public.txn USING gin (note extensions.gin_trgm_ops);

-- [index]
CREATE INDEX txn_period_category ON public.txn USING btree (budget_period_id, category_id) WHERE (deleted_at IS NULL);

-- [index]
CREATE INDEX txn_refunds ON public.txn USING btree (refunds_txn_id) WHERE (refunds_txn_id IS NOT NULL);

-- [index]
CREATE INDEX txn_split_parent ON public.txn USING btree (split_parent_txn_id) WHERE (split_parent_txn_id IS NOT NULL);

-- [index]
CREATE INDEX txn_transfer_peer ON public.txn USING btree (transfer_peer_txn_id) WHERE (transfer_peer_txn_id IS NOT NULL);

-- [index]
CREATE INDEX txn_user_all ON public.txn USING btree (user_id);

-- [index]
CREATE INDEX txn_user_created_local ON public.txn USING btree (user_id, created_on_local DESC) WHERE ((deleted_at IS NULL) AND (source = 'manual'::text));

-- [index]
CREATE INDEX txn_user_occurred ON public.txn USING btree (user_id, occurred_on_local DESC) WHERE (deleted_at IS NULL);

-- [trigger (NOT ported - see architecture F-prime3)]
CREATE TRIGGER txn_category_kind_check BEFORE INSERT OR UPDATE OF category_id, direction, is_refund ON public.txn FOR EACH ROW EXECUTE FUNCTION public.txn_category_kind_matches();

-- [trigger (NOT ported - see architecture F-prime3)]
CREATE TRIGGER txn_split_parent_guard AFTER INSERT OR UPDATE OF split_parent_txn_id ON public.txn FOR EACH ROW EXECUTE FUNCTION public.txn_split_parent_excluded();

-- [trigger (NOT ported - see architecture F-prime3)]
CREATE TRIGGER txn_touch BEFORE UPDATE ON public.txn FOR EACH ROW EXECUTE FUNCTION public.touch_row();


-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: habit_log

-- [table]
CREATE TABLE public.habit_log (
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    local_date date NOT NULL,
    zero_spend_confirmed boolean DEFAULT false NOT NULL,
    txn_count smallint DEFAULT 0 NOT NULL,
    logged boolean GENERATED ALWAYS AS (((txn_count > 0) OR zero_spend_confirmed)) STORED,
    freeze_used boolean DEFAULT false NOT NULL,
    first_txn_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT habit_freeze_only_on_empty_day CHECK (((NOT freeze_used) OR ((txn_count = 0) AND (NOT zero_spend_confirmed)))),
    CONSTRAINT habit_log_txn_count_check CHECK ((txn_count >= 0)),
    CONSTRAINT habit_zero_spend_excludes_txns CHECK (((NOT zero_spend_confirmed) OR (txn_count = 0)))
);

-- [constraint]
ALTER TABLE ONLY public.habit_log
    ADD CONSTRAINT habit_log_pkey PRIMARY KEY (id);

-- [constraint]
ALTER TABLE ONLY public.habit_log
    ADD CONSTRAINT habit_log_user_id_fkey FOREIGN KEY (user_id) REFERENCES auth.users(id) ON DELETE CASCADE;

-- [index]
CREATE UNIQUE INDEX habit_log_one_per_day ON public.habit_log USING btree (user_id, local_date);

-- [index]
CREATE INDEX habit_log_user_all ON public.habit_log USING btree (user_id);

-- [index]
CREATE INDEX habit_user_date ON public.habit_log USING btree (user_id, local_date DESC);

-- [trigger (NOT ported - see architecture F-prime3)]
CREATE TRIGGER habit_log_touch BEFORE UPDATE ON public.habit_log FOR EACH ROW EXECUTE FUNCTION public.touch_updated_at();


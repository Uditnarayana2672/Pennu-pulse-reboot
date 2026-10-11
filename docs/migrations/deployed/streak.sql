-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: streak

-- [table]
CREATE TABLE public.streak (
    user_id uuid NOT NULL,
    current integer DEFAULT 0 NOT NULL,
    longest integer DEFAULT 0 NOT NULL,
    freezes_left smallint DEFAULT 2 NOT NULL,
    freezes_reset_on date,
    last_active_date date,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT streak_current_check CHECK ((current >= 0)),
    CONSTRAINT streak_freezes_left_check CHECK ((freezes_left >= 0)),
    CONSTRAINT streak_longest_check CHECK ((longest >= 0))
);

-- [constraint]
ALTER TABLE ONLY public.streak
    ADD CONSTRAINT streak_pkey PRIMARY KEY (user_id);

-- [constraint]
ALTER TABLE ONLY public.streak
    ADD CONSTRAINT streak_user_id_fkey FOREIGN KEY (user_id) REFERENCES auth.users(id) ON DELETE CASCADE;

-- [trigger (NOT ported - see architecture F-prime3)]
CREATE TRIGGER streak_touch BEFORE UPDATE ON public.streak FOR EACH ROW EXECUTE FUNCTION public.touch_updated_at();


-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: colour_swatch

-- [table]
CREATE TABLE public.colour_swatch (
    hex text NOT NULL,
    label text NOT NULL,
    is_enabled boolean DEFAULT true NOT NULL,
    sort_order smallint NOT NULL,
    CONSTRAINT colour_swatch_hex_check CHECK ((hex ~ '^#[0-9A-Fa-f]{6}$'::text))
);

-- [constraint]
ALTER TABLE ONLY public.colour_swatch
    ADD CONSTRAINT colour_swatch_pkey PRIMARY KEY (hex);

-- [seed]
COPY public.colour_swatch (hex, label, is_enabled, sort_order) FROM stdin;
#E5484D	Red	t	1
#E54666	Crimson	t	2
#D6409F	Pink	t	3
#8E4EC6	Purple	t	4
#6E56CF	Violet	t	5
#5B5BD6	Indigo	t	6
#0588F0	Blue	t	7
#0090FF	Sky	t	8
#12A594	Teal	t	9
#30A46C	Green	t	10
#F76B15	Orange	t	11
#889096	Grey	t	12
\.


-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: currency

-- [table]
CREATE TABLE public.currency (
    code character(3) NOT NULL,
    name text NOT NULL,
    symbol text NOT NULL,
    minor_unit smallint DEFAULT 2 NOT NULL,
    symbol_note text,
    is_enabled boolean DEFAULT false NOT NULL
);

-- [constraint]
ALTER TABLE ONLY public.currency
    ADD CONSTRAINT currency_pkey PRIMARY KEY (code);

-- [seed]
COPY public.currency (code, name, symbol, minor_unit, symbol_note, is_enabled) FROM stdin;
INR	Indian Rupee	₹	2	\N	t
\.


-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: icon_pack

-- [table]
CREATE TABLE public.icon_pack (
    pack_key text NOT NULL,
    label text NOT NULL,
    renderer text NOT NULL,
    is_enabled boolean DEFAULT true NOT NULL,
    min_app_build integer,
    sort_order smallint NOT NULL,
    CONSTRAINT icon_pack_renderer_check CHECK ((renderer = ANY (ARRAY['glyph_font'::text, 'unicode'::text, 'image_url'::text])))
);

-- [constraint]
ALTER TABLE ONLY public.icon_pack
    ADD CONSTRAINT icon_pack_pkey PRIMARY KEY (pack_key);

-- [seed]
COPY public.icon_pack (pack_key, label, renderer, is_enabled, min_app_build, sort_order) FROM stdin;
tabler	Classic	glyph_font	t	\N	1
emoji_food	Food & drink	unicode	t	\N	2
\.


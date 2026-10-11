-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: category_template

-- [table]
CREATE TABLE public.category_template (
    template_key text NOT NULL,
    template_version integer DEFAULT 1 NOT NULL,
    kind text NOT NULL,
    name text NOT NULL,
    short_label text NOT NULL,
    icon text NOT NULL,
    colour text NOT NULL,
    default_bucket text,
    flexibility smallint,
    suggested_share_pct smallint,
    sort_order smallint NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    is_starter boolean DEFAULT true NOT NULL,
    CONSTRAINT category_template_default_bucket_check CHECK ((default_bucket = ANY (ARRAY['NEEDS'::text, 'WANTS'::text, 'FUTURE'::text, 'DEBT'::text, 'EXCLUDED'::text]))),
    CONSTRAINT category_template_flexibility_check CHECK (((flexibility >= 1) AND (flexibility <= 5))),
    CONSTRAINT category_template_kind_check CHECK ((kind = ANY (ARRAY['income'::text, 'expense'::text]))),
    CONSTRAINT category_template_suggested_share_pct_check CHECK (((suggested_share_pct >= 0) AND (suggested_share_pct <= 100))),
    CONSTRAINT template_bucket_matches_kind CHECK ((((kind = 'expense'::text) AND (default_bucket IS NOT NULL)) OR ((kind = 'income'::text) AND (default_bucket IS NULL))))
);

-- [constraint]
ALTER TABLE ONLY public.category_template
    ADD CONSTRAINT category_template_pkey PRIMARY KEY (template_key);

-- [seed]
COPY public.category_template (template_key, template_version, kind, name, short_label, icon, colour, default_bucket, flexibility, suggested_share_pct, sort_order, is_active, is_starter) FROM stdin;
food	1	expense	Food	Food	tabler:utensils	#E5484D	WANTS	4	40	1	t	t
groceries	1	expense	Groceries	Grocery	tabler:basket	#30A46C	NEEDS	3	22	2	t	t
transport	1	expense	Transport	Travel	tabler:bus	#0090FF	NEEDS	3	12	3	t	t
rent_housing	1	expense	Rent & Housing	Rent	tabler:home	#8E4EC6	NEEDS	1	45	4	t	t
bills	1	expense	Bills & Utilities	Bills	tabler:bolt	#F76B15	NEEDS	2	9	5	t	t
health	1	expense	Health	Health	tabler:heart	#E54666	NEEDS	2	6	6	t	t
personal_care	1	expense	Personal care	Personal	tabler:sparkles	#D6409F	NEEDS	3	4	7	t	t
shopping	1	expense	Shopping	Shopping	tabler:cart	#0588F0	WANTS	4	30	8	t	t
entertainment	1	expense	Entertainment	Fun	tabler:film	#6E56CF	WANTS	5	30	9	t	t
education	1	expense	Education	Learn	tabler:book	#12A594	NEEDS	2	2	10	t	t
emi_loans	1	expense	EMI & Loans	EMI	tabler:receipt	#5B5BD6	DEBT	1	100	11	t	t
other	1	expense	Other	Other	tabler:dots	#889096	NEEDS	3	2	12	t	t
unaccounted_out	1	expense	Unaccounted	Unacct	tabler:question	#889096	EXCLUDED	3	0	99	t	t
salary	1	income	Salary	Salary	tabler:wallet	#30A46C	\N	\N	\N	1	t	t
freelance	1	income	Freelance / Side	Freelance	tabler:laptop	#0090FF	\N	\N	\N	2	t	t
refund	1	income	Refund	Refund	tabler:undo	#F76B15	\N	\N	\N	3	t	t
other_income	1	income	Other income	Other	tabler:dots	#889096	\N	\N	\N	4	t	t
unaccounted_in	1	income	Unaccounted	Unacct	tabler:question	#889096	\N	\N	\N	99	t	t
fuel	1	expense	Fuel	Fuel	tabler:fuel	#F76B15	NEEDS	3	\N	20	t	f
cafe	1	expense	Cafe & chai	Cafe	tabler:cafe	#E5484D	WANTS	4	\N	21	t	f
subscriptions	1	expense	Subscriptions	Subs	tabler:subscriptions	#6E56CF	WANTS	4	\N	22	t	f
insurance	1	expense	Insurance	Insure	tabler:insurance	#12A594	NEEDS	1	\N	23	t	f
mobile_internet	1	expense	Mobile & internet	Mobile	tabler:mobile	#0588F0	NEEDS	2	\N	24	t	f
gifts	1	expense	Gifts	Gifts	tabler:gift	#D6409F	WANTS	4	\N	25	t	f
family_support	1	expense	Family support	Family	tabler:users	#8E4EC6	NEEDS	2	\N	26	t	f
festivals	1	expense	Festivals	Festival	tabler:celebration	#E54666	WANTS	5	\N	27	t	f
fitness	1	expense	Fitness	Fitness	tabler:fitness	#30A46C	WANTS	4	\N	28	t	f
pets	1	expense	Pets	Pets	tabler:pets	#5B5BD6	NEEDS	3	\N	29	t	f
repairs	1	expense	Repairs	Repairs	tabler:repairs	#889096	NEEDS	3	\N	30	t	f
trips	1	expense	Trips & travel	Trips	tabler:flight	#0090FF	WANTS	5	\N	31	t	f
\.


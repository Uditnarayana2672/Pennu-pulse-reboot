-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: analysis_block

-- [table]
CREATE TABLE public.analysis_block (
    key text NOT NULL,
    title text NOT NULL,
    requires_months smallint DEFAULT 0 NOT NULL,
    requires_feature text,
    default_status text DEFAULT 'pending_decision'::text NOT NULL,
    message text,
    sort_order smallint NOT NULL,
    CONSTRAINT analysis_block_default_status_check CHECK ((default_status = ANY (ARRAY['available'::text, 'locked'::text, 'blocked_on_feature'::text, 'pending_decision'::text])))
);

-- [constraint]
ALTER TABLE ONLY public.analysis_block
    ADD CONSTRAINT analysis_block_pkey PRIMARY KEY (key);

-- [seed]
COPY public.analysis_block (key, title, requires_months, requires_feature, default_status, message, sort_order) FROM stdin;
spend_by_category	Where the money went	0	\N	available	\N	1
trends_over_time	Trends over time	3	\N	locked	Needs 3 months of data — {remaining_months} to go	2
weekday_weekend	Weekday vs weekend	1	\N	locked	Needs 4 weeks of logging — {remaining_days} to go	3
drift_vs_shock	Drift vs shock	2	\N	locked	Needs 2 months of data — {remaining_months} to go	4
capture_rate	How much am I catching	0	account_balances	blocked_on_feature	Arrives with account balances in Phase 2	5
why_breakdown	Planned vs impulse	1	\N	pending_decision	Chart set still being decided	6
\.


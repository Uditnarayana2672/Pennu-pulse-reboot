-- AUTO-EXTRACTED from the cluster dump by tools/extract_deployed.py. Do not edit.
-- table: icon_asset

-- [table]
CREATE TABLE public.icon_asset (
    token text NOT NULL,
    pack_key text NOT NULL,
    render_value text NOT NULL,
    label text NOT NULL,
    keywords text[] DEFAULT '{}'::text[] NOT NULL,
    kind_hint text,
    is_enabled boolean DEFAULT true NOT NULL,
    sort_order smallint NOT NULL,
    CONSTRAINT icon_asset_kind_hint_check CHECK ((kind_hint = ANY (ARRAY['income'::text, 'expense'::text])))
);

-- [constraint]
ALTER TABLE ONLY public.icon_asset
    ADD CONSTRAINT icon_asset_pkey PRIMARY KEY (token);

-- [constraint]
ALTER TABLE ONLY public.icon_asset
    ADD CONSTRAINT icon_asset_pack_key_fkey FOREIGN KEY (pack_key) REFERENCES public.icon_pack(pack_key);

-- [index]
CREATE INDEX icon_asset_pack ON public.icon_asset USING btree (pack_key);

-- [seed]
COPY public.icon_asset (token, pack_key, render_value, label, keywords, kind_hint, is_enabled, sort_order) FROM stdin;
tabler:utensils	tabler	ti ti-tools-kitchen-2	Food	{food,eat,restaurant,meal,lunch,dinner}	expense	t	1
tabler:basket	tabler	ti ti-basket	Groceries	{grocery,supermarket,vegetables,kirana}	expense	t	2
tabler:bus	tabler	ti ti-bus	Transport	{travel,commute,bus,taxi,metro}	expense	t	3
tabler:home	tabler	ti ti-home	Home	{rent,house,housing,pg}	expense	t	4
tabler:bolt	tabler	ti ti-bolt	Bills	{electricity,utilities,power,water}	expense	t	5
tabler:heart	tabler	ti ti-heart	Health	{medical,doctor,medicine,hospital}	expense	t	6
tabler:sparkles	tabler	ti ti-sparkles	Personal	{care,grooming,salon,beauty}	expense	t	7
tabler:cart	tabler	ti ti-shopping-cart	Shopping	{clothes,apparel,buy,store}	expense	t	8
tabler:film	tabler	ti ti-movie	Fun	{entertainment,movie,cinema,ott}	expense	t	9
tabler:book	tabler	ti ti-book	Learn	{education,course,study,books}	expense	t	10
tabler:receipt	tabler	ti ti-receipt	EMI	{loan,emi,instalment,debt}	expense	t	11
tabler:gift	tabler	ti ti-gift	Gifts	{present,gift,birthday,festival}	expense	t	12
tabler:users	tabler	ti ti-users	Family	{family,people,parents,dependents}	expense	t	13
tabler:fuel	tabler	ti ti-gas-station	Fuel	{petrol,diesel,fuel,pump,gas}	expense	t	14
tabler:car	tabler	ti ti-car	Car	{car,vehicle,parking,service,toll}	expense	t	15
tabler:bike	tabler	ti ti-motorbike	Bike	{bike,scooter,motorcycle,"two wheeler"}	expense	t	16
tabler:flight	tabler	ti ti-plane	Trips	{flight,trip,holiday,vacation,travel}	expense	t	17
tabler:mobile	tabler	ti ti-device-mobile	Mobile	{recharge,phone,prepaid,sim,postpaid}	expense	t	18
tabler:internet	tabler	ti ti-wifi	Internet	{broadband,wifi,internet,fibre,data}	expense	t	19
tabler:cafe	tabler	ti ti-coffee	Cafe	{coffee,chai,cafe,tea,snacks}	expense	t	20
tabler:fitness	tabler	ti ti-barbell	Fitness	{gym,fitness,workout,sports,yoga}	expense	t	21
tabler:medicine	tabler	ti ti-pill	Medicine	{medicine,pharmacy,tablets,chemist}	expense	t	22
tabler:insurance	tabler	ti ti-shield	Insurance	{insurance,premium,policy,term,mediclaim}	expense	t	23
tabler:school	tabler	ti ti-school	School fees	{school,fees,tuition,college,coaching}	expense	t	24
tabler:kids	tabler	ti ti-baby-carriage	Kids	{kids,children,baby,childcare,diapers}	expense	t	25
tabler:pets	tabler	ti ti-paw	Pets	{pet,dog,cat,vet,pets}	expense	t	26
tabler:clothes	tabler	ti ti-shirt	Clothing	{clothes,apparel,fashion,footwear}	expense	t	27
tabler:salon	tabler	ti ti-scissors	Salon	{salon,haircut,parlour,grooming}	expense	t	28
tabler:home-goods	tabler	ti ti-sofa	Home goods	{furniture,decor,appliance,household}	expense	t	29
tabler:repairs	tabler	ti ti-tool	Repairs	{repair,maintenance,plumber,electrician}	expense	t	30
tabler:laundry	tabler	ti ti-wash-machine	Laundry	{laundry,ironing,dhobi,"dry clean"}	expense	t	31
tabler:water	tabler	ti ti-droplet	Water	{water,can,tanker,ro}	expense	t	32
tabler:subscriptions	tabler	ti ti-repeat	Subscriptions	{subscription,recurring,ott,netflix,prime}	expense	t	33
tabler:gaming	tabler	ti ti-device-gamepad-2	Gaming	{games,gaming,console,steam}	expense	t	34
tabler:events	tabler	ti ti-ticket	Events	{tickets,concert,event,show,match}	expense	t	35
tabler:celebration	tabler	ti ti-cake	Celebration	{birthday,party,festival,wedding,anniversary}	expense	t	36
tabler:charity	tabler	ti ti-heart-handshake	Donation	{donation,charity,temple,daan,give}	expense	t	37
tabler:tax	tabler	ti ti-receipt-tax	Tax	{tax,gst,"income tax",tds,"advance tax"}	expense	t	38
tabler:card	tabler	ti ti-credit-card	Card	{"credit card",card,bill,statement}	expense	t	39
tabler:wallet	tabler	ti ti-wallet	Salary	{salary,pay,wages,income,ctc}	income	t	1
tabler:laptop	tabler	ti ti-device-laptop	Freelance	{freelance,side,gig,contract,consulting}	income	t	2
tabler:business	tabler	ti ti-building-store	Business	{business,shop,sales,profit,trade}	income	t	3
tabler:interest	tabler	ti ti-building-bank	Interest	{interest,bank,fd,savings,deposit,rd}	income	t	4
tabler:investments	tabler	ti ti-chart-line	Investments	{investment,dividend,stocks,"mutual fund",sip}	income	t	5
tabler:rent-income	tabler	ti ti-building-community	Rent received	{rent,tenant,property,lease,landlord}	income	t	6
tabler:bonus	tabler	ti ti-trending-up	Bonus	{bonus,incentive,appraisal,raise,variable}	income	t	7
tabler:reimbursement	tabler	ti ti-report-money	Reimbursement	{reimbursement,claim,office,expense,travel}	income	t	8
tabler:undo	tabler	ti ti-arrow-back-up	Refund	{refund,return,reversal,cancelled}	income	t	9
tabler:cashback	tabler	ti ti-discount	Cashback	{cashback,reward,offer,points,discount}	income	t	10
tabler:cash-in	tabler	ti ti-coins	Cash	{cash,coins,tips,hand}	income	t	11
tabler:windfall	tabler	ti ti-moneybag	Windfall	{windfall,maturity,lottery,"one time",matured}	income	t	12
tabler:pension	tabler	ti ti-certificate	Pension	{pension,retirement,annuity,pf,gratuity}	income	t	13
tabler:family-support	tabler	ti ti-users-group	Family	{family,support,parents,"pocket money",gift}	income	t	14
tabler:dots	tabler	ti ti-dots	Other	{other,misc,general,default}	\N	t	90
tabler:question	tabler	ti ti-question-mark	Unaccounted	{unknown,unaccounted,question,adjustment}	\N	t	91
emoji:ramen	emoji_food	🍜	Ramen	{noodles,ramen,soup,food}	expense	t	1
emoji:coffee	emoji_food	☕	Coffee	{coffee,cafe,chai,drink}	expense	t	2
emoji:pizza	emoji_food	🍕	Pizza	{pizza,italian,food}	expense	t	3
emoji:burger	emoji_food	🍔	Burger	{burger,fastfood,food}	expense	t	4
emoji:curry	emoji_food	🍛	Curry	{curry,rice,indian,food}	expense	t	5
emoji:tea	emoji_food	🍵	Tea	{tea,chai,drink}	expense	t	6
emoji:fruit	emoji_food	🍎	Fruit	{fruit,apple,healthy,food}	expense	t	7
emoji:sweets	emoji_food	🍰	Sweets	{dessert,cake,sweet,mithai}	expense	t	8
\.


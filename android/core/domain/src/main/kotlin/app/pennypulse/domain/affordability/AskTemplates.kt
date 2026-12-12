package app.pennypulse.domain.affordability

import app.pennypulse.domain.ai.Language

/** One line in the three languages (AF-C5). Hinglish is Latin-script Hindi. */
private data class T(val en: String, val hinglish: String, val hi: String) {
    fun of(language: Language) =
        when (language) {
            Language.EN -> en
            Language.HINGLISH -> hinglish
            Language.HI -> hi
        }
}

/**
 * The fixed asks of LLD 24 §7.4: what stands when the composer is offline, locked, out of allowance, or its ask failed the validator.
 * Every ask of the catalogue has its question, reason and option labels here, so no ask ever depends on a model.
 */
object AskTemplates {
    fun of(
        plan: AskPlan,
        language: Language,
    ): ComposedAsk {
        val q = question(plan.id, plan.spec.reason)
        val options = plan.candidates.map { ComposedOption(it.id, label(it.id, language)) } +
            plan.extras.map { ComposedOption(it, label(it, language)) }
        return ComposedAsk(
            kind = plan.spec.kind,
            question = q.first.of(language),
            reason = q.second.of(language),
            options = options,
            minSelect = 1,
            maxSelect = if (plan.multiAllowed) options.size else 1,
            otherAllowed = plan.other != null,
            otherInput = plan.other,
            skippable = !plan.required,
            fields = plan.fields.map { f ->
                ComposedField(f.key, field(f.key).of(language), f.options.map { ComposedOption(it.id, label(it.id, language, it.hint)) })
            },
        )
    }

    fun rowLabel(
        fact: FactId,
        language: Language,
    ): String = (ROWS[fact] ?: T(fact.name, fact.name, fact.name)).of(language)

    fun fieldLabel(
        key: String,
        language: Language,
    ): String = field(key).of(language)

    fun label(
        id: String,
        language: Language,
        fallback: String = id,
    ): String = (LABELS[id] ?: T(fallback, fallback, fallback)).of(language)

    private fun field(key: String) = FIELDS[key] ?: T(key, key, key)

    private fun question(
        id: AskId,
        reason: AskReason,
    ): Pair<T, T> =
        when (id) {
            AskId.A1 -> Q_AMOUNT
            AskId.A2 -> Q_FACTS
            AskId.A6 -> Pair(
                T("This repeats every month. Is it an EMI?", "Ye har mahine repeat hota hai. Kya ye EMI hai?", "यह हर महीने दोहराता है। क्या यह EMI है?"),
                T("So I count it in your fixed costs.", "Taaki main ise fixed kharche mein ginoon.", "ताकि मैं इसे तय खर्च में गिनूँ।"),
            )
            AskId.A7 -> Pair(
                T("Which day is your card bill due?", "Card ka bill kis din due hota hai?", "कार्ड का बिल किस दिन देना होता है?"),
                T("So I keep that day safe.", "Taaki main wo din surakshit rakhoon.", "ताकि मैं वह दिन सुरक्षित रखूँ।"),
            )
            AskId.A8 -> Pair(
                T(
                    "Paying in full today isn't safe. Which can you consider?",
                    "Abhi poora dena safe nahi hai. Kaun sa chalega?",
                    "अभी पूरा देना सुरक्षित नहीं है। कौन सा चलेगा?",
                ),
                T("So I only suggest ways you'd use.", "Taaki main wahi tareeke bataoon jo aap use karein.", "ताकि मैं वही तरीके बताऊँ जो आप अपनाएँ।"),
            )
            AskId.A9 ->
                if (reason == AskReason.PARTIAL_DATE) {
                    Pair(
                        T("By when do they need the rest?", "Baaki paisa kab tak dena hai?", "बाकी पैसा कब तक देना है?"),
                        T("So I can plan the second payment.", "Taaki main doosre payment ki yojana banaoon.", "ताकि मैं दूसरे भुगतान की योजना बनाऊँ।"),
                    )
                } else {
                    Pair(
                        T(
                            "Does the seller let you pay part now and the rest later?",
                            "Kya seller kuch abhi aur baaki baad mein lene deta hai?",
                            "क्या विक्रेता कुछ अभी और बाकी बाद में लेने देता है?",
                        ),
                        T(
                            "It decides if a part payment works.",
                            "Isse tay hota hai ki part payment chalega ya nahi.",
                            "इससे तय होता है कि आंशिक भुगतान चलेगा या नहीं।",
                        ),
                    )
                }
            AskId.A10 -> Pair(
                T("Do you have an EMI offer?", "Kya aapke paas EMI offer hai?", "क्या आपके पास EMI ऑफ़र है?"),
                T("An offer lets me check the real cost.", "Offer se main asli kharcha check kar sakta hoon.", "ऑफ़र से मैं असली खर्च जाँच सकता हूँ।"),
            )
            AskId.A11 -> Pair(
                if (reason == AskReason.LOAN_START) {
                    T("Your loan details", "Aapke loan ki details", "आपके लोन की जानकारी")
                } else {
                    T("Your EMI offer", "Aapka EMI offer", "आपका EMI ऑफ़र")
                },
                T(
                    "So I can check it against your salary dates.",
                    "Taaki main ise aapki salary dates se milaoon.",
                    "ताकि मैं इसे आपकी सैलरी तारीखों से मिलाऊँ।",
                ),
            )
            AskId.A13 -> Pair(
                T(
                    "This doesn't fit safely right now. Is it needed now?",
                    "Ye abhi safe tareeke se nahi baithta. Kya abhi zaroori hai?",
                    "यह अभी सुरक्षित रूप से नहीं बैठता। क्या अभी ज़रूरी है?",
                ),
                T("Needs and wants get different advice.", "Zaroorat aur shauk ki salah alag hoti hai.", "ज़रूरत और शौक की सलाह अलग होती है।"),
            )
            AskId.A14 -> Pair(
                T("Open to cutting some flexible spending?", "Kya flexible kharche thode kam kar sakte hain?", "क्या लचीले खर्च थोड़े कम कर सकते हैं?"),
                T("I'd pick the smallest cuts that work.", "Main sabse chhote kaat chunoonga.", "मैं सबसे छोटी कटौती चुनूँगा।"),
            )
        }

    private val Q_AMOUNT = Pair(
        T("How much is it?", "Ye kitne ka hai?", "यह कितने का है?"),
        T("I need the price to check it.", "Check karne ke liye price chahiye.", "जाँचने के लिए कीमत चाहिए।"),
    )
    private val Q_FACTS = Pair(
        T("Before I check, are these right?", "Check karne se pehle, kya ye sahi hain?", "जाँचने से पहले, क्या ये सही हैं?"),
        T("So I use your real numbers.", "Taaki main aapke asli numbers use karoon.", "ताकि मैं आपके असली नंबर इस्तेमाल करूँ।"),
    )
    private val ROWS = mapOf(
        FactId.BALANCE to T("Balance across accounts", "Sab accounts ka balance", "सभी खातों का बैलेंस"),
        FactId.INCOME to T("Monthly salary", "Mahine ki salary", "मासिक सैलरी"),
        FactId.SALARY_DAY to T("Salary day", "Salary ka din", "सैलरी का दिन"),
        FactId.FIXED_COSTS to T("Fixed monthly costs", "Mahine ke fixed kharche", "मासिक तय खर्च"),
        FactId.NEW_COMMITMENT to T("Anything new?", "Kuch naya?", "कुछ नया?"),
    )
    private val FIELDS = mapOf(
        AskPlans.F_MONTHS to T("Months", "Mahine", "महीने"),
        AskPlans.F_MONTHLY to T("Monthly amount", "Mahine ki kisht", "मासिक किस्त"),
        AskPlans.F_RATE to T("Interest rate a year", "Saalana byaaj dar", "सालाना ब्याज दर"),
        AskPlans.F_TENURE to T("Months to repay", "Chukane ke mahine", "चुकाने के महीने"),
        AskPlans.F_TYPE to T("Type", "Prakaar", "प्रकार"),
        AskPlans.F_PAID_BY to T("Paid with", "Kaise chukana hai", "कैसे चुकाना है"),
        AskPlans.F_FEE to T("Processing fee", "Processing fee", "प्रोसेसिंग फ़ीस"),
        AskPlans.F_FIRST to T("First EMI", "Pehli EMI", "पहली EMI"),
        AskPlans.F_DOWN to T("Down payment", "Down payment", "डाउन पेमेंट"),
    )
    private val LABELS = mapOf(
        "yes" to T("Yes", "Haan", "हाँ"),
        "no" to T("No", "Nahi", "नहीं"),
        AskPlans.NOT_SURE to T("Not sure", "Pata nahi", "पता नहीं"),
        "yes_enter" to T("Yes, enter it", "Haan, daalta hoon", "हाँ, दर्ज करता हूँ"),
        "seen_no_numbers" to T("Seen options, no numbers", "Options dekhe, numbers nahi", "विकल्प देखे, नंबर नहीं"),
        "needed" to T("Yes, it's needed", "Haan, zaroori hai", "हाँ, ज़रूरी है"),
        "can_wait" to T("It can wait", "Ruk sakta hai", "रुक सकता है"),
        "wait" to T("Wait, then pay in full", "Ruko, phir poora do", "रुकें, फिर पूरा दें"),
        "emi" to T("EMI", "EMI", "EMI"),
        "partial" to T("Part now, rest later", "Kuch abhi, baaki baad mein", "कुछ अभी, बाकी बाद में"),
        "any" to T("Any of these", "Inme se koi bhi", "इनमें से कोई भी"),
        AskPlans.NEXT_MONTH to T("Next month", "Agle mahine", "अगले महीने"),
        "no_cost" to T("No-cost", "No-cost", "नो-कॉस्ट"),
        "with_interest" to T("With interest", "Byaaj ke saath", "ब्याज के साथ"),
        "credit_card" to T("Credit card", "Credit card", "क्रेडिट कार्ड"),
        "finance" to T("Store / finance company", "Store / finance company", "स्टोर / फ़ाइनेंस कंपनी"),
        "debit_card" to T("Debit card", "Debit card", "डेबिट कार्ड"),
    ) + AskPlans.MONTHS.associate { m -> "m$m" to T("$m months", "$m mahine", "$m महीने") }
}

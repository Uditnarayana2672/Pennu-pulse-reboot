package app.pennypulse.core.ai.harness

import app.pennypulse.domain.ai.AskTemplate
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.OutOfScopeKind

/** The model-free replies (LLD 21 §5.2, §10.0, §11.2, FC-177). */
enum class TemplateKind { CHITCHAT, NOT_A_LOG, UNCLEAR, CANT_ANSWER_YET, NOT_YET, UNLOCK, NO_DATA, NO_BUDGET, STEP_FAILED, EXPLAIN_UNAVAILABLE, NO_ADVICE }

/**
 * Penny's fixed lines in each wave 1 language (PP-D96): ask-backs (§9.1), refusals (§12.3) and template replies. Written into code for
 * step 7 (P13 part E answer 4); part F moves them into the content library of signed config, keyed the same way. Slots: {item} is the
 * user's own words, {a}/{b}/{price} are amounts formatted by code, {n} a count.
 */
object HarnessTexts {
    private val ASK: Map<Language, Map<AskTemplate, String>> = mapOf(
        Language.EN to mapOf(
            AskTemplate.ASK_PAID_AMOUNT to "How much did you pay for {item}?",
            AskTemplate.ASK_WHICH_AMOUNT to "Was {item} {a} or {b}?",
            AskTemplate.ASK_MISSING_AMOUNT to "How much did you spend on {item}?",
            AskTemplate.ASK_DIRECTION to "Did you pay for {item}?",
            AskTemplate.ASK_DID_PAY to "Have you already paid for {item}?",
            AskTemplate.ASK_UNIT_OR_TOTAL to "Was {price} for each {item} or the total?",
            AskTemplate.ASK_WHICH_ENTRY to "Which one?",
        ),
        Language.HINGLISH to mapOf(
            AskTemplate.ASK_PAID_AMOUNT to "{item} ke liye kitna diya?",
            AskTemplate.ASK_WHICH_AMOUNT to "{item} {a} tha ya {b}?",
            AskTemplate.ASK_MISSING_AMOUNT to "{item} pe kitna kharch hua?",
            AskTemplate.ASK_DIRECTION to "{item} ke paise aapne diye?",
            AskTemplate.ASK_DID_PAY to "{item} ke paise de diye kya?",
            AskTemplate.ASK_UNIT_OR_TOTAL to "{price} ek {item} ka tha ya total?",
            AskTemplate.ASK_WHICH_ENTRY to "Kaunsa wala?",
        ),
        Language.HI to mapOf(
            AskTemplate.ASK_PAID_AMOUNT to "{item} के लिए कितना दिया?",
            AskTemplate.ASK_WHICH_AMOUNT to "{item} {a} था या {b}?",
            AskTemplate.ASK_MISSING_AMOUNT to "{item} पर कितना खर्च हुआ?",
            AskTemplate.ASK_DIRECTION to "{item} के पैसे आपने दिए?",
            AskTemplate.ASK_DID_PAY to "क्या {item} के पैसे दे दिए?",
            AskTemplate.ASK_UNIT_OR_TOTAL to "{price} एक {item} का था या कुल?",
            AskTemplate.ASK_WHICH_ENTRY to "कौन सा?",
        ),
    )

    /** The chips of the second ask (§9.2): "Paid ₹250 · Paid a different amount · Didn't pay". */
    enum class Chip { PAID, PAID_DIFFERENT, NOT_PAID }

    private val CHIPS: Map<Language, Map<Chip, String>> = mapOf(
        Language.EN to mapOf(Chip.PAID to "Paid {a}", Chip.PAID_DIFFERENT to "Paid a different amount", Chip.NOT_PAID to "Didn't pay"),
        Language.HINGLISH to mapOf(Chip.PAID to "{a} diye", Chip.PAID_DIFFERENT to "Alag amount diya", Chip.NOT_PAID to "Nahi diya"),
        Language.HI to mapOf(Chip.PAID to "{a} दिए", Chip.PAID_DIFFERENT to "अलग रकम दी", Chip.NOT_PAID to "नहीं दिया"),
    )

    private val REFUSE: Map<Language, Map<OutOfScopeKind, String>> = mapOf(
        Language.EN to mapOf(
            OutOfScopeKind.ADVICE to "I can't recommend investments. I can show how much you invest each month or what you can set aside.",
            OutOfScopeKind.MOVE_MONEY to "I can't move money. Want me to log it once you've paid?",
            OutOfScopeKind.NON_MONEY to "I'm here for your money in Penny Pulse. Try 'where did my money go this month'.",
            OutOfScopeKind.OTHER_PERSON to "I only know what's logged on this phone.",
        ),
        Language.HINGLISH to mapOf(
            OutOfScopeKind.ADVICE to
                "Investment ki salah yahan nahi milti. Har mahine kitna invest hota hai ya kitna bachaya ja sakta hai, woh dekh sakte hain.",
            OutOfScopeKind.MOVE_MONEY to "Yahan se paise nahi bheje ja sakte. Pay karne ke baad log kar dein?",
            OutOfScopeKind.NON_MONEY to "Penny Pulse mein sirf aapke paison ki baat hoti hai. Try karein: 'is mahine paisa kahan gaya'.",
            OutOfScopeKind.OTHER_PERSON to "Sirf is phone pe log ki gayi entries ki jaankari hai.",
        ),
        Language.HI to mapOf(
            OutOfScopeKind.ADVICE to "यहाँ निवेश की सलाह नहीं मिलती। हर महीने कितना निवेश होता है या कितना बचाया जा सकता है, वह देख सकते हैं।",
            OutOfScopeKind.MOVE_MONEY to "यहाँ से पैसे नहीं भेजे जा सकते। भुगतान के बाद इसे लॉग कर दें?",
            OutOfScopeKind.NON_MONEY to "Penny Pulse में सिर्फ़ आपके पैसों की बात होती है। आज़माएँ: 'इस महीने पैसा कहाँ गया'।",
            OutOfScopeKind.OTHER_PERSON to "सिर्फ़ इस फ़ोन पर लॉग की गई एंट्री की जानकारी है।",
        ),
    )

    private val TEMPLATES: Map<Language, Map<TemplateKind, String>> = mapOf(
        Language.EN to mapOf(
            TemplateKind.CHITCHAT to "Hi! Tell me what you spent, or ask about your money.",
            TemplateKind.NOT_A_LOG to "Okay, nothing to log.",
            TemplateKind.UNCLEAR to "I didn't get that. Try 'auto 250' or ask a question.",
            TemplateKind.CANT_ANSWER_YET to "I can't answer that yet.",
            TemplateKind.NOT_YET to "I can't do that from chat yet.",
            TemplateKind.UNLOCK to "Unlock to see that.",
            TemplateKind.NO_DATA to "No entries for that period yet.",
            TemplateKind.NO_BUDGET to "There's no budget for that yet. Set limits on the Budget page.",
            TemplateKind.STEP_FAILED to "I couldn't work that out just now. Please try again.",
            TemplateKind.EXPLAIN_UNAVAILABLE to "Here are the numbers. Penny's explanation needs Penny cloud.",
            TemplateKind.NO_ADVICE to "Penny explains your numbers; it doesn't recommend investments.",
        ),
        Language.HINGLISH to mapOf(
            TemplateKind.CHITCHAT to "Hi! Batayein kya kharch kiya, ya paison ke baare mein poochhein.",
            TemplateKind.NOT_A_LOG to "Theek hai, kuch log nahi kiya.",
            TemplateKind.UNCLEAR to "Samajh nahi aaya. 'auto 250' likh kar dekhein ya koi sawaal poochhein.",
            TemplateKind.CANT_ANSWER_YET to "Iska jawab abhi nahi mil sakta.",
            TemplateKind.NOT_YET to "Yeh abhi chat se nahi hota.",
            TemplateKind.UNLOCK to "Dekhne ke liye unlock karein.",
            TemplateKind.NO_DATA to "Us period mein abhi koi entry nahi hai.",
            TemplateKind.NO_BUDGET to "Iske liye abhi koi budget nahi hai. Budget page pe limit set karein.",
            TemplateKind.STEP_FAILED to "Abhi iska hisaab nahi ho paaya. Dobara try karein.",
            TemplateKind.EXPLAIN_UNAVAILABLE to "Yeh rahe numbers. Penny ki explanation ke liye Penny cloud chahiye.",
            TemplateKind.NO_ADVICE to "Yahan sirf aapke numbers samjhaaye jaate hain; investment ki salah nahi di jaati.",
        ),
        Language.HI to mapOf(
            TemplateKind.CHITCHAT to "नमस्ते! बताइए क्या खर्च किया, या पैसों के बारे में पूछिए।",
            TemplateKind.NOT_A_LOG to "ठीक है, कुछ लॉग नहीं किया।",
            TemplateKind.UNCLEAR to "समझ नहीं आया। 'auto 250' लिखकर देखें या कोई सवाल पूछें।",
            TemplateKind.CANT_ANSWER_YET to "इसका जवाब अभी नहीं मिल सकता।",
            TemplateKind.NOT_YET to "यह अभी चैट से नहीं होता।",
            TemplateKind.UNLOCK to "देखने के लिए अनलॉक करें।",
            TemplateKind.NO_DATA to "उस अवधि में अभी कोई एंट्री नहीं है।",
            TemplateKind.NO_BUDGET to "इसके लिए अभी कोई बजट नहीं है। बजट पेज पर लिमिट सेट करें।",
            TemplateKind.STEP_FAILED to "अभी इसका हिसाब नहीं हो पाया। फिर से कोशिश करें।",
            TemplateKind.EXPLAIN_UNAVAILABLE to "ये रहे आंकड़े। Penny की व्याख्या के लिए Penny cloud चाहिए।",
            TemplateKind.NO_ADVICE to "यहाँ सिर्फ़ आपके आंकड़े समझाए जाते हैं; निवेश की सलाह नहीं दी जाती।",
        ),
    )

    /** Three suggestion chips under "I can't answer that yet" (S7-C4, LLD 21 §10.0). */
    private val SUGGESTIONS: Map<Language, List<String>> = mapOf(
        Language.EN to listOf("Where did my money go this month?", "How much can I spend today?", "How much is left in my food budget?"),
        Language.HINGLISH to listOf("Is mahine paisa kahan gaya?", "Aaj kitna kharch kar sakte hain?", "Food budget kitna bacha?"),
        Language.HI to listOf("इस महीने पैसा कहाँ गया?", "आज कितना खर्च कर सकते हैं?", "खाने का बजट कितना बचा?"),
    )

    /** The chip under the advice refusal (§12.3): the `savings_month` question. */
    private val SAVINGS_CHIP: Map<Language, String> =
        mapOf(Language.EN to "How much did I save?", Language.HINGLISH to "Kitna bachaya?", Language.HI to "कितना बचाया?")

    private val NOT_PAID: Map<Language, String> = mapOf(
        Language.EN to "Not logged: {item} (not paid).",
        Language.HINGLISH to "Log nahi kiya: {item} (paise nahi diye).",
        Language.HI to "लॉग नहीं किया: {item} (पैसे नहीं दिए)।",
    )

    /** R8: a question answered while entries still wait in the form. */
    private val WAITING: Map<Language, String> = mapOf(
        Language.EN to "This doesn't include the {n} entries waiting to be saved.",
        Language.HINGLISH to "Ismein save hone wali {n} entries shaamil nahi hain.",
        Language.HI to "इसमें सेव होने वाली {n} एंट्री शामिल नहीं हैं।",
    )
    private const val WAITING_ONE_EN = "This doesn't include the entry waiting to be saved."

    fun ask(
        language: Language,
        template: AskTemplate,
        slots: Map<String, String>,
    ): String = fill(ASK.getValue(language).getValue(template), slots)

    fun chip(
        language: Language,
        chip: Chip,
        slots: Map<String, String> = emptyMap(),
    ): String = fill(CHIPS.getValue(language).getValue(chip), slots)

    fun refuse(
        language: Language,
        kind: OutOfScopeKind,
    ): String = REFUSE.getValue(language).getValue(kind)

    fun refuseChips(
        language: Language,
        kind: OutOfScopeKind,
    ): List<String> = if (kind == OutOfScopeKind.ADVICE) listOf(SAVINGS_CHIP.getValue(language)) else emptyList()

    fun template(
        language: Language,
        kind: TemplateKind,
    ): String = TEMPLATES.getValue(language).getValue(kind)

    fun suggestions(language: Language): List<String> = SUGGESTIONS.getValue(language)

    fun notPaid(
        language: Language,
        item: String,
    ): String = fill(NOT_PAID.getValue(language), mapOf("item" to item))

    fun waiting(
        language: Language,
        n: Int,
    ): String = if (language == Language.EN && n == 1) WAITING_ONE_EN else fill(WAITING.getValue(language), mapOf("n" to n.toString()))

    private fun fill(
        text: String,
        slots: Map<String, String>,
    ): String = slots.entries.fold(text) { acc, (k, v) -> acc.replace("{$k}", v) }
}

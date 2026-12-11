package app.pennypulse.core.ai.response

/**
 * The exemplar library (LLD 24 §21.10): a few example answers per shape and language, each paired with the brief it answers. The compose
 * call carries the exemplars of the chosen shape (about 400 tokens, cached with the system prompt). They come from signed config
 * `voice.exemplars.<shape>.<lang>` so they change without an app update; [shipped] seeds the English ones from §21.14.
 *
 * Money in an exemplar is a reference, as in every answer, so the model learns to write references and never a number.
 * Hinglish and Hindi exemplars are NOT invented here: [missing] lists what the team still has to write.
 */
class ExemplarLibrary(private val entries: Map<String, List<Exemplar>> = shipped()) {
    data class Exemplar(val question: String, val brief: String, val answer: String)

    fun forShape(
        shape: Shape,
        language: String,
    ): List<Exemplar> = entries[key(shape, language)].orEmpty().take(MAX_PER_CALL)

    /** Shape and language pairs without a single exemplar: the work list for the team (listed in docs/progress.md). */
    fun missing(): List<String> = Shape.entries.flatMap { s -> LANGUAGES.filter { entries[key(s, it)].isNullOrEmpty() }.map { key(s, it) } }

    /** Config can add to or replace the shipped set per key. */
    fun with(overrides: Map<String, List<Exemplar>>): ExemplarLibrary = ExemplarLibrary(entries + overrides.filterValues { it.isNotEmpty() })

    companion object {
        val LANGUAGES = listOf("en", "hinglish", "hi")
        private const val MAX_PER_CALL = 3

        fun key(
            shape: Shape,
            language: String,
        ) = "voice.exemplars.${shape.key}.${if (language == "hi-Latn") "hinglish" else language}"

        fun shipped(): Map<String, List<Exemplar>> = mapOf(
            key(Shape.QUICK_FACT, "en") to listOf(
                Exemplar(
                    "How much on food this month?",
                    "intent total; fact f1 spent {r1.spent}, meaning vs_usual_pct 0; fact f2 left {r1.left}, days_left 11",
                    "**{r1.spent} so far, in line with last month at this point.** {r1.left} remains in the food budget for the next 11 days.",
                ),
            ),
            key(Shape.DIAGNOSIS, "en") to listOf(
                Exemplar(
                    "Why am I always broke by the 25th?",
                    "mood over_budget; f1 groceries over plan {r1.groc_over} (+24% vs plan); f2 weekend orders {r1.wk} a " +
                        "month after 9 pm; lever alert_80",
                    "**It's two steady leaks, not one big expense.**\n\n" +
                        "**Groceries** are on track for {r1.groc_total} against a {r1.groc_plan} plan (+24%). **Weekend food orders** add about " +
                        "{r1.wk} a month, mostly after 9 pm. Together they absorb the {r1.carry} you would otherwise carry into the last week.\n\n" +
                        "The fastest lever is a grocery alert at 80% of the limit; it would have flagged this month on 19 Dec.",
                ),
            ),
            key(Shape.VERDICT, "en") to listOf(
                Exemplar(
                    "Can I buy a phone for {r1.price}?",
                    "mood near_broke; headline NOT_NOW_EMI_SAFE; zero day 27 Dec, 5 days before salary; options emi, " +
                        "wait to 1 Feb; thread link groceries; goal bike",
                    "**Not in full today: your balance would reach zero around 27 Dec, about five days before salary.**\n\n" +
                        "**Why:** you have {r1.balance}, but {r1.ahead} of December spending is still ahead, and groceries are running above plan " +
                        "(the same overspend we looked at earlier). That leaves {r1.safe} you can safely spend today.\n\n" +
                        "**Options**\n- **6-month no-cost EMI (recommended if you need it now):** about {r1.fees} in fees " +
                        "and GST; your balance stays " +
                        "above {r1.floor} throughout. EMIs would be 22% of take-home until June.\n" +
                        "- **Pay in full after 1 Feb:** no extra cost. Paying in January would take you below your cushion.\n\n" +
                        "**Goal impact:** the EMI route moves your bike fund target by about a month; waiting doesn't.\n\n" +
                        "*Based on your December budget, carried into January since January's isn't set yet.*",
                ),
            ),
            key(Shape.PROGRESS, "en") to listOf(
                Exemplar(
                    "How am I doing this month?",
                    "mood doing_well; f1 under budget {r1.under}, 9 days left; best month since September; unlock {r1.move} to the bike fund",
                    "**{r1.under} under budget with 9 days left, your best month since September.** At this pace " +
                        "{r1.move} can move to the bike fund on salary day.",
                ),
            ),
            key(Shape.HEADS_UP, "en") to listOf(
                Exemplar(
                    "(proactive)",
                    "f1 rent and EMI both due 3 Jan; salary came on the 4th last month; fix keep {r1.aside} aside",
                    "**Rent and your EMI are both due on 3 Jan; last month salary arrived on the 4th.** Keeping " +
                        "{r1.aside} aside until salary lands avoids a bounced EMI.",
                ),
            ),
            key(Shape.TOUGH_MOMENT, "en") to listOf(
                Exemplar(
                    "I lost my job",
                    "mood distress; runway until 14 Feb; fixed costs rent and bike EMI; flexible budgets {r1.flex} a month",
                    "**That's a significant change. Here's where you stand and what to protect first.**\n\n" +
                        "Your current balance covers fixed costs and essential spending until about **14 Feb**. Rent and the bike EMI are the two " +
                        "payments that can't slip.\n\n" +
                        "Two steps with the most effect this week: pause flexible budgets (food delivery, shopping, " +
                        "entertainment, about {r1.flex} a month) " +
                        "and ask your lender whether an EMI holiday is available.",
                ),
            ),
        )
    }
}

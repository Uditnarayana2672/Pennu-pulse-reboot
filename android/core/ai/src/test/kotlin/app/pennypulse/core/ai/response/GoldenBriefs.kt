package app.pennypulse.core.ai.response

/** Recorded briefs for the response tests: ten per shape, English, money as references only. Index [i] varies the dates, shares and names. */
object GoldenBriefs {
    private val CATEGORIES = listOf("food", "groceries", "travel", "shopping", "bills", "fuel", "dining out", "subscriptions", "health", "transport")

    fun of(
        shape: Shape,
        i: Int,
        language: String = "en",
    ): AnswerBrief {
        val cat = CATEGORIES[i % CATEGORIES.size]
        val day = 10 + i
        val pct = 12 + i
        fun f(
            role: String,
            text: String,
            ref: String? = null,
            meaning: Map<String, String> = emptyMap(),
        ) = BriefFact("f$role$i", "k_$role", ref = ref, text = text, meaning = meaning, role = role)
        val (head, facts) = when (shape) {
            Shape.QUICK_FACT -> Headline("TOTAL", listOf("r1.total"), text = "{r1.total} spent on $cat so far, in line with last month at this point.") to
                listOf(f("context", "{r1.left} remains in the $cat budget for the next ${20 - i} days of the period, so there is room for a normal week."))
            Shape.VERDICT -> Headline(
                "NOT_NOW_EMI_SAFE",
                polarity = Polarity.NEGATIVE,
                text = "Not in full today: your balance would reach zero around $day Dec, about five days before salary.",
            ) to
                listOf(
                    f(
                        "why",
                        "you have {r1.balance}, but {r1.ahead} of December spending is still ahead, and $cat is running $pct% above plan, which leaves {r1.safe} you can safely spend today.",
                    ),
                    f(
                        "option",
                        "**6-month no-cost EMI (recommended if you need it now):** about {r1.fees} in fees and GST, and your balance stays above {r1.floor} throughout.",
                    ),
                    f("option", "**Pay in full after 1 Feb:** no extra cost, but paying in January would take you below your cushion."),
                    f("risk", "if salary comes three days late you would be short by {r1.short} on 3 Jan, so keep {r1.aside} aside."),
                    f("change", "an extra {r1.extra} before $day Dec would make paying in full safe today."),
                )
            Shape.DIAGNOSIS -> Headline("TWO_LEAKS", text = "It's two steady leaks, not one big expense.") to
                listOf(
                    f(
                        "cause",
                        "**$cat** is on track for {r1.total} against a {r1.plan} plan (+$pct% vs plan), the highest category this month and rising for three months.",
                    ),
                    f(
                        "meaning",
                        "**Weekend orders** add about {r1.wk} a month, mostly after 9 pm, and together the two absorb the {r1.carry} you would otherwise carry into the last week.",
                    ),
                    f("lever", "an alert at 80% of the $cat limit would have flagged this month on $day Dec, early enough to act."),
                )
            Shape.PLAN -> Headline("PLAN", text = "I'd set $cat to {r1.limit} and trim two flexible budgets.") to
                listOf(
                    f("change", "**$cat:** {r1.limit} a month, down from {r1.old}, which is about $pct% of your income."),
                    f("change", "**Shopping:** {r1.shop} a month, down from {r1.shop_old}, to cover the gap."),
                    f("change", "**Entertainment:** {r1.fun} a month, unchanged since March."),
                    f("why", "your last three months averaged {r1.avg} on $cat, so this keeps room for a normal month. Review the form below before saving."),
                )
            Shape.COMPARISON -> Headline("COMPARE", text = "This month is {r1.diff} lower than last month at the same point.") to
                listOf(
                    f("diff", "**$cat:** {r1.cat_now} against {r1.cat_then}, down $pct% and the biggest change."),
                    f("diff", "**Bills:** {r1.bills_now} against {r1.bills_then}, unchanged apart from one new subscription."),
                    f("diff", "**Shopping:** {r1.shop_now} against {r1.shop_then}, up because of one purchase on $day Nov."),
                )
            Shape.HEADS_UP -> Headline("DUE_CLASH", text = "Rent and your EMI are both due on 3 Jan; last month salary arrived on the 4th.") to
                listOf(
                    f("cause", "Together they come to {r1.both}, and your balance on 2 Jan is expected to be {r1.bal}."),
                    f("fix", "keeping {r1.aside} aside until salary lands avoids a bounced EMI."),
                )
            Shape.PROGRESS -> Headline("UNDER", text = "{r1.under} under budget with ${9 + i % 5} days left, your best month since September.") to
                listOf(
                    f("number", "That is $pct% less than your usual spending at this point in the month, across $cat and bills."),
                    f("unlock", "At this pace {r1.move} can move to the bike fund on salary day."),
                )
            Shape.TOUGH_MOMENT -> Headline("TOUGH", text = "That's a significant change. Here's where you stand and what to protect first.") to
                listOf(
                    f(
                        "safe",
                        "Your current balance covers fixed costs and essential spending until about **$day Feb**. Rent and the bike EMI are the two payments that can't slip.",
                    ),
                    f("step", "Pause flexible budgets (food delivery, shopping, entertainment), about {r1.flex} a month."),
                    f("step", "Ask your lender whether an EMI holiday is available."),
                    f("support", "If it would help to talk it through, I can show your runway week by week."),
                )
        }
        return AnswerBrief(
            intent = shape.key,
            shape = shape,
            headline = head,
            facts = facts,
            followups = listOf("Show details", "What if I wait?", "Remind me later"),
            language = language,
            basis = "Based on your last three months of spending.".takeIf { shape == Shape.VERDICT },
        )
    }

    val ALL: List<AnswerBrief> = Shape.entries.flatMap { s -> (0 until 10).map { of(s, it) } }
}

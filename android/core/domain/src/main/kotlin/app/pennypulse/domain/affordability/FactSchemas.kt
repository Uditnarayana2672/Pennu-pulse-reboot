package app.pennypulse.domain.affordability

/** Every fact the engine may need from the user (LLD 24 §7.2). */
enum class FactId {
    AMOUNT,
    BALANCE,
    INCOME,
    SALARY_DAY,
    FIXED_COSTS,
    COMMITMENTS,
    DEADLINE,
    NEW_COMMITMENT,
    IS_EMI,
    CARD_DUE,
    CUSHION,
    EMI_EXISTS,
    EMI_MONTHS,
    EMI_MONTHLY_OR_RATE,
    EMI_TYPE,
    EMI_PAID_BY,
    EMI_FEE,
    EMI_FIRST_DATE,
    EMI_DOWN_PAYMENT,
    EMI_CASHBACK,
    LOAN_RATE,
    LOAN_TENURE,
    LOAN_FEE,
    LOAN_START,
    LOAN_FLOATING,
    METHOD,
    PARTIAL_ALLOWED,
    PARTIAL_BY,
    NEEDED_NOW,
    CUTS_OPEN,
    TRAVEL_REFUNDABLE,
    TRAVEL_PAY_LATER,
    EDU_SCHEDULE,
    FAMILY_SPLIT,
    DEBT_CLOSES,
    EMERGENCY_SOON,
    RECURRING_START,
    RECURRING_FOR,
    INVEST_ONE_TIME,
}

/** What kind of answer a fact takes: the input type of the ask (amount keypad, date picker, percent field) and its validation. */
enum class AnswerType { AMOUNT, DATE, NUMBER, PERCENT, DAY_OF_MONTH, CHOICE, YES_NO }

/** Where the engine looks for a fact before it considers asking, in order. */
enum class FactSource { MESSAGE, SESSION, ACCOUNTS, BUDGET, PROFILE, LOGGED_SALARY, DEBT_SCHEDULES, HISTORY, CARD_ACCOUNT, SETTINGS, GOALS }

/**
 * One fact of a request type. [required] facts skip the value-of-information test; a [voi] range names how the test varies the fact.
 * [min] and [max] are the valid range of a numeric answer (money in minor units, percent in basis points); null = unbounded.
 */
data class FactSchema(
    val id: FactId,
    val lookFirst: List<FactSource>,
    val required: Boolean,
    val answer: AnswerType,
    val voi: Voi? = null,
    val min: Long? = null,
    val max: Long? = null,
) {
    /** What the engine assumes when the fact stays unknown, in words the report can name. */
    val hasSaferDefault: Boolean get() = !required
}

/** How the value-of-information test varies a fact: the optimistic and the pessimistic end (§7.3). */
enum class Voi { BALANCE, INCOME_AMOUNT, INCOME_DAY, FIXED_COSTS, EMI_FEE, EMI_FIRST_DATE, EMI_TYPE, EMI_PAID_BY }

object FactSchemas {
    private val common = listOf(
        FactSchema(FactId.AMOUNT, listOf(FactSource.MESSAGE, FactSource.SESSION), true, AnswerType.AMOUNT, min = 1L),
        FactSchema(FactId.BALANCE, listOf(FactSource.ACCOUNTS), false, AnswerType.AMOUNT, Voi.BALANCE),
        FactSchema(
            FactId.INCOME,
            listOf(FactSource.BUDGET, FactSource.PROFILE, FactSource.LOGGED_SALARY),
            false,
            AnswerType.AMOUNT,
            Voi.INCOME_AMOUNT,
            min = 1L,
        ),
        FactSchema(
            FactId.SALARY_DAY,
            listOf(FactSource.BUDGET, FactSource.PROFILE, FactSource.LOGGED_SALARY),
            false,
            AnswerType.DAY_OF_MONTH,
            Voi.INCOME_DAY,
            1,
            31,
        ),
        FactSchema(
            FactId.FIXED_COSTS,
            listOf(FactSource.DEBT_SCHEDULES, FactSource.BUDGET, FactSource.HISTORY),
            false,
            AnswerType.AMOUNT,
            Voi.FIXED_COSTS,
            min = 0L,
        ),
        FactSchema(FactId.DEADLINE, listOf(FactSource.MESSAGE), false, AnswerType.DATE),
        FactSchema(FactId.NEW_COMMITMENT, listOf(FactSource.ACCOUNTS, FactSource.HISTORY), false, AnswerType.CHOICE),
        FactSchema(FactId.CARD_DUE, listOf(FactSource.CARD_ACCOUNT), false, AnswerType.DAY_OF_MONTH, min = 1, max = 31),
        FactSchema(FactId.CUSHION, listOf(FactSource.SETTINGS, FactSource.GOALS), false, AnswerType.AMOUNT, min = 0L),
    )

    private val emi = listOf(
        FactSchema(FactId.EMI_EXISTS, listOf(FactSource.MESSAGE), false, AnswerType.YES_NO),
        FactSchema(FactId.EMI_MONTHS, listOf(FactSource.MESSAGE), true, AnswerType.NUMBER, min = 1, max = EmiOffer.MAX_MONTHS.toLong()),
        FactSchema(FactId.EMI_MONTHLY_OR_RATE, listOf(FactSource.MESSAGE), true, AnswerType.AMOUNT, min = 1L),
        FactSchema(FactId.EMI_TYPE, listOf(FactSource.MESSAGE), false, AnswerType.CHOICE, Voi.EMI_TYPE),
        FactSchema(FactId.EMI_PAID_BY, listOf(FactSource.MESSAGE, FactSource.CARD_ACCOUNT), false, AnswerType.CHOICE, Voi.EMI_PAID_BY),
        FactSchema(FactId.EMI_FEE, listOf(FactSource.MESSAGE), false, AnswerType.AMOUNT, Voi.EMI_FEE, min = 0L),
        FactSchema(FactId.EMI_FIRST_DATE, listOf(FactSource.MESSAGE), false, AnswerType.DATE, Voi.EMI_FIRST_DATE),
        FactSchema(FactId.EMI_DOWN_PAYMENT, listOf(FactSource.MESSAGE), false, AnswerType.AMOUNT, min = 0L),
        FactSchema(FactId.EMI_CASHBACK, listOf(FactSource.MESSAGE), false, AnswerType.AMOUNT, min = 0L),
    )

    private val loan = listOf(
        FactSchema(FactId.LOAN_RATE, listOf(FactSource.MESSAGE), true, AnswerType.PERCENT, min = 0, max = 6_000),
        FactSchema(FactId.LOAN_TENURE, listOf(FactSource.MESSAGE), true, AnswerType.NUMBER, min = 1, max = LOAN_MAX_MONTHS),
        FactSchema(FactId.LOAN_FEE, listOf(FactSource.MESSAGE), false, AnswerType.AMOUNT, min = 0L),
        FactSchema(FactId.LOAN_START, listOf(FactSource.MESSAGE), false, AnswerType.DATE),
        FactSchema(FactId.LOAN_FLOATING, listOf(FactSource.MESSAGE), false, AnswerType.YES_NO),
    )

    /** The extras of one request type (§7.2 "Other request types"). */
    fun extras(type: RequestType): List<FactSchema> =
        when (type) {
            RequestType.TRAVEL -> listOf(
                FactSchema(FactId.TRAVEL_REFUNDABLE, listOf(FactSource.MESSAGE), false, AnswerType.YES_NO),
                FactSchema(FactId.TRAVEL_PAY_LATER, listOf(FactSource.MESSAGE), false, AnswerType.YES_NO),
                FactSchema(FactId.DEADLINE, listOf(FactSource.MESSAGE), false, AnswerType.DATE),
            )
            RequestType.EDUCATION -> listOf(FactSchema(FactId.EDU_SCHEDULE, listOf(FactSource.MESSAGE), false, AnswerType.YES_NO))
            RequestType.FAMILY_TRANSFER -> listOf(
                FactSchema(FactId.FAMILY_SPLIT, listOf(FactSource.MESSAGE), false, AnswerType.YES_NO),
                FactSchema(FactId.PARTIAL_BY, listOf(FactSource.MESSAGE), false, AnswerType.DATE),
            )
            RequestType.DEBT_REPAYMENT -> listOf(
                FactSchema(FactId.DEBT_CLOSES, listOf(FactSource.MESSAGE, FactSource.DEBT_SCHEDULES), false, AnswerType.YES_NO),
            )
            RequestType.EMERGENCY -> listOf(FactSchema(FactId.EMERGENCY_SOON, listOf(FactSource.MESSAGE), false, AnswerType.CHOICE))
            RequestType.RECURRING -> listOf(
                FactSchema(FactId.RECURRING_START, listOf(FactSource.MESSAGE), false, AnswerType.DATE),
                FactSchema(FactId.RECURRING_FOR, listOf(FactSource.MESSAGE), false, AnswerType.NUMBER, min = 1),
            )
            RequestType.INVESTMENT -> listOf(FactSchema(FactId.INVEST_ONE_TIME, listOf(FactSource.MESSAGE), false, AnswerType.CHOICE))
            RequestType.PURCHASE, RequestType.HOUSING, RequestType.OTHER -> emptyList()
        }

    /** Whether the request is a long loan (§7.2): a lender's schedule of years, not a store's EMI. */
    fun isLoan(request: AffordRequest): Boolean = request.loan != null

    /** The facts a request needs: the common ones, the EMI offer's when EMI is on the table, the loan's, then the type's extras. */
    fun forRequest(request: AffordRequest): List<FactSchema> {
        val emiOn = request.offers.isNotEmpty() || request.methodsAccepted?.contains(Method.EMI_OFFER) == true
        val parts = common + (
            if (isLoan(request)) {
                loan
            } else if (emiOn) {
                emi
            } else {
                emptyList()
            }
            ) + extras(request.type)
        return parts.distinctBy { it.id }
    }

    const val LOAN_MAX_MONTHS = 480L
}

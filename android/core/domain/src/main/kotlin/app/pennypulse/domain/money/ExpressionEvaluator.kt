package app.pennypulse.domain.money

/** Why an entered expression was rejected (C-01, C-02, C-03). */
enum class ExpressionError {
    Empty,
    LeadingOperator,
    DoubledOperator,
    EmptyTerm,
    MalformedNumber,
    TooManyDecimals,
    AmountTooLarge,
    NegativeResult,
}

sealed interface ExpressionResult {
    data class Ok(val amount: Money) : ExpressionResult

    data class Error(val error: ExpressionError) : ExpressionResult
}

/**
 * Evaluates the + page keypad grammar left to right: `term (('+' | '−') term)*`, a term being digits
 * with at most one '.' and at most two decimals. Pure Long arithmetic. Never throws.
 *
 * A single trailing operator ("50+") is an incomplete expression, not an error: it evaluates the
 * part before it, as the comp does. Nothing else is ever dropped silently.
 */
object ExpressionEvaluator {
    private fun isOp(c: Char) = c == '+' || c == '-' || c == '−'

    fun evaluate(expression: String): ExpressionResult {
        var expr = expression.trim()
        if (expr.isEmpty()) return ExpressionResult.Error(ExpressionError.Empty)
        if (isOp(expr.last())) expr = expr.dropLast(1)
        if (expr.isEmpty()) return ExpressionResult.Error(ExpressionError.LeadingOperator)
        if (isOp(expr.first())) return ExpressionResult.Error(ExpressionError.LeadingOperator)

        var total = 0L
        var op = '+'
        val term = StringBuilder()
        var i = 0
        while (i <= expr.length) {
            val c = if (i < expr.length) expr[i] else null
            if (c == null || isOp(c)) {
                val parsed = parseTerm(term.toString())
                if (parsed is Parsed.Bad) return ExpressionResult.Error(parsed.error)
                val v = (parsed as Parsed.Value).minor
                total =
                    try {
                        if (op == '+') Math.addExact(total, v) else Math.subtractExact(total, v)
                    } catch (_: ArithmeticException) {
                        return ExpressionResult.Error(ExpressionError.AmountTooLarge)
                    }
                if (total > Money.MAX_ENTRY.minor) return ExpressionResult.Error(ExpressionError.AmountTooLarge)
                term.clear()
                if (c != null) {
                    if (i + 1 < expr.length && isOp(expr[i + 1])) return ExpressionResult.Error(ExpressionError.DoubledOperator)
                    op = if (c == '+') '+' else '-'
                }
            } else {
                term.append(c)
            }
            i++
        }
        if (total < 0) return ExpressionResult.Error(ExpressionError.NegativeResult)
        return ExpressionResult.Ok(Money(total))
    }

    /** Save is enabled only for a strictly positive amount (C-03, `txn_amount_minor_check`). */
    fun isSaveable(result: ExpressionResult) = result is ExpressionResult.Ok && result.amount.minor > 0

    private sealed interface Parsed {
        data class Value(val minor: Long) : Parsed

        data class Bad(val error: ExpressionError) : Parsed
    }

    private fun parseTerm(t: String): Parsed {
        if (t.isEmpty()) return Parsed.Bad(ExpressionError.EmptyTerm)
        val dot = t.indexOf('.')
        if (dot >= 0 && t.indexOf('.', dot + 1) >= 0) return Parsed.Bad(ExpressionError.MalformedNumber)
        val whole = if (dot < 0) t else t.substring(0, dot)
        val frac = if (dot < 0) "" else t.substring(dot + 1)
        if (whole.isEmpty() && frac.isEmpty()) return Parsed.Bad(ExpressionError.EmptyTerm)
        if (!whole.all { it in '0'..'9' } || !frac.all { it in '0'..'9' }) return Parsed.Bad(ExpressionError.MalformedNumber)
        if (frac.length > 2) return Parsed.Bad(ExpressionError.TooManyDecimals)
        val wholeTrim = whole.trimStart('0')
        if (wholeTrim.length > 11) return Parsed.Bad(ExpressionError.AmountTooLarge)
        val rupees = if (wholeTrim.isEmpty()) 0L else wholeTrim.toLong()
        val paise = if (frac.isEmpty()) 0L else frac.padEnd(2, '0').toLong()
        val minor =
            try {
                Math.addExact(Math.multiplyExact(rupees, 100L), paise)
            } catch (_: ArithmeticException) {
                return Parsed.Bad(ExpressionError.AmountTooLarge)
            }
        if (minor > Money.MAX_ENTRY.minor) return Parsed.Bad(ExpressionError.AmountTooLarge)
        return Parsed.Value(minor)
    }
}

/** Result of pressing one keypad key. */
sealed interface KeypadResult {
    data class Updated(val expression: String) : KeypadResult

    data class Rejected(val expression: String, val reason: ExpressionError) : KeypadResult
}

/** The + page keypad state machine: `1-9 0 00 . + − = ⌫` (S-AD-2). */
object Keypad {
    fun press(
        expression: String,
        key: String,
    ): KeypadResult {
        fun reject(r: ExpressionError) = KeypadResult.Rejected(expression, r)

        fun isOpKey(k: String) = k == "+" || k == "-" || k == "−"
        val endsWithOp = expression.isNotEmpty() && (expression.last() == '+' || expression.last() == '-')
        val lastTerm = expression.split('+', '-').last()
        return when {
            key == "del" -> KeypadResult.Updated(expression.dropLast(1))
            key == "=" ->
                when (val r = ExpressionEvaluator.evaluate(expression)) {
                    is ExpressionResult.Ok -> KeypadResult.Updated(minorToPlain(r.amount.minor))
                    is ExpressionResult.Error ->
                        if (r.error == ExpressionError.Empty) KeypadResult.Updated("") else reject(r.error)
                }
            isOpKey(key) ->
                when {
                    expression.isEmpty() -> reject(ExpressionError.LeadingOperator)
                    endsWithOp -> reject(ExpressionError.DoubledOperator)
                    else -> KeypadResult.Updated(expression + (if (key == "+") "+" else "-"))
                }
            key == "." ->
                when {
                    lastTerm.contains('.') -> reject(ExpressionError.MalformedNumber)
                    else -> accept(expression + ".")
                }
            key.all { it in '0'..'9' } -> {
                val dot = lastTerm.indexOf('.')
                if (dot >= 0 && lastTerm.length - dot - 1 + key.length > 2) return reject(ExpressionError.TooManyDecimals)
                accept(expression + key)
            }
            else -> reject(ExpressionError.MalformedNumber)
        }
    }

    // A candidate is accepted unless evaluating it would exceed the cap (C-02).
    private fun accept(candidate: String): KeypadResult {
        val r = ExpressionEvaluator.evaluate(candidate)
        return if (r is ExpressionResult.Error && r.error == ExpressionError.AmountTooLarge) {
            KeypadResult.Rejected(candidate.dropLast(1), ExpressionError.AmountTooLarge)
        } else {
            KeypadResult.Updated(candidate)
        }
    }

    /** Whole rupees without a trailing ".00", paise as ".5"/".05" style: 12050 -> "120.5". */
    fun minorToPlain(minor: Long): String {
        val rupees = minor / 100
        val paise = (minor % 100).toInt()
        return when {
            paise == 0 -> rupees.toString()
            paise % 10 == 0 -> "$rupees.${paise / 10}"
            else -> "$rupees.${paise.toString().padStart(2, '0')}"
        }
    }

    /**
     * Display form (S-AD-3, P7 §0.2.3): whole-rupee digits in Indian grouping and spaced operators, e.g. "1,25,000.5 + 2,000 − 5".
     * Digits after a decimal point are left as typed, like the comp's `renderAmt`.
     */
    fun display(expression: String): String {
        if (expression.isEmpty()) return "0"
        val grouped = DIGITS.replace(expression) { m ->
            if (m.range.first > 0 && expression[m.range.first - 1] == '.') m.value else indianGrouping(m.value)
        }
        return grouped.replace("-", " − ").replace("+", " + ")
    }

    /** "125000" -> "1,25,000": the last three digits, then pairs (lakh / crore grouping, S-G-1). */
    private fun indianGrouping(digits: String): String {
        if (digits.length <= 3) return digits
        val head = digits.dropLast(3)
        val pairs = head.reversed().chunked(2).joinToString(",").reversed()
        return "$pairs,${digits.takeLast(3)}"
    }

    private val DIGITS = Regex("\\d+")
}

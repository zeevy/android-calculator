package com.calculator.core.math

import java.math.BigDecimal

/**
 * Keypad input rules shared by the app, the home-screen widget and the
 * floating calculator, so all three build the same expression from the
 * same key presses and give the same answer.
 *
 * Pure Kotlin and stateless: each function takes the current expression
 * text and returns the new one.
 *
 * Rules (match common physical and iOS-style calculators):
 *  - Consecutive operators collapse: typing `1 + + ×` ends up as `1×`.
 *  - Leading `+`, `×`, `÷`, `^` are ignored; leading `-` is allowed (negation).
 *  - Only one decimal point per number segment.
 *  - A leading `.` is auto-prefixed with `0`, so `.5` reads as `0.5`.
 *  - A lone leading `0` is replaced by the next digit.
 *  - After `=`, a digit starts a fresh expression; an operator, `%`, `!`
 *    or `^2` chains on the result.
 *  - On `=`, open parentheses are closed and a trailing operator is
 *    completed with the number before it (`1 + =` is `1 + 1`).
 */
object ExpressionEditor {
    /** Characters the keypad treats as binary arithmetic operators. */
    val ArithmeticOperators: Set<Char> = setOf('+', '-', '×', '÷', '*', '/', '^')

    /**
     * Expression after typing [symbol] (a digit, `.`, an operator, a
     * parenthesis or a function name such as `sin(`).
     *
     * @param afterEquals True when [expression] is a result just produced
     *   by `=`, so a digit starts over instead of appending.
     */
    fun append(
        expression: String,
        symbol: String,
        afterEquals: Boolean = false,
    ): String = if (afterEquals) appendAfterEquals(expression, symbol) else appendDuringEdit(expression, symbol)

    /**
     * The equation to evaluate when `=` is pressed, and the `op + operand`
     * a further `=` should repeat (empty when there is nothing to repeat,
     * null when the expression is only an operator).
     */
    fun completeForEquals(expression: String): Pair<String, String?> {
        // The trailing operator is completed before the brackets are
        // closed, so `(5+` is `(5+5)` and not the broken `(5+)`.
        if (expression.isNotEmpty() && expression.last() in ArithmeticOperators) {
            // `1+=` resolves as `1+1`, `10-3×=` as `10-3×3`; a further `=`
            // repeats the completed `+1`, `×3`.
            val precedingNumber = PrecedingNumberRegex.find(expression)?.groupValues?.getOrNull(1)
            return if (precedingNumber != null) {
                closeParentheses(expression + precedingNumber) to (expression.last() + precedingNumber)
            } else {
                // Just an operator (e.g. `-`); let the evaluator surface the error.
                closeParentheses(expression) to null
            }
        }
        // `(1+2` evaluates as `(1+2)` and `((5+1` as `((5+1))`. The empty
        // repeat token arms nothing for the next `=` but still marks "just
        // evaluated", so a digit starts a fresh expression.
        return closeParentheses(expression) to ""
    }

    /**
     * Toggle the sign of the rightmost number.
     *
     * Empty input or a trailing operator / `(` gets a `-` for the next
     * digit; a trailing `)` or `!` is left alone because the operand is
     * not a single number. A trailing `%` stays where it is and the number
     * before it flips (`50%` becomes `-50%`), and `5.` counts as the
     * number 5.
     */
    @Suppress("ReturnCount")
    fun flipSign(expression: String): String {
        if (expression.isEmpty()) return "-"
        val percents = expression.takeLastWhile { it == '%' }
        if (percents.isNotEmpty()) {
            val operand = expression.dropLast(percents.length)
            // A `%` with no number before it has nothing to flip.
            if (operand.isEmpty() || operand.last() in ArithmeticOperators || operand.last() == '(') return expression
            return flipSign(operand) + percents
        }
        val last = expression.last()
        if (last in ArithmeticOperators || last == '(') return expression + "-"
        if (last == ')' || last == '!') return expression
        val match = TrailingNumberRegex.find(expression) ?: return expression
        val numStart = match.range.first
        // A `-` right before the number is unary (and so removable) when it
        // starts the input or follows an operator or `(`.
        val minusPos = numStart - 1
        if (minusPos >= 0 && expression[minusPos] == '-') {
            val priorPos = minusPos - 1
            if (priorPos < 0 || expression[priorPos] in "+-×÷*/^(") {
                return expression.removeRange(minusPos, minusPos + 1)
            }
        }
        return expression.substring(0, numStart) + "-" + expression.substring(numStart)
    }

    /** Appends the `)` for every unbalanced `(`. */
    fun closeParentheses(expression: String): String {
        val opens = expression.count { it == '(' }
        val closes = expression.count { it == ')' }
        return if (opens > closes) expression + ")".repeat(opens - closes) else expression
    }

    /**
     * A result as the display, the tape, history and the next keypress use
     * it: `4.0` as `4`. When the plain text is longer than
     * [MAX_PLAIN_LENGTH] and E notation is shorter, it is in E notation
     * (`2^100` is `1.26765060023E30`, not 31 digits). Every digit is kept
     * either way, and the engine reads both forms back.
     */
    fun resultText(value: BigDecimal): String {
        val stripped = value.stripTrailingZeros()
        val plain = stripped.toPlainString()
        if (plain.length <= MAX_PLAIN_LENGTH) return plain
        val scientific = stripped.toString().replace("E+", "E")
        return if (scientific.length < plain.length) scientific else plain
    }

    /** Longest result shown in plain digits before E notation is tried. */
    private const val MAX_PLAIN_LENGTH = 15

    private fun appendAfterEquals(
        expr: String,
        symbol: String,
    ): String {
        val isOperator = symbol.length == 1 && symbol[0] in ArithmeticOperators
        // `%`, `!` and `^2` act on the result, so they chain too.
        val actsOnResult = symbol.first() in "%!^"
        val startsFunction = symbol.length > 1 && symbol.last() == '('
        return when {
            isOperator || actsOnResult -> expr + symbol
            startsFunction -> symbol
            symbol == "." -> "0."
            else -> symbol
        }
    }

    private fun appendDuringEdit(
        expr: String,
        symbol: String,
    ): String {
        val isOperator = symbol.length == 1 && symbol[0] in ArithmeticOperators
        return when {
            // Replace the trailing operator instead of stacking another.
            isOperator && expr.isNotEmpty() && expr.last() in ArithmeticOperators -> expr.dropLast(1) + symbol
            // Drop a stray leading `+`, `×`, `÷`, `^` (but allow leading `-` for negation).
            isOperator && expr.isEmpty() && symbol != "-" -> expr
            symbol == "." -> appendDecimal(expr)
            symbol.length > 1 && PastedNumberRegex.matches(symbol) -> appendNumber(expr, symbol)
            symbol.length == 1 && symbol[0].isDigit() && currentNumberIsLoneZero(expr) -> expr.dropLast(1) + symbol
            else -> expr + symbol
        }
    }

    /**
     * A whole number pasted or recalled from the tape. It follows the same
     * rules as typed digits: it replaces the number being typed (a lone `0`
     * or `2.5`), follows a closing `)`, `%` or `!` as a product, and a
     * negative one after an operator is wrapped in brackets (`5+(-3)`).
     */
    private fun appendNumber(
        expr: String,
        number: String,
    ): String {
        val last = expr.lastOrNull()
        return when {
            last == null || last == '(' -> expr + number
            last in ArithmeticOperators ->
                if (number.startsWith('-')) "$expr($number)" else expr + number
            last == ')' || last == '%' || last == '!' -> "$expr×" + if (number.startsWith('-')) "($number)" else number
            else -> {
                // The number being typed (digits, `.`, `E`) is replaced.
                val start = expr.indexOfLast { it in ArithmeticOperators || it == '(' || it == ')' || it == '%' || it == '!' } + 1
                val prefix = expr.substring(0, start)
                val endsWithOperator = prefix.isNotEmpty() && prefix.last() in ArithmeticOperators
                if (number.startsWith('-') && endsWithOperator) "$prefix($number)" else prefix + number
            }
        }
    }

    private fun appendDecimal(expr: String): String {
        if (currentNumberHasDot(expr)) return expr
        val needsZeroPrefix = expr.isEmpty() || expr.last() in ArithmeticOperators || expr.last() == '('
        return if (needsZeroPrefix) "${expr}0." else "$expr."
    }

    /** True if the number being typed already has a `.`. */
    private fun currentNumberHasDot(expr: String): Boolean {
        for (i in expr.length - 1 downTo 0) {
            val c = expr[i]
            if (c in ArithmeticOperators || c == '(' || c == ')') return false
            if (c == '.') return true
        }
        return false
    }

    /** True if the number being typed is exactly `0`. */
    private fun currentNumberIsLoneZero(expr: String): Boolean {
        if (expr.isEmpty() || expr.last() != '0') return false
        val prev = expr.getOrNull(expr.length - 2) ?: return true
        return prev in ArithmeticOperators || prev == '('
    }

    /** A multi-character number such as `5.5`, `-3` or `1.26E30`, as pasted or recalled. */
    private val PastedNumberRegex = Regex("-?\\d+(?:\\.\\d+)?(?:E-?\\d+)?")

    /** The number right before a trailing operator, for `1 + =` completion. */
    private val PrecedingNumberRegex = Regex("(\\d+(?:\\.\\d+)?(?:E-?\\d+)?)[+\\-×÷*/^]$")

    /** The trailing number of the expression, for [flipSign]. */
    private val TrailingNumberRegex = Regex("(\\d+(?:\\.\\d*)?(?:E-?\\d+)?|\\.\\d+)$")
}

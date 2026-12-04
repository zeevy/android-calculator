package com.calculator.core.math

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.util.ArrayDeque

/**
 * Evaluates arithmetic expression strings to a [BigDecimal] result.
 *
 * The implementation uses the **Shunting-Yard** algorithm to convert
 * tokens to Reverse Polish Notation (RPN) in a single pass, then folds
 * the RPN with a value stack. This is O(n) in expression length and
 * does not require building an explicit AST - appropriate for the
 * simple grammar in this app.
 *
 * Precision is controlled by [mathContext]; the default,
 * [MathContext.DECIMAL64], gives ~16 digits of precision which is
 * comfortably more than the display can render. Calculator code that
 * needs different precision (e.g. financial calculators rounding to
 * 2 dp) should construct its own [Evaluator] instance.
 *
 * Transcendental functions (`sin`, `log`, …) operate on bounded [Double]
 * under the hood (BigDecimal has no native trig/log) and are rounded
 * back to [mathContext] precision before being pushed on the value stack.
 *
 * Thread-safety: each call to [evaluate] is self-contained, so the
 * same instance may be shared across threads.
 *
 * @property mathContext Precision and rounding mode used for arithmetic.
 * @property angleMode Interpretation of trig function inputs/outputs.
 */
class Evaluator(
    private val mathContext: MathContext = MathContext.DECIMAL64,
    private val angleMode: AngleMode = AngleMode.Radian,
) {
    private val tokenizer = Tokenizer()

    // Applied after Double-backed ops (roots, trig, logs). A Double holds
    // about 15 good digits, so keep that many whatever the precision
    // setting: the final result is rounded to the setting anyway, and
    // fewer digits here made √2×√2 come out as 1.99999999998 at 12.
    private val transcendentalContext = MathContext(DOUBLE_DIGITS, mathContext.roundingMode)

    /**
     * Evaluate the given expression.
     *
     * Returns an [EvaluationResult] - never throws for user-input errors.
     * Catastrophic bugs in the engine itself (e.g. stack underflow) will
     * still surface as unchecked exceptions because those indicate a
     * defect, not a user mistake.
     */
    fun evaluate(expression: String): EvaluationResult {
        if (expression.isBlank()) return EvaluationResult.Error.Syntax("empty expression")

        val tokens =
            try {
                tokenizer.tokenize(expression)
            } catch (e: TokenizationException) {
                return EvaluationResult.Error.UnknownToken(e.message ?: "unknown token")
            }

        val rpn =
            try {
                toReversePolishNotation(tokens)
            } catch (e: IllegalStateException) {
                return EvaluationResult.Error.Syntax(e.message ?: "malformed expression")
            }

        return try {
            EvaluationResult.Success(computeRpn(rpn))
        } catch (e: DomainException) {
            EvaluationResult.Error.Domain(e.kind, e.function, e.message.orEmpty())
        } catch (_: DivisionByZeroException) {
            EvaluationResult.Error.DivisionByZero
        } catch (e: ArithmeticException) {
            EvaluationResult.Error.Syntax(e.message ?: "arithmetic error")
        } catch (e: IllegalStateException) {
            EvaluationResult.Error.Syntax(e.message ?: "malformed expression")
        }
    }

    /**
     * Convert infix tokens to postfix (RPN) using Shunting-Yard.
     *
     * The algorithm:
     *  - Numbers go straight to the output queue.
     *  - Function tokens are pushed onto the operator stack, and pop to
     *    the output queue when their `)` is consumed.
     *  - Operators pop from the operator stack while the top has higher
     *    precedence (or equal precedence for left-associative ops).
     *  - `(` is pushed unconditionally.
     *  - `)` pops operators until the matching `(`; if a function token
     *    sits below the `(`, it pops too so it lands next to its argument.
     */
    private fun toReversePolishNotation(tokens: List<Token>): List<Token> {
        val output = mutableListOf<Token>()
        val operators = ArrayDeque<Token>()

        for (token in tokens) {
            when (token) {
                is Token.Number -> output += token

                is Token.Function -> operators.push(token)

                // Prefix: nothing is popped, it waits for its operand.
                Token.Negate -> operators.push(token)

                is Token.Op -> {
                    while (operators.isNotEmpty()) {
                        val top = operators.peek()
                        if (!shouldPopForOperator(top, token.operator)) break
                        output += operators.pop()
                    }
                    operators.push(token)
                }

                Token.Factorial, Token.Percent -> {
                    // Postfix: emit straight to output. It binds tighter
                    // than any infix op, so it operates on whatever
                    // operand was just emitted - whether that was a
                    // single number or the result of a parenthesised
                    // sub-expression that already collapsed via `)`.
                    output += token
                }

                Token.LeftParen -> operators.push(token)

                Token.RightParen -> {
                    var matched = false
                    while (operators.isNotEmpty()) {
                        val top = operators.pop()
                        if (top == Token.LeftParen) {
                            matched = true
                            break
                        }
                        output += top
                    }
                    check(matched) { "mismatched parentheses: ')' without matching '('" }
                    // A function token immediately under the matched `(` is
                    // its applicator; pop it now so it appears in RPN right
                    // after its argument.
                    if (operators.peek() is Token.Function) output += operators.pop()
                }
            }
        }

        // Any leftover operators are flushed; encountering an unclosed `(` here is an error.
        while (operators.isNotEmpty()) {
            val top = operators.pop()
            check(top != Token.LeftParen) { "mismatched parentheses: '(' without matching ')'" }
            output += top
        }

        return output
    }

    /**
     * Should the top-of-stack operator be popped before pushing [incoming]?
     * Functions always pop first (they bind tighter than any binary op).
     * A unary minus pops before every operator except `^`, so `-2^2` is
     * `-(2^2)` while `-2×3` and `10÷-(2+3)` negate only their own operand.
     */
    private fun shouldPopForOperator(top: Token, incoming: Operator): Boolean =
        when (top) {
            is Token.Function -> true
            Token.Negate -> incoming != Operator.Power
            is Token.Op ->
                top.operator.precedence > incoming.precedence ||
                    (top.operator.precedence == incoming.precedence && !incoming.rightAssociative)
            else -> false
        }

    /**
     * Fold an RPN token list to a final [BigDecimal].
     *
     * @throws IllegalStateException when the expression is malformed
     *   (e.g. operator with no operands).
     * @throws ArithmeticException on division by zero - caller wraps this
     *   into [EvaluationResult.Error.DivisionByZero].
     * @throws DomainException when a function receives an out-of-domain
     *   argument (e.g. `log(-1)`, `sqrt(-1)`).
     */
    private fun computeRpn(rpn: List<Token>): BigDecimal {
        val stack = ArrayDeque<Operand>()
        for (token in rpn) {
            when (token) {
                is Token.Number -> stack.push(Operand(token.value, exact = token.exact))
                is Token.Op -> {
                    check(stack.size >= 2) { "operator '${token.operator.symbol}' missing operands" }
                    val right = stack.pop()
                    val left = stack.pop()
                    stack.push(apply(token.operator, left, right))
                }
                is Token.Function -> {
                    check(stack.isNotEmpty()) { "function '${token.func.keyword}' missing argument" }
                    stack.push(Operand(applyFunction(token.func, stack.pop().value), exact = false))
                }
                Token.Factorial -> {
                    check(stack.isNotEmpty()) { "'!' missing operand" }
                    stack.push(Operand(factorial(stack.pop().value), exact = false))
                }
                Token.Percent -> {
                    check(stack.isNotEmpty()) { "'%' missing operand" }
                    val operand = stack.pop()
                    stack.push(operand.copy(value = operand.value.movePointLeft(2), fromPercent = true))
                }
                Token.Negate -> {
                    check(stack.isNotEmpty()) { "'-' missing operand" }
                    val operand = stack.pop()
                    stack.push(operand.copy(value = operand.value.negate()))
                }
                Token.LeftParen, Token.RightParen ->
                    error("parenthesis leaked into RPN output: $token")
            }
        }
        check(stack.size == 1) { "expression did not reduce to a single value" }
        val result = stack.pop()
        // An exact result keeps every digit (see [apply]). One built from a
        // constant, a function, a power or a rounded quotient only has
        // [mathContext] good digits, so the tail is cut here.
        return if (result.exact) result.value else result.value.round(mathContext)
    }

    /** Apply a binary [op], carrying the percent and exactness rules. */
    private fun apply(
        op: Operator,
        left: Operand,
        right: Operand,
    ): Operand {
        val value = apply(op, left.value, rightValue(op, left, right))
        val exact =
            left.exact &&
                right.exact &&
                when (op) {
                    Operator.Add, Operator.Subtract, Operator.Multiply -> true
                    Operator.Divide -> value.multiply(right.value).compareTo(left.value) == 0
                    Operator.Power -> false
                }
        return Operand(value, exact = exact)
    }

    /**
     * The right operand as [op] should see it. After `+` or `-` a percent is
     * a share of the left side, the way phone calculators work:
     * `200-10%` is `200 - 20`. Every other operator takes the plain value.
     */
    private fun rightValue(
        op: Operator,
        left: Operand,
        right: Operand,
    ): BigDecimal =
        if (right.fromPercent && (op == Operator.Add || op == Operator.Subtract)) {
            left.value.multiply(right.value)
        } else {
            right.value
        }

    private fun apply(
        op: Operator,
        left: BigDecimal,
        right: BigDecimal,
    ): BigDecimal =
        when (op) {
            // Add / subtract / multiply on terminating-decimal operands are
            // *always exact* and always terminate, so we deliberately do NOT
            // pass [mathContext] here - rounding would silently turn
            // 33333333333333333333 + 33333333333333333333 into
            // 66666666666666670000 (16 sig figs + trailing zeros) when the
            // true answer 66666666666666666666 fits in a BigDecimal just
            // fine. The display layer ellipsizes if the result is too long
            // to render in two lines, which is the right place to draw a
            // visual cap. The engine's job is to be correct.
            Operator.Add -> left.add(right)
            Operator.Subtract -> left.subtract(right)
            Operator.Multiply -> left.multiply(right)
            Operator.Divide -> {
                // Division is the one operator where bounded precision is
                // mandatory: BigDecimal.divide with a non-terminating
                // quotient (e.g. 1 / 3) throws ArithmeticException unless a
                // MathContext is supplied.
                //
                // Explicit zero-divisor check: BigDecimal throws
                // "Division by zero" for `x/0 where x != 0` and
                // "Division undefined" for `0/0`. A typed exception covers
                // both without matching exception messages.
                if (right.signum() == 0) throw DivisionByZeroException()
                // A quotient that terminates is kept whole, like + - ×.
                // Only a repeating one (1÷3) is cut to [mathContext].
                try {
                    left.divide(right)
                } catch (_: ArithmeticException) {
                    left.divide(right, mathContext)
                }
            }
            Operator.Power -> powerOf(left, right)
        }

    /**
     * `x^y`. A whole [exp] of reasonable size is done in [BigDecimal], so
     * `10^23` is exact and `10^-400` keeps its tiny value instead of
     * underflowing a Double. Other exponents (`8^(1/3)`) go through Double
     * and are rounded back to [mathContext].
     */
    private fun powerOf(base: BigDecimal, exp: BigDecimal): BigDecimal {
        if (base.signum() == 0 && exp.signum() < 0) throw DivisionByZeroException()
        val whole = exp.stripTrailingZeros()
        if (whole.scale() <= 0 && whole.abs() <= MAX_WHOLE_EXPONENT) {
            return try {
                base.pow(whole.toInt(), mathContext)
            } catch (_: ArithmeticException) {
                // The decimal exponent no longer fits the BigDecimal scale.
                throw DomainException(DomainKind.PowerOverflow, "power overflow: $base^$exp")
            }
        }
        val raw = Math.pow(base.toDouble(), exp.toDouble())
        if (raw.isNaN()) throw DomainException(DomainKind.InvalidPower, "invalid power: $base^$exp")
        if (raw.isInfinite()) throw DomainException(DomainKind.PowerOverflow, "power overflow: $base^$exp")
        return BigDecimal(raw).round(mathContext)
    }

    /**
     * `ln`, `log` or `sqrt` of a positive [arg] that a Double cannot hold
     * (above 1.8e308 or below 4.9e-324), or null when the plain Double path
     * is fine. The value is split as `m * 10^e` with `m` in [1, 10), so the
     * Double only ever sees `m`.
     */
    private fun hugeArgument(func: FunctionId, arg: BigDecimal): BigDecimal? {
        if (arg.signum() <= 0 || func !in setOf(FunctionId.Ln, FunctionId.Log, FunctionId.Sqrt)) return null
        val raw = arg.toDouble()
        if (raw.isFinite() && raw > MIN_SAFE_DOUBLE) return null
        val exponent = arg.precision() - arg.scale() - 1
        val mantissa = arg.movePointLeft(exponent).toDouble()
        val out =
            when (func) {
                FunctionId.Ln -> Math.log(mantissa) + exponent * Math.log(10.0)
                FunctionId.Log -> Math.log10(mantissa) + exponent
                else -> {
                    // sqrt(m * 10^e): make e even first.
                    val odd = Math.floorMod(exponent, 2)
                    val root = BigDecimal(Math.sqrt(mantissa * if (odd == 1) 10.0 else 1.0)).round(transcendentalContext)
                    return root.scaleByPowerOfTen((exponent - odd) / 2)
                }
            }
        return BigDecimal(out).round(transcendentalContext)
    }

    private fun applyFunction(func: FunctionId, arg: BigDecimal): BigDecimal {
        hugeArgument(func, arg)?.let { return it }
        val raw = arg.toDouble()
        val out =
            when (func) {
                FunctionId.Sin -> Math.sin(toRadians(raw))
                FunctionId.Cos -> Math.cos(toRadians(raw))
                FunctionId.Tan -> {
                    // At odd multiples of pi/2 the true tan is infinite, but
                    // pi/2 is not exact in Double, so Math.tan returns a huge
                    // finite number. Detect the pole from cos instead. The
                    // limit is the rounding error of the argument, so a value
                    // like tan(1.57079632679), which is a real 1.05e12, still
                    // works.
                    val radians = toRadians(raw)
                    // The rounding error of a large angle grows with its size,
                    // so cos(990 deg) is 1.1e-15 and not 0. Scale the limit.
                    val limit = maxOf(TAN_ASYMPTOTE_EPSILON, TRIG_NOISE_FACTOR * kotlin.math.abs(radians))
                    if (kotlin.math.abs(Math.cos(radians)) < limit) {
                        throw DomainException(DomainKind.Function, "tan($arg) is undefined", FunctionId.Tan)
                    }
                    Math.tan(radians)
                }
                FunctionId.Asin -> fromRadians(Math.asin(raw))
                FunctionId.Acos -> fromRadians(Math.acos(raw))
                FunctionId.Atan -> fromRadians(Math.atan(raw))
                FunctionId.Log -> Math.log10(raw)
                FunctionId.Ln -> Math.log(raw)
                FunctionId.Sqrt -> Math.sqrt(raw)
                FunctionId.Cbrt -> Math.cbrt(raw)
            }
        if (out.isNaN()) throw DomainException(DomainKind.Function, "${func.keyword}($arg) is undefined", func)
        if (out.isInfinite()) throw DomainException(DomainKind.Function, "${func.keyword}($arg) is infinite", func)
        // Trig results that are only argument rounding noise are zero:
        // sin(pi) is 1.22e-16 in Double. The noise is about 1e-16 times the
        // argument, so only a result far below that is snapped. A small
        // result of a small argument (sin(1e-20)) and every other function
        // (sqrt(1e-25)) is kept. Then round to [transcendentalContext]
        // so sin(30 deg) = 0.49999999999999994 becomes 0.5.
        val isTrig = func == FunctionId.Sin || func == FunctionId.Cos || func == FunctionId.Tan
        val noise = TRIG_NOISE_FACTOR * kotlin.math.abs(toRadians(raw))
        val cleaned = if (isTrig && kotlin.math.abs(out) < noise) 0.0 else out
        return BigDecimal(cleaned).round(transcendentalContext)
    }

    private fun toRadians(value: Double): Double =
        if (angleMode == AngleMode.Degree) Math.toRadians(value) else value

    private fun fromRadians(value: Double): Double =
        if (angleMode == AngleMode.Degree) Math.toDegrees(value) else value

    /**
     * `n!` for non-negative integers, computed in BigInteger so we don't
     * lose precision for large factorials (`170! ≈ 7.26e306` would
     * overflow `Double`).
     *
     * Domain rejections:
     *  - Negative: undefined for real numbers.
     *  - Non-integer: undefined (`0.5!` is the gamma function, out of
     *    scope for this calculator).
     *  - n > [FACTORIAL_CAP]: arbitrary cap to avoid the user accidentally
     *    asking for `10000!` and pinning a thread for several seconds.
     *    1000! is already a 2,568-digit number - well past anything the
     *    display can render.
     */
    private fun factorial(value: BigDecimal): BigDecimal {
        if (value.signum() < 0) throw DomainException(DomainKind.FactorialOfNegative, "factorial of negative: $value")
        // stripTrailingZeros collapses 5.0 -> 5 so it counts as integer.
        if (value.stripTrailingZeros().scale() > 0) {
            throw DomainException(DomainKind.FactorialOfNonInteger, "factorial of non-integer: $value")
        }
        val n = value.toBigInteger()
        if (n > FACTORIAL_CAP) throw DomainException(DomainKind.FactorialTooLarge, "factorial too large: $value")
        var result = BigInteger.ONE
        // BigInteger.TWO is API 33+; valueOf works on every JVM target.
        var i = BigInteger.valueOf(2)
        while (i <= n) {
            result = result.multiply(i)
            i = i.add(BigInteger.ONE)
        }
        return BigDecimal(result).round(mathContext)
    }

    companion object {
        private val FACTORIAL_CAP = BigInteger.valueOf(1000)

        /** Good significant digits in a Double result. */
        private const val DOUBLE_DIGITS = 15

        /** Relative size of the Double rounding noise in a trig result. */
        private const val TRIG_NOISE_FACTOR = 1e-15

        /** Smallest argument that is still safe to pass to a Double function. */
        private const val MIN_SAFE_DOUBLE = 1e-300

        /** Whole exponents up to this size are raised in BigDecimal. */
        private val MAX_WHOLE_EXPONENT = BigDecimal(999_999)

        // The cosine of the double nearest pi/2 is 6.1e-17, and of the
        // nearer odd multiples about 1e-16 to 3e-16. Anything below this
        // limit is the pole, anything above is a real, large tan.
        private const val TAN_ASYMPTOTE_EPSILON = 1e-15
    }
}

/**
 * A value on the RPN stack.
 *
 * @property fromPercent true when the value came straight from a postfix `%`,
 *   so `+` and `-` can read it as a share of their left side.
 * @property exact false once the value holds rounded digits.
 */
private data class Operand(
    val value: BigDecimal,
    val fromPercent: Boolean = false,
    val exact: Boolean = true,
)

/** Signals an out-of-domain argument (e.g. `log(-1)`), with the broken rule. */
private class DomainException(
    val kind: DomainKind,
    message: String,
    val function: FunctionId? = null,
) : RuntimeException(message)

/** Signals a division by zero, caught by type rather than by message. */
private class DivisionByZeroException : ArithmeticException("Division by zero")

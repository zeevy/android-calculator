package com.calculator.core.math

import java.math.MathContext
import java.math.RoundingMode

/** Outcome of pressing `=`, produced by [evaluateEquals]. */
sealed interface EqualsOutcome {
    /** The equation that was evaluated, after completing it for `=` or replaying the repeat token. */
    val equation: String

    /**
     * The equation evaluated.
     *
     * @property resultText Canonical result text, ready to become the next expression.
     * @property repeatToken Trailing `op + operand` to re-apply when `=` is pressed again, or null.
     */
    data class Success(
        override val equation: String,
        val resultText: String,
        val repeatToken: String?,
    ) : EqualsOutcome

    /** The equation failed; [error] says why. */
    data class Failure(
        override val equation: String,
        val error: EvaluationResult.Error,
    ) : EqualsOutcome
}

/**
 * The steps every calculator surface runs on `=`: replay the repeat token
 * or complete the expression (close brackets, finish a trailing operator),
 * evaluate it, and turn the value into canonical text.
 *
 * The caller must not pass a blank [expression].
 *
 * @param pendingRepeat The repeat token set by the previous `=`, or null.
 * @param precision Significant digits for arithmetic.
 */
fun evaluateEquals(
    expression: String,
    pendingRepeat: String?,
    precision: Int,
    angleMode: AngleMode = AngleMode.Radian,
): EqualsOutcome {
    val (equation, repeatToken) =
        if (pendingRepeat != null) {
            (expression + pendingRepeat) to pendingRepeat
        } else {
            ExpressionEditor.completeForEquals(expression)
        }
    val evaluator = Evaluator(MathContext(precision, RoundingMode.HALF_EVEN), angleMode)
    return when (val result = evaluator.evaluate(equation)) {
        is EvaluationResult.Success ->
            EqualsOutcome.Success(equation, ExpressionEditor.resultText(result.value), repeatToken)
        is EvaluationResult.Error -> EqualsOutcome.Failure(equation, result)
    }
}

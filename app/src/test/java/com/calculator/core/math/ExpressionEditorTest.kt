package com.calculator.core.math

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.math.MathContext

/** Keypad input rules shared by the app, the widget and the floating calculator. */
class ExpressionEditorTest {
    private fun type(vararg keys: String): String = keys.fold("") { expr, key -> ExpressionEditor.append(expr, key) }

    @Test
    fun `consecutive operators collapse to the last one`() {
        assertEquals("1×", type("1", "+", "+", "×"))
    }

    @Test
    fun `a leading operator other than minus is ignored`() {
        assertEquals("5", type("+", "×", "5"))
        assertEquals("-5", type("-", "5"))
    }

    @Test
    fun `one decimal point per number, with a zero prefix`() {
        assertEquals("1.5", type("1", ".", "5", "."))
        assertEquals("0.5", type(".", "5"))
        assertEquals("2+0.1", type("2", "+", ".", "1"))
    }

    @Test
    fun `a lone leading zero is replaced`() {
        assertEquals("7", type("0", "7"))
        assertEquals("3+7", type("3", "+", "0", "7"))
        assertEquals("10", type("1", "0"))
    }

    @Test
    fun `after equals a digit starts over and an operator chains`() {
        assertEquals("9", ExpressionEditor.append("14", "9", afterEquals = true))
        assertEquals("14+", ExpressionEditor.append("14", "+", afterEquals = true))
        assertEquals("0.", ExpressionEditor.append("14", ".", afterEquals = true))
        assertEquals("100%", ExpressionEditor.append("100", "%", afterEquals = true))
        assertEquals("5!", ExpressionEditor.append("5", "!", afterEquals = true))
        assertEquals("3^2", ExpressionEditor.append("3", "^2", afterEquals = true))
    }

    @Test
    fun `flipSign toggles the trailing number`() {
        assertEquals("-", ExpressionEditor.flipSign(""))
        assertEquals("5+-3", ExpressionEditor.flipSign("5+3"))
        assertEquals("5+3", ExpressionEditor.flipSign("5+-3"))
        assertEquals("10+-", ExpressionEditor.flipSign("10+"))
        assertEquals("(2)", ExpressionEditor.flipSign("(2)"))
    }

    @Test
    fun `equals closes parentheses and completes a trailing operator`() {
        assertEquals("(1+2)" to "", ExpressionEditor.completeForEquals("(1+2"))
        assertEquals("1+1" to "+1", ExpressionEditor.completeForEquals("1+"))
        assertEquals("-" to null, ExpressionEditor.completeForEquals("-"))
    }

    @Test
    fun `operator precedence holds through the shared evaluator`() {
        val (equation, _) = ExpressionEditor.completeForEquals(type("2", "+", "3", "×", "4"))
        val result = Evaluator().evaluate(equation) as EvaluationResult.Success
        assertEquals("14", ExpressionEditor.resultText(result.value))
    }

    // Long results use E notation, and the engine reads it back (issue 120).
    @Test
    fun `a very large or very small result is in E notation`() {
        val engine = Evaluator(MathContext(12))
        val big = engine.evaluate("2^100") as EvaluationResult.Success
        assertEquals("1.26765060023E30", ExpressionEditor.resultText(big.value))
        val small = engine.evaluate("1÷3^50") as EvaluationResult.Success
        assertEquals("1.3929555691E-24", ExpressionEditor.resultText(small.value))
    }

    @Test
    fun `a result that fits stays in plain digits`() {
        assertEquals("123456789012345", ExpressionEditor.resultText(BigDecimal("123456789012345")))
        assertEquals("0.001", ExpressionEditor.resultText(BigDecimal("0.0010")))
        // E notation would be longer here, so the exact digits stay.
        assertEquals("66666666666666666666", ExpressionEditor.resultText(BigDecimal("66666666666666666666")))
    }

    @Test
    fun `an E notation result chains and flips sign`() {
        val chained = Evaluator().evaluate(ExpressionEditor.append("1.5E30", "×", afterEquals = true) + "2")
        assertEquals(0, (chained as EvaluationResult.Success).value.compareTo(BigDecimal("3E30")))
        assertEquals("-1.5E-24", ExpressionEditor.flipSign("1.5E-24"))
        assertEquals("1.5E-24", ExpressionEditor.flipSign("-1.5E-24"))
        assertEquals("1E5+1E5" to "+1E5", ExpressionEditor.completeForEquals("1E5+"))
    }

    // Issue 122: ± after a trailing point or %, and = on an open bracket
    // that ends in an operator.
    @Test
    fun `sign flips a number with a trailing point or percent`() {
        assertEquals("-5.", ExpressionEditor.flipSign("5."))
        assertEquals("2×-5.", ExpressionEditor.flipSign("2×5."))
        assertEquals("-50%", ExpressionEditor.flipSign("50%"))
        assertEquals("50%", ExpressionEditor.flipSign("-50%"))
        assertEquals("10+-5%", ExpressionEditor.flipSign("10+5%"))
        assertEquals("5+%", ExpressionEditor.flipSign("5+%"))
    }

    @Test
    fun `equals completes the operator before closing brackets`() {
        assertEquals("(5+5)" to "+5", ExpressionEditor.completeForEquals("(5+"))
        assertEquals("2×(3+3)" to "+3", ExpressionEditor.completeForEquals("2×(3+"))
        val result = Evaluator().evaluate(ExpressionEditor.completeForEquals("2×(3+").first)
        assertEquals(0, (result as EvaluationResult.Success).value.compareTo(BigDecimal("12")))
    }

    @Test
    fun `a pasted number follows the typing rules`() {
        assertEquals("5.5", type("0", "5.5"))
        assertEquals("1.5", type("2", ".", "5", "1.5"))
        assertEquals("5+(-3)", type("5", "+", "-3"))
        assertEquals("5+2.5", type("5", "+", "2.5"))
        assertEquals("-3", type("-3"))
        assertEquals("(-3", type("(", "-3"))
        assertEquals("(2+1)×4.5", type("(", "2", "+", "1", ")", "4.5"))
        assertEquals("5-(-3)", type("5", "-", "-3"))
    }
}

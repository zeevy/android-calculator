package com.calculator.core.math

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class EqualsEvaluationTest {
    @Test
    fun `completes open brackets and evaluates`() {
        val outcome = evaluateEquals("2×(3+4", pendingRepeat = null, precision = 12)
        assertEquals(EqualsOutcome.Success("2×(3+4)", "14", ""), outcome)
    }

    @Test
    fun `a trailing operator repeats the left side and gives a repeat token`() {
        val outcome = evaluateEquals("5+", pendingRepeat = null, precision = 12) as EqualsOutcome.Success
        assertEquals("10", outcome.resultText)
        assertEquals("+5", outcome.repeatToken)
    }

    @Test
    fun `a pending repeat token is replayed on the shown result`() {
        val outcome = evaluateEquals("10", pendingRepeat = "+5", precision = 12)
        assertEquals(EqualsOutcome.Success("10+5", "15", "+5"), outcome)
    }

    @Test
    fun `division by zero is a failure that keeps the equation`() {
        val outcome = evaluateEquals("5÷0", pendingRepeat = null, precision = 12)
        assertEquals(EqualsOutcome.Failure("5÷0", EvaluationResult.Error.DivisionByZero), outcome)
    }

    @Test
    fun `angle mode is honoured`() {
        val outcome = evaluateEquals("sin(90)", pendingRepeat = null, precision = 12, angleMode = AngleMode.Degree)
        assertEquals("1", (outcome as EqualsOutcome.Success).resultText)
    }
}

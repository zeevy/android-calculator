package com.calculator.core.math

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.math.BigDecimal
import java.math.MathContext

/**
 * Unit tests for [Evaluator].
 *
 * These tests cover the contract callers actually rely on: precedence,
 * parentheses, decimals, unary minus and the typed error variants.
 *
 * Conventions:
 *  - Each test name reads as a sentence describing the property under test.
 *  - Parameterized cases use [CsvSource] so adding a new case is a one-line change.
 *  - Comparisons use [BigDecimal.compareTo] (`==` would fail on scale differences
 *    such as `1` vs `1.00`).
 */
class EvaluatorTest {
    private val evaluator = Evaluator()

    @DisplayName("arithmetic precedence and parentheses")
    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource(
        "'1+2',           3",
        "'2+3×4',         14",
        "'(2+3)×4',       20",
        "'10-4÷2',        8",
        "'10÷4',          2.5",
        "'-5+3',          -2",
        "'2×(3+(4-1))',   12",
        "'1.5+2.25',      3.75",
        "'100÷3',         33.33333333333333", // truncated to DECIMAL64 precision
    )
    fun evaluatesArithmeticCorrectly(
        expression: String,
        expected: String,
    ) {
        val result = evaluator.evaluate(expression)
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        val actual = (result as EvaluationResult.Success).value
        // Compare via BigDecimal.compareTo to ignore scale differences.
        assertEquals(0, actual.compareTo(BigDecimal(expected)), "expected $expected but got $actual")
    }

    @Test
    fun reportsDivisionByZero() {
        val result = evaluator.evaluate("5÷0")
        assertInstanceOf(EvaluationResult.Error.DivisionByZero::class.java, result)
    }

    @Test
    fun reportsMismatchedParenthesesAsSyntaxError() {
        val result = evaluator.evaluate("(1+2")
        assertInstanceOf(EvaluationResult.Error.Syntax::class.java, result)
    }

    @Test
    fun reportsDanglingOperatorAsSyntaxError() {
        val result = evaluator.evaluate("1+")
        assertInstanceOf(EvaluationResult.Error.Syntax::class.java, result)
    }

    @Test
    fun reportsEmptyExpressionAsSyntaxError() {
        val result = evaluator.evaluate("")
        assertInstanceOf(EvaluationResult.Error.Syntax::class.java, result)
    }

    @Test
    fun reportsUnknownCharacterAsUnknownToken() {
        val result = evaluator.evaluate("2@3")
        assertInstanceOf(EvaluationResult.Error.UnknownToken::class.java, result)
    }

    @Test
    fun whitespaceIsIgnored() {
        val result = evaluator.evaluate("  1  +  2  ")
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        assertEquals(0, (result as EvaluationResult.Success).value.compareTo(BigDecimal("3")))
    }

    @Test
    fun bothAsciiAndTypographicOperatorsAreAccepted() {
        // `*` `/` from a keyboard and `×` `÷` from the on-screen keypad must
        // produce identical results.
        val asciiResult = evaluator.evaluate("6*2/3")
        val typographicResult = evaluator.evaluate("6×2÷3")
        assertEquals(
            (asciiResult as EvaluationResult.Success).value.compareTo(
                (typographicResult as EvaluationResult.Success).value,
            ),
            0,
        )
    }

    @Test
    fun veryLargeProductsAreExactWithinDecimal64() {
        // 99999999 × 99999999 = 9999999800000001 - fits within DECIMAL64's
        // 16-digit precision and must be exact, no rounding.
        val result = evaluator.evaluate("99999999×99999999")
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        assertEquals(
            0,
            (result as EvaluationResult.Success).value.compareTo(BigDecimal("9999999800000001")),
        )
    }

    @Test
    fun verySmallProductsPreserveSignificantDigits() {
        // 1e-7 × 1e-7 = 1e-14 - within DECIMAL64's representable range.
        val result = evaluator.evaluate("0.0000001×0.0000001")
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        assertEquals(
            0,
            (result as EvaluationResult.Success).value.compareTo(BigDecimal("1E-14")),
        )
    }

    @Test
    fun chainedDivisionFollowsLeftToRightAssociativity() {
        // 24÷4÷2 should evaluate left-to-right (24÷4)÷2 = 3, not 24÷(4÷2) = 12.
        val result = evaluator.evaluate("24÷4÷2")
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        assertEquals(0, (result as EvaluationResult.Success).value.compareTo(BigDecimal("3")))
    }

    @Test
    fun negativeResultsAreRepresented() {
        val result = evaluator.evaluate("2-10")
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        assertEquals(0, (result as EvaluationResult.Success).value.compareTo(BigDecimal("-8")))
    }

    @Test
    fun zeroIsAcceptedAsAnOperand() {
        val result = evaluator.evaluate("0+0")
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        assertEquals(0, (result as EvaluationResult.Success).value.compareTo(BigDecimal.ZERO))
    }

    @Test
    fun zeroTimesAnythingIsZeroNotDivisionByZero() {
        // Make sure `0×5` doesn't accidentally hit the division-by-zero path.
        val result = evaluator.evaluate("0×5")
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        assertEquals(0, (result as EvaluationResult.Success).value.compareTo(BigDecimal.ZERO))
    }

    @Test
    fun multipleDecimalPointsInOneNumberAreRejected() {
        val result = evaluator.evaluate("1.2.3")
        assertInstanceOf(EvaluationResult.Error.UnknownToken::class.java, result)
    }

    // ----- Unary minus inline -----

    @Test
    fun unaryMinusBeforeParensNegatesTheGroup() {
        val result = evaluator.evaluate("-(2+3)")
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        assertEquals(0, (result as EvaluationResult.Success).value.compareTo(BigDecimal("-5")))
    }

    @Test
    fun unaryMinusAfterBinaryOperatorWorks() {
        val result = evaluator.evaluate("2*-3")
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        assertEquals(0, (result as EvaluationResult.Success).value.compareTo(BigDecimal("-6")))
    }

    @Test
    fun unaryMinusAfterAddOperatorWorks() {
        val result = evaluator.evaluate("5+-2")
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        assertEquals(0, (result as EvaluationResult.Success).value.compareTo(BigDecimal("3")))
    }

    @Test
    fun doubleUnaryMinusCancelsOut() {
        val result = evaluator.evaluate("--5")
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        assertEquals(0, (result as EvaluationResult.Success).value.compareTo(BigDecimal("5")))
    }

    @Test
    fun unaryMinusBeforeParensWithChain() {
        val result = evaluator.evaluate("10+-(2+3)")
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        assertEquals(0, (result as EvaluationResult.Success).value.compareTo(BigDecimal("5")))
    }

    // A unary minus before a bracket, function or constant binds to that
    // operand only, also after ÷ and ^ (issue 111).
    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource(
        delimiter = '|',
        value = [
            "10÷-(2+3)|-2",
            "2^-(1+1)|0.25",
            "8÷-2^2|-2",
            "12÷-3!|-2",
            "-(2+3)×4|-20",
            "2×-(3)×4|-24",
            "-2^2|-4",
            "-5!|-120",
            "---5|-5",
        ],
    )
    fun unaryMinusBindsToItsOwnOperand(
        expression: String,
        expected: String,
    ) {
        val result = evaluator.evaluate(expression)
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        val actual = (result as EvaluationResult.Success).value
        assertEquals(0, actual.compareTo(BigDecimal(expected)), "expected $expected but got $actual")
    }

    @Test
    fun unaryMinusBeforePiAfterDivide() {
        val result = evaluator.evaluate("8÷-π") as EvaluationResult.Success
        assertEquals(-2.546479089470, result.value.toDouble(), 1e-12)
    }

    @Test
    fun unaryMinusBeforeAFunctionAfterDivide() {
        val degrees = Evaluator(angleMode = AngleMode.Degree)
        val result = degrees.evaluate("5÷-sin(30)") as EvaluationResult.Success
        assertEquals(0, result.value.compareTo(BigDecimal("-10")))
    }

    @Test
    fun factorialRightAfterUnaryMinusIsRejected() {
        assertInstanceOf(EvaluationResult.Error.UnknownToken::class.java, evaluator.evaluate("-!"))
    }

    // ----- Percentage -----

    @Test
    fun standalonePercentDividesByHundred() {
        val result = evaluator.evaluate("5%")
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        assertEquals(0, (result as EvaluationResult.Success).value.compareTo(BigDecimal("0.05")))
    }

    // Percent applies to its own operand only; after + or - it is a share
    // of the left side (issue 112).
    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource(
        delimiter = '|',
        value = [
            "100+10%|110",
            "200-10%|180",
            "10÷5%|200",
            "8÷50%|16",
            "100×(1-10%)|90",
            "100+-10%|90",
            "-5%|-0.05",
            "50%+50%|0.75",
        ],
    )
    fun percentAppliesToItsOwnOperand(
        expression: String,
        expected: String,
    ) {
        val result = evaluator.evaluate(expression)
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        val actual = (result as EvaluationResult.Success).value
        assertEquals(0, actual.compareTo(BigDecimal(expected)), "expected $expected but got $actual")
    }

    @Test
    fun percentAfterPowerIsASquareRoot() {
        val result = evaluator.evaluate("2^50%") as EvaluationResult.Success
        assertEquals(1.414213562373, result.value.toDouble(), 1e-12)
    }

    @Test
    fun percentWithNoOperandIsRejected() {
        assertInstanceOf(EvaluationResult.Error.UnknownToken::class.java, evaluator.evaluate("5+%"))
    }

    @Test
    fun percentAfterMultiplyMatchesIosBehaviour() {
        // `100×10%` = `100 × 10÷100` = 10. Same answer as iOS calculator
        // since `÷100` and `×0.10` are equivalent for the `× %` case.
        val result = evaluator.evaluate("100×10%")
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        assertEquals(0, (result as EvaluationResult.Success).value.compareTo(BigDecimal("10")))
    }

    @Test
    fun percentInsideParensDividesTheGroup() {
        val result = evaluator.evaluate("(2+3)%")
        assertInstanceOf(EvaluationResult.Success::class.java, result)
        assertEquals(0, (result as EvaluationResult.Success).value.compareTo(BigDecimal("0.05")))
    }

    // ----- Constants and rounding (issue 113) -----

    private val twelveDigits = Evaluator(MathContext(12))

    private fun plain(
        engine: Evaluator,
        expression: String,
    ): String = (engine.evaluate(expression) as EvaluationResult.Success).value.toPlainString()

    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource(
        delimiter = '|',
        value = [
            "π|3.14159265359",
            "e|2.71828182846",
            "π×2|6.28318530718",
            "π+1|4.14159265359",
            "-π|-3.14159265359",
        ],
    )
    fun constantsAreRoundedToThePrecision(
        expression: String,
        expected: String,
    ) {
        assertEquals(expected, plain(twelveDigits, expression))
    }

    @Test
    fun piHasItsRealDigitsAtSixteen() {
        assertEquals("3.141592653589793", plain(Evaluator(MathContext(16)), "π"))
    }

    @Test
    fun exactSumsKeepEveryDigit() {
        assertEquals(
            "66666666666666666666",
            plain(twelveDigits, "33333333333333333333+33333333333333333333"),
        )
        assertEquals("12345678901234.5", plain(twelveDigits, "24691357802469÷2"))
    }

    // ----- Function results keep a Double's digits (issue 114) -----

    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource(
        delimiter = '|',
        value = [
            "sqrt(2)×sqrt(2)|2",
            "sqrt(2)^2|2",
            "cbrt(3)^3|3",
            "ln(e)|1",
            "log(1000)|3",
        ],
    )
    fun functionResultsRoundTrip(
        expression: String,
        expected: String,
    ) {
        assertEquals(expected, BigDecimal(plain(twelveDigits, expression)).stripTrailingZeros().toPlainString())
    }

    @Test
    fun sineAtSixDigitsKeepsSix() {
        assertEquals("0.841471", plain(Evaluator(MathContext(6)), "sin(1)"))
    }

    @Test
    fun `ln log and sqrt work above the Double range`() {
        val ln = (evaluator.evaluate("ln(200!)") as EvaluationResult.Success).value.toDouble()
        assertEquals(863.2319, ln, 1e-3)
        val log = (evaluator.evaluate("log(200!)") as EvaluationResult.Success).value.toDouble()
        assertEquals(374.9, log, 0.1)
        val root = (evaluator.evaluate("sqrt(10^400)") as EvaluationResult.Success).value
        assertEquals(0, BigDecimal("1E200").compareTo(root))
        val oddRoot = (evaluator.evaluate("sqrt(10^401)") as EvaluationResult.Success).value.toDouble()
        assertEquals(Math.sqrt(10.0) * 1e200, oddRoot / 1e0, 1e186)
    }

    @Test
    fun `a whole power stays in BigDecimal`() {
        assertEquals(0, BigDecimal("1E-400").compareTo((evaluator.evaluate("10^-400") as EvaluationResult.Success).value))
        assertEquals(0, BigDecimal("1E23").compareTo((evaluator.evaluate("10^23") as EvaluationResult.Success).value))
        assertEquals(0, BigDecimal("1E23").compareTo((Evaluator(MathContext(16)).evaluate("10^23") as EvaluationResult.Success).value))
    }

    @Test
    fun `zero to a negative power is a division by zero`() {
        assertInstanceOf(EvaluationResult.Error.DivisionByZero::class.java, evaluator.evaluate("0^-1"))
    }

    @Test
    fun `a huge whole power is an overflow and returns quickly`() {
        assertInstanceOf(EvaluationResult.Error.Domain::class.java, evaluator.evaluate("10^99999999999"))
        assertInstanceOf(EvaluationResult.Success::class.java, evaluator.evaluate("10^999999"))
        assertInstanceOf(EvaluationResult.Error.Domain::class.java, evaluator.evaluate("10^1000000"))
    }

    @Test
    fun `small results of non trig functions are not snapped to zero`() {
        val root = (evaluator.evaluate("sqrt(1E-25)") as EvaluationResult.Success).value.toDouble()
        assertEquals(3.1622776601683795E-13, root, 1e-26)
        val sine = (evaluator.evaluate("sin(1E-20)") as EvaluationResult.Success).value.toDouble()
        assertEquals(1e-20, sine, 1e-30)
    }

    @Test
    fun `tan is only undefined at the pole`() {
        val value = (evaluator.evaluate("tan(1.57079632679)") as EvaluationResult.Success).value.toDouble()
        assertTrue(value > 1.0e11)
        assertInstanceOf(EvaluationResult.Error.Domain::class.java, evaluator.evaluate("tan(π÷2)"))
        assertInstanceOf(
            EvaluationResult.Error.Domain::class.java,
            Evaluator(angleMode = AngleMode.Degree).evaluate("tan(90)"),
        )
    }
}

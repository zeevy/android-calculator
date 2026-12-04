package com.calculator.core.math

import java.math.BigDecimal

/**
 * Converts a raw expression string into a flat list of [Token]s.
 *
 * The tokenizer is intentionally permissive:
 *  - Whitespace is ignored.
 *  - Both ASCII `*` `/` and the typographic `×` `÷` are accepted for multiplication and division.
 *  - A leading `-` (or one immediately after an operator or open paren) is
 *    folded into a following plain numeric literal. Any other unary minus
 *    becomes [Token.Negate].
 *
 * Anything it cannot classify produces a [TokenizationException] - the
 * evaluator wraps this into a typed [EvaluationResult.Error] for callers.
 *
 * The tokenizer is **pure Kotlin** with no Android dependencies, so it
 * runs in plain JVM unit tests without Robolectric.
 */
class Tokenizer {
    /**
     * Tokenize [expression] into [Token]s.
     *
     * @throws TokenizationException when an unexpected character is encountered
     *   or a number literal is malformed (e.g. contains two decimal points).
     */
    fun tokenize(expression: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var index = 0

        while (index < expression.length) {
            val c = expression[index]
            when {
                c.isWhitespace() -> index++

                c.isDigit() || c == '.' -> {
                    val (literal, consumed) = readNumber(expression, index)
                    tokens += Token.Number(BigDecimal(literal))
                    index += consumed
                }

                c == 'π' || c == 'Π' -> {
                    tokens += Token.Number(PI, exact = false)
                    index++
                }

                c.isLetter() -> {
                    val (keyword, consumed) = readIdentifier(expression, index)
                    tokens +=
                        when {
                            keyword == "e" -> Token.Number(E, exact = false)
                            keyword == "pi" -> Token.Number(PI, exact = false)
                            else ->
                                FunctionId.fromKeyword(keyword)?.let(Token::Function)
                                    ?: throw TokenizationException(
                                        "Unknown identifier '$keyword' at index $index",
                                    )
                        }
                    index += consumed
                }

                c == '-' && isUnaryMinusContext(tokens) -> {
                    val nextIdx = index + 1
                    val nextChar = expression.getOrNull(nextIdx)
                    if (nextChar != null && (nextChar.isDigit() || nextChar == '.')) {
                        val (literal, consumed) = readNumber(expression, nextIdx)
                        // `!` and `^` bind tighter than unary minus:
                        // `-5!` is `-(5!)` and `-2^2` is `-(2^2)`. So the
                        // sign is not folded into the literal there.
                        val tail = expression.getOrNull(nextIdx + consumed)
                        if (tail == '!' || tail == '^') {
                            tokens += Token.Negate
                            index++
                        } else {
                            // Common case: fold the sign into the literal.
                            tokens += Token.Number(BigDecimal("-$literal"))
                            index += consumed + 1
                        }
                    } else {
                        // Before `(`, a function, a constant or another `-`.
                        // A real prefix operator, not `-1 ×`: that rewrite
                        // made `10÷-(2+3)` read as `(10÷-1)×5`.
                        tokens += Token.Negate
                        index++
                    }
                }

                c == '(' -> {
                    tokens += Token.LeftParen
                    index++
                }

                c == ')' -> {
                    tokens += Token.RightParen
                    index++
                }

                c == '%' || c == '!' -> {
                    // Postfix percent and factorial only make sense after
                    // an operand-producing token (number, `)`, π/e, another
                    // postfix). Anything else is a tokenization error.
                    if (!endsWithOperand(tokens)) {
                        throw TokenizationException("'$c' at index $index has no operand")
                    }
                    tokens += if (c == '%') Token.Percent else Token.Factorial
                    index++
                }

                else -> {
                    val op =
                        Operator.fromSymbol(c)
                            ?: throw TokenizationException("Unexpected character '$c' at index $index")
                    tokens += Token.Op(op)
                    index++
                }
            }
        }

        return tokens
    }

    /**
     * Read a numeric literal starting at [start].
     *
     * @return the literal text and how many characters were consumed.
     * @throws TokenizationException if the literal contains more than one decimal point.
     */
    private fun readNumber(
        source: String,
        start: Int,
    ): Pair<String, Int> {
        var end = start
        var dotSeen = false
        while (end < source.length) {
            val c = source[end]
            when {
                c.isDigit() -> end++
                c == '.' -> {
                    if (dotSeen) {
                        throw TokenizationException("Malformed number at index $start: two decimal points")
                    }
                    dotSeen = true
                    end++
                }
                else -> break
            }
        }
        val mantissa = source.substring(start, end)
        if (mantissa.isEmpty() || mantissa == ".") {
            throw TokenizationException("Malformed number at index $start: '$mantissa'")
        }
        // An exponent such as `E30` or `E-24`, as results are written when
        // they are very large or very small. Upper case only: a lower-case
        // `e` is the constant.
        if (source.getOrNull(end) == 'E') {
            val digitsAt = if (source.getOrNull(end + 1) == '-') end + 2 else end + 1
            var expEnd = digitsAt
            while (expEnd < source.length && source[expEnd].isDigit()) expEnd++
            if (expEnd > digitsAt) end = expEnd
        }
        return source.substring(start, end) to (end - start)
    }

    /**
     * A `-` is unary when nothing precedes it that could be its left operand:
     * the start of input, an operator, an open parenthesis, a function or
     * another unary minus.
     */
    private fun isUnaryMinusContext(soFar: List<Token>): Boolean =
        when (soFar.lastOrNull()) {
            null, is Token.Op, Token.LeftParen, is Token.Function, Token.Negate -> true
            else -> false
        }

    /** True when the last token can be the operand of a postfix `%` or `!`. */
    private fun endsWithOperand(soFar: List<Token>): Boolean =
        when (soFar.lastOrNull()) {
            null, is Token.Op, Token.LeftParen, is Token.Function, Token.Negate -> false
            else -> true
        }

    /**
     * Read a lower-case keyword (function name or constant) starting at [start].
     *
     * Identifiers are restricted to ASCII letters; the tokenizer treats
     * non-letter characters as a hard stop so `sin30` lexes as `sin` plus
     * the number `30`.
     */
    private fun readIdentifier(
        source: String,
        start: Int,
    ): Pair<String, Int> {
        var end = start
        while (end < source.length && source[end].isLetter()) {
            end++
        }
        return source.substring(start, end).lowercase() to (end - start)
    }
}

// 35 correct digits, more than any precision setting. BigDecimal(Math.PI)
// would carry the binary Double, which is wrong after the 16th digit.
private val PI = BigDecimal("3.14159265358979323846264338327950288")
private val E = BigDecimal("2.71828182845904523536028747135266250")

/** Thrown when the input cannot be tokenized. */
class TokenizationException(
    message: String,
) : IllegalArgumentException(message)

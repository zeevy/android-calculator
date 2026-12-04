package com.calculator.feature.math.percent

import com.calculator.R
import com.calculator.core.common.format.NumberFormatter
import com.calculator.core.common.input.InputResult
import com.calculator.core.common.input.readNumber
import com.calculator.core.common.input.valueOr
import com.calculator.core.domain.math.PercentCalculator
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.log10

/** Label ids of the first and second field for a percentage [mode]. */
internal fun percentLabels(mode: PercentMode): Pair<Int, Int> =
    when (mode) {
        PercentMode.PercentOf -> R.string.percent_label_percent to R.string.percent_label_value
        PercentMode.WhatPercent -> R.string.percent_label_part to R.string.percent_label_whole
        PercentMode.Change -> R.string.percent_label_from to R.string.percent_label_to
    }

/**
 * Reads the two percentage fields as typed and computes the answer for
 * [mode], or says which field is wrong.
 */
internal fun percentInput(
    mode: PercentMode,
    a: String,
    b: String,
    locale: Locale = Locale.getDefault(),
): InputResult<Double> {
    val (labelA, labelB) = percentLabels(mode)
    val x = readNumber(a, labelA, locale).valueOr { return it }
    val y = readNumber(b, labelB, locale).valueOr { return it }
    // WhatPercent divides by the whole and Change by the starting value, so
    // that field can't be 0. A null result means it was 0.
    val (result, baseLabel) =
        when (mode) {
            PercentMode.PercentOf -> PercentCalculator.percentOf(x, y) to labelB
            PercentMode.WhatPercent -> (if (y == 0.0) null else PercentCalculator.whatPercent(x, y)) to labelB
            PercentMode.Change -> (if (x == 0.0) null else PercentCalculator.percentChange(x, y)) to labelA
        }
    return when {
        result == null -> InputResult.Invalid(baseLabel, R.string.input_error_zero)
        result.isFinite() -> InputResult.Ok(result)
        else -> InputResult.Invalid(baseLabel, R.string.input_error_too_large)
    }
}

/**
 * Text of the answer for [mode]: a plain number, a percent, or a signed
 * percent change. Two decimals, but a tiny answer keeps enough decimals
 * to show its first digits, so it is never shown as 0. A change that is
 * exactly 0 has no sign, and a negative one never reads "-0".
 */
internal fun percentResultText(
    mode: PercentMode,
    result: Double,
    locale: Locale = Locale.getDefault(),
): String {
    val digits = percentDecimals(result)
    val number = NumberFormatter.format(abs(result), locale, minFractionDigits = 0, maxFractionDigits = digits)
    return when (mode) {
        PercentMode.PercentOf -> NumberFormatter.format(result, locale, minFractionDigits = 0, maxFractionDigits = digits)
        PercentMode.WhatPercent -> "${NumberFormatter.format(result, locale, minFractionDigits = 0, maxFractionDigits = digits)} %"
        PercentMode.Change -> {
            val isZero = NumberFormatter.format(0.0, locale) == number
            val sign = if (isZero) {
                ""
            } else if (result < 0) {
                "-"
            } else {
                "+"
            }
            "$sign$number %"
        }
    }
}

/** Decimals to show for [value]: 2, or more so a small value keeps 3 digits. */
private fun percentDecimals(value: Double): Int {
    val magnitude = abs(value)
    if (magnitude == 0.0 || magnitude >= SMALL_RESULT_LIMIT) return DEFAULT_DECIMALS
    return (ceil(-log10(magnitude)).toInt() + EXTRA_DIGITS).coerceAtMost(MAX_DECIMALS)
}

private const val SMALL_RESULT_LIMIT = 0.01
private const val DEFAULT_DECIMALS = 2
private const val EXTRA_DIGITS = 2
private const val MAX_DECIMALS = 12

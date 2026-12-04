package com.calculator.core.domain.converter

/**
 * Linear-affine unit conversion.
 *
 * For any two units in the same category we go via the canonical:
 *
 *     canonical = from.value * from.factor + from.offset
 *     result    = (canonical - to.offset) / to.factor
 *
 * Operates in `Double` because all our coefficients fit comfortably in
 * 15 digits of precision and conversions are one-shot (no repeated
 * operations that would compound error like in a calculator REPL).
 * Display formatting at the UI boundary rounds to the user's chosen
 * significant figures.
 */
object Converter {
    fun convert(value: Double, from: ConverterUnit, to: ConverterUnit): Double {
        if (from === to) return value
        val canonical = value * from.toCanonicalFactor + from.toCanonicalOffset
        var shifted = canonical - to.toCanonicalOffset
        // Taking an offset away can leave only rounding noise: 32 °F is
        // 273.15000000000003 K, so 32 °F to °C gave 5.7e-14 and not 0.
        if (kotlin.math.abs(shifted) <= kotlin.math.abs(canonical) * OFFSET_NOISE) shifted = 0.0
        return shifted / to.toCanonicalFactor
    }

    // Far above Double noise (about 1e-16 of the value) and far below any
    // real difference: 1e-12 of 273 K is 3e-10 K.
    private const val OFFSET_NOISE = 1e-12
}

package com.calculator.core.domain.math

/**
 * Bidirectional conversion between binary, octal, decimal, and
 * hexadecimal representations of a non-negative integer.
 *
 * The value is a `Long` that holds the 64 bits of an unsigned number, so
 * the whole range 0 to 18446744073709551615 (`FFFFFFFFFFFFFFFF`) works.
 * Values above `Long.MAX_VALUE` are negative as a `Long`, but [format]
 * and [parse] always treat the bits as unsigned.
 *
 * Parsing is permissive about case (hex `a` and `A` both work), accepts
 * the usual prefix of the base (`0x`, `0b`, `0o`) and ignores underscores
 * so users can group long binary strings as `1010_1100` without breaking
 * the parse. Empty / whitespace-only strings return null - that's a
 * "field is mid-edit" signal at the UI layer, not an error.
 */
object BaseConverter {
    /** Parse a value at the given [radix]; null if [text] is not valid or needs more than 64 bits. */
    fun parse(text: String, radix: Int): Long? {
        val digits = digitsOf(text, radix)
        if (digits.isEmpty()) return null
        return digits.toULongOrNull(radix)?.toLong()
    }

    /** The digits of [text] without group marks and without the 0b, 0o or 0x prefix of [radix]. */
    fun digitsOf(text: String, radix: Int): String {
        val cleaned = text.trim().replace("_", "")
        val prefix = PREFIXES[radix]
        return if (prefix != null && cleaned.startsWith(prefix, ignoreCase = true)) cleaned.substring(prefix.length) else cleaned
    }

    /** Format [value], read as an unsigned 64-bit number, in the given [radix], uppercased for hex. */
    fun format(value: Long, radix: Int): String {
        val raw = value.toULong().toString(radix)
        return if (radix == HEX) raw.uppercase() else raw
    }

    private val PREFIXES = mapOf(BIN to "0b", OCT to "0o", HEX to "0x")

    const val BIN = 2
    const val OCT = 8
    const val DEC = 10
    const val HEX = 16
}

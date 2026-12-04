// Holds every navigation destination in one place; the file is deliberately
// not named after a single declaration so future routes can sit alongside.
@file:Suppress("ktlint:standard:filename")

package com.calculator.navigation

import kotlinx.serialization.Serializable

/**
 * Type-safe navigation destinations.
 *
 * Each destination is a `@Serializable` Kotlin type, which Navigation
 * Compose 2.8+ accepts directly via `composable<DestType> { ... }` blocks.
 * Compared to string routes this catches typos at compile time and lets
 * arguments travel as typed properties.
 *
 * To add a tool: a route here, one entry in [Tools], one `composable`
 * line in [CalculatorNavHost], and its strings.
 */
sealed interface ToolRoute

/** The basic calculator; the start destination, always at the bottom of the back stack. */
@Serializable
data object BasicCalculatorRoute : ToolRoute

/** The unit converter. */
@Serializable
data object UnitConverterRoute : ToolRoute

/** The loan and EMI calculator. */
@Serializable
data object LoanRoute : ToolRoute

/** The GST calculator (India only). */
@Serializable
data object GstRoute : ToolRoute

/** The discount calculator. */
@Serializable
data object DiscountRoute : ToolRoute

/** The profit and margin calculator. */
@Serializable
data object ProfitRoute : ToolRoute

/** The tip and bill split calculator. */
@Serializable
data object TipSplitRoute : ToolRoute

/** The SIP, lump sum and CAGR calculator. */
@Serializable
data object InvestmentRoute : ToolRoute

/** The FD, RD and PPF calculator (India only). */
@Serializable
data object DepositRoute : ToolRoute

/** The salary calculator. */
@Serializable
data object SalaryRoute : ToolRoute

/** The percentage calculator. */
@Serializable
data object PercentRoute : ToolRoute

/** The number base converter. */
@Serializable
data object BaseConverterRoute : ToolRoute

/** The running tape (paper roll) view. */
@Serializable
data object TapeRoute : ToolRoute

/** The BMI calculator. */
@Serializable
data object BmiRoute : ToolRoute

/** The age calculator. */
@Serializable
data object AgeRoute : ToolRoute

/** The date difference calculator. */
@Serializable
data object DateDiffRoute : ToolRoute

/** The time zone converter. */
@Serializable
data object TimezoneRoute : ToolRoute

/** The ovulation calculator. It is never saved as a recent tool. */
@Serializable
data object OvulationRoute : ToolRoute

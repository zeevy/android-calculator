package com.calculator.core.widget

/** How many characters of an expression fit on the widget display. */
internal const val WIDGET_DISPLAY_CHARS = 14

/**
 * Text for the widget display line.
 *
 * An [error] is shown as it is. A long expression is cut at the start and
 * marked with an ellipsis, so the end the user is typing stays visible.
 */
internal fun widgetDisplayText(
    expression: String,
    error: String?,
    maxChars: Int = WIDGET_DISPLAY_CHARS,
): String {
    if (error != null) return error
    if (expression.isEmpty()) return "0"
    if (expression.length <= maxChars) return expression
    return "…" + expression.takeLast(maxChars - 1)
}

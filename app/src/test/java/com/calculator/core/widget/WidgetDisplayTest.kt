package com.calculator.core.widget

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class WidgetDisplayTest {
    @Test
    fun `empty expression shows zero`() {
        assertEquals("0", widgetDisplayText("", null))
    }

    @Test
    fun `short expression is shown whole`() {
        assertEquals("12+34", widgetDisplayText("12+34", null))
    }

    @Test
    fun `long expression shows its end with a leading ellipsis`() {
        assertEquals("…567890+55", widgetDisplayText("1234567890+1234567890+55", null, maxChars = 10))
    }

    @Test
    fun `an error replaces the expression`() {
        assertEquals("Can't divide by zero", widgetDisplayText("5÷0", "Can't divide by zero"))
    }
}

package com.calculator.navigation

import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

/** The saved recent-tools list: order, cap, private tools and tools hidden on this device. */
class RecentToolsRegistryTest {
    private val all: (String) -> Boolean = { true }
    private val noGst: (String) -> Boolean = { it != "gst" }

    @Test
    fun `the opened tool moves to the front without a duplicate`() {
        assertEquals(listOf("bmi", "loan", "age"), RecentToolsRegistry.recordedList(listOf("loan", "bmi", "age"), "bmi", all))
    }

    @Test
    fun `at most three shown tools are kept`() {
        assertEquals(
            listOf("tape", "loan", "bmi"),
            RecentToolsRegistry.recordedList(listOf("loan", "bmi", "age"), "tape", all),
        )
    }

    @Test
    fun `the ovulation tool is never saved`() {
        assertEquals(listOf("loan"), RecentToolsRegistry.recordedList(listOf("loan"), "ovulation", all))
    }

    @Test
    fun `an ovulation id saved by an older version is dropped`() {
        assertEquals(listOf("age", "loan"), RecentToolsRegistry.recordedList(listOf("ovulation", "loan"), "age", all))
    }

    @Test
    fun `a tool hidden on this device stays in the saved list`() {
        val saved = RecentToolsRegistry.recordedList(listOf("gst", "loan"), "bmi", noGst)
        assertEquals(listOf("bmi", "gst", "loan"), saved)
    }

    @Test
    fun `a hidden tool does not use one of the three shown slots`() {
        val saved = RecentToolsRegistry.recordedList(listOf("gst", "loan", "age"), "bmi", noGst)
        assertEquals(listOf("bmi", "gst", "loan", "age"), saved)
        assertEquals(listOf("bmi", "loan", "age"), RecentToolsRegistry.visibleRecents(saved, noGst))
    }

    @Test
    fun `display hides the hidden tool but a visible list shows it again`() {
        val saved = listOf("gst", "loan")
        assertEquals(listOf("loan"), RecentToolsRegistry.visibleRecents(saved, noGst))
        assertEquals(listOf("gst", "loan"), RecentToolsRegistry.visibleRecents(saved, all))
    }

    @Test
    fun `the main activity class named for shortcuts exists`() {
        assertDoesNotThrow { Class.forName(RecentToolsRegistry.MAIN_ACTIVITY_CLASS) }
        assertFalse(SHORTCUT_DESTINATION_EXTRA.isBlank())
    }
}

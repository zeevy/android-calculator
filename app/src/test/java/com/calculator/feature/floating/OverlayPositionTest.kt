package com.calculator.feature.floating

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class OverlayPositionTest {
    private fun clamp(x: Int, y: Int, w: Int = 300, h: Int = 500, sw: Int = 1000, sh: Int = 2000) =
        clampToScreen(OverlayPosition(x, y), w, h, sw, sh)

    @Test
    fun `a position inside the screen is unchanged`() {
        assertEquals(OverlayPosition(100, 200), clamp(100, 200))
    }

    @Test
    fun `dragged past the top left is pulled to the corner`() {
        assertEquals(OverlayPosition(0, 0), clamp(-250, -40))
    }

    @Test
    fun `dragged past the bottom right keeps the whole window visible`() {
        assertEquals(OverlayPosition(700, 1500), clamp(900, 1900))
    }

    @Test
    fun `after rotation a window below the new screen height moves up`() {
        // Portrait 1000x2000 to landscape 2000x1000: y was 1400.
        assertEquals(OverlayPosition(100, 500), clamp(100, 1400, sw = 2000, sh = 1000))
    }

    @Test
    fun `a window taller than the screen stays at the top so the header is reachable`() {
        assertEquals(OverlayPosition(100, 0), clamp(100, 300, h = 1200, sh = 1000))
    }
}

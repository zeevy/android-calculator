package com.calculator.feature.floating

/** Top-left corner of the floating window on screen, in pixels. */
data class OverlayPosition(
    val x: Int,
    val y: Int,
)

/**
 * Moves the window back inside the screen.
 *
 * When the window is larger than the screen on one axis (for example the
 * keypad in landscape), its top-left corner stays at 0 so the header, which
 * is the drag handle, remains reachable.
 */
fun clampToScreen(
    position: OverlayPosition,
    windowWidth: Int,
    windowHeight: Int,
    screenWidth: Int,
    screenHeight: Int,
): OverlayPosition =
    OverlayPosition(
        x = position.x.coerceIn(0, maxOf(0, screenWidth - windowWidth)),
        y = position.y.coerceIn(0, maxOf(0, screenHeight - windowHeight)),
    )

package com.calculator.feature.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import com.calculator.core.data.settings.UserSettings
import com.calculator.core.designsystem.theme.CalculatorTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PrecisionRowTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dragSavesOnceOnReleaseAndShowsTheDraggedValueAtOnce() {
        val saved = mutableListOf<Int>()
        // The parent never feeds the saved value back, like a slow DataStore write.
        composeRule.setContent {
            CalculatorTheme { PrecisionRow(precision = 12, onChange = saved::add, accent = Color.Blue) }
        }

        composeRule
            .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .performTouchInput { swipeRight() }

        assertEquals(listOf(UserSettings.PRECISION_RANGE.last), saved)
        composeRule.onNodeWithText(UserSettings.PRECISION_RANGE.last.toString()).assertExists()
    }
}

package com.calculator.core.designsystem.component

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Accessibility of the shared life-calculator components. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LifeCalcComponentsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun numberFieldCarriesItsLabelOnTheEditBox() {
        composeRule.setContent { LifeCalcNumberField(label = "Amount", value = "20", onValueChange = {}, suffix = "kg") }
        // One edit box holds the label, the typed value and the unit.
        composeRule.onNode(hasSetTextAction() and hasText("Amount") and hasText("20") and hasText("kg")).assertExists()
    }

    @Test
    fun segmentsAreRadioButtonsWithTheirState() {
        composeRule.setContent { LifeCalcSegmented(options = listOf("Metric", "Imperial"), selectedIndex = 1, onSelect = {}) }
        val isRadio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        composeRule.onNode(hasText("Imperial") and isRadio, useUnmergedTree = false).assertIsSelected()
    }

    @Test
    fun fieldErrorIsAPoliteLiveRegion() {
        composeRule.setContent {
            LifeCalcNumberField(label = "Amount", value = "x", onValueChange = {}, error = "Enter a number")
        }
        val isPolite = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        composeRule.onNode(hasText("Enter a number") and isPolite).assertExists()
    }

    @Test
    fun dateFieldIsAButton() {
        composeRule.setContent { DateField(date = java.time.LocalDate.of(1990, 1, 15), onDateChange = {}) }
        val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        composeRule.onNode(isButton).assertExists()
    }
}

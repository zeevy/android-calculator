package com.calculator.feature.finance.tipsplit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.calculator.R
import com.calculator.core.common.format.NumberFormatter
import com.calculator.core.common.input.InputResult
import com.calculator.core.designsystem.component.LifeCalcCard
import com.calculator.core.designsystem.component.LifeCalcInvalidText
import com.calculator.core.designsystem.component.LifeCalcNumberField
import com.calculator.core.designsystem.component.LifeCalcOutputRow
import com.calculator.core.designsystem.component.LifeCalcSectionLabel
import com.calculator.core.designsystem.component.LifeCalculatorScaffold
import com.calculator.core.designsystem.component.errorFor

/**
 * Tip + bill-split calculator.
 *
 * Inputs: bill amount, tip percentage (with quick presets), headcount,
 * and a "round up per person" toggle. Outputs the tip amount, the
 * grand total, and each person's share.
 *
 * Defaults render a populated result on entry (₹1,000 bill / 10% tip /
 * 2 people) so the first frame shows the row layout.
 *
 * @param onOpenMenu Opens the app's tools menu.
 */
@Composable
fun TipSplitScreen(onOpenMenu: () -> Unit) {
    // Saveable, so typed values survive the app being killed in the
    // background.
    var bill by rememberSaveable { mutableStateOf("1000") }
    var tipAmount by rememberSaveable { mutableStateOf("100") }
    var people by rememberSaveable { mutableIntStateOf(2) }
    var roundUp by rememberSaveable { mutableStateOf(false) }
    val input = remember(bill, tipAmount, people, roundUp) { tipSplitInput(bill, tipAmount, people, roundUp) }
    val scheme = MaterialTheme.colorScheme

    LifeCalculatorScaffold(
        title = stringResource(R.string.tipsplit_title),
        onOpenMenu = onOpenMenu,
    ) {
        LifeCalcCard {
            LifeCalcSectionLabel(stringResource(R.string.tipsplit_section_inputs))
            LifeCalcNumberField(
                label = stringResource(R.string.tipsplit_bill),
                value = bill,
                onValueChange = { bill = it },
                error = input.errorFor(R.string.tipsplit_bill),
            )
            LifeCalcNumberField(
                label = stringResource(R.string.tipsplit_tip_amount_input),
                value = tipAmount,
                onValueChange = { tipAmount = it },
                error = input.errorFor(R.string.tipsplit_tip_amount_input),
            )
            PeopleStepper(
                people = people,
                onChange = { people = it },
            )
            RoundUpRow(checked = roundUp, onCheckedChange = { roundUp = it })
        }

        LifeCalcCard {
            LifeCalcSectionLabel(stringResource(R.string.tipsplit_section_result))
            when (input) {
                is InputResult.Invalid ->
                    LifeCalcInvalidText(stringResource(R.string.tipsplit_error_invalid))
                is InputResult.Ok -> {
                    val result = input.value
                    LifeCalcOutputRow(
                        label = stringResource(R.string.tipsplit_tip_amount),
                        value = NumberFormatter.money(result.tip),
                    )
                    LifeCalcOutputRow(
                        label = stringResource(R.string.tipsplit_total),
                        value = NumberFormatter.money(result.total),
                    )
                    LifeCalcOutputRow(
                        label = stringResource(R.string.tipsplit_per_person),
                        value = NumberFormatter.money(result.perPerson),
                        accent = true,
                    )
                }
            }
        }
    }
}

/** Headcount stepper: `-`  N people  `+`. */
@Composable
private fun PeopleStepper(people: Int, onChange: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.tipsplit_people),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        StepperButton(
            symbol = "-",
            description = stringResource(R.string.tipsplit_fewer_people),
            enabled = people > 1,
        ) {
            onChange((people - 1).coerceAtLeast(1))
        }
        Spacer(Modifier.size(16.dp))
        Text(
            text = people.toString(),
            style = MaterialTheme.typography.titleLarge,
            color = scheme.primary,
        )
        Spacer(Modifier.size(16.dp))
        StepperButton(
            symbol = "+",
            description = stringResource(R.string.tipsplit_more_people),
            enabled = true,
        ) {
            onChange(people + 1)
        }
    }
}

@Composable
private fun StepperButton(symbol: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val alpha = if (enabled) 1f else DISABLED_ALPHA
    Text(
        text = symbol,
        style = MaterialTheme.typography.titleLarge,
        color = scheme.onSurface.copy(alpha = alpha),
        textAlign = TextAlign.Center,
        modifier =
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.onSurface.copy(alpha = 0.08f * alpha))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description }
                .padding(top = 2.dp),
    )
}

@Composable
private fun RoundUpRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.tipsplit_round_up),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = scheme.onSurface,
                    checkedTrackColor = scheme.primary,
                ),
        )
    }
}

// Visual dim for the disabled stepper button (can't go below 1 person).
private const val DISABLED_ALPHA = 0.3f

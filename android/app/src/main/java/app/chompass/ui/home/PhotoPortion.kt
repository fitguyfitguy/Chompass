package app.chompass.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.chompass.R
import app.chompass.models.FoodSource
import app.chompass.models.ServingUnitOption
import app.chompass.ui.theme.CapsuleShape
import kotlin.math.abs

/** Share of the AI's full portion estimate. */
internal enum class PortionStep(val factor: Double, val symbol: String) {
    HALF(0.5, "½"),
    THREE_QUARTERS(0.75, "¾"),
    FULL(1.0, "1"),
    ONE_AND_A_HALF(1.5, "1½"),
    DOUBLE(2.0, "2"),
}

/** Portion math for reviews whose amount was guessed from a photo. */
internal object PhotoPortion {
    fun appliesTo(source: FoodSource, fromSavedFood: Boolean, portionPreConfirmed: Boolean): Boolean =
        source == FoodSource.SNAP_FOOD && !fromSavedFood && !portionPreConfirmed

    /** Quantity in [unit] for [step] of [referenceGrams], as the serving field shows it. */
    fun quantityText(referenceGrams: Double, step: PortionStep, unit: ServingUnitOption): String =
        ServingUnitOption.formatQuantity(
            referenceGrams * step.factor / unit.gramsPerUnit.takeIf { it > 0 }.orOne(),
        )

    /**
     * The step [servingGrams] stands for, or null when the user set another
     * amount. The tolerance is only what [ServingUnitOption.formatQuantity] rounds away.
     */
    fun selected(referenceGrams: Double, servingGrams: Double, unit: ServingUnitOption): PortionStep? {
        if (referenceGrams <= 0 || servingGrams <= 0) return null
        val perUnit = unit.gramsPerUnit.takeIf { it > 0 }.orOne()
        val rounding = (if (servingGrams / perUnit < 10) 0.005 else 0.05) * perUnit + 1e-6
        return PortionStep.entries
            .minBy { abs(referenceGrams * it.factor - servingGrams) }
            .takeIf { abs(referenceGrams * it.factor - servingGrams) <= rounding }
    }

    /**
     * An ingredient edit changes what the full portion weighs but not how much
     * of it was eaten, so the reference moves with the amount.
     */
    fun referenceAfterIngredientEdit(referenceGrams: Double, gramsBefore: Double, gramsAfter: Double): Double =
        if (gramsBefore <= 0 || gramsAfter <= 0) referenceGrams
        else referenceGrams * gramsAfter / gramsBefore

    private fun Double?.orOne(): Double = this ?: 1.0
}

/** "Photo estimate" label with one-tap portion sizes, shown under the serving card. */
@Composable
internal fun PhotoPortionRow(
    selected: PortionStep?,
    enabled: Boolean,
    onSelect: (PortionStep) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.photo_portion_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 18.dp),
        )
        Row(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PortionStep.entries.forEach { step ->
                val isSelected = step == selected
                val description = stringResource(R.string.photo_portion_cd, step.symbol)
                Surface(
                    shape = CapsuleShape,
                    color = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = (if (isSelected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface).copy(alpha = if (enabled) 1f else 0.38f),
                    modifier = Modifier
                        .weight(1f)
                        .clip(CapsuleShape)
                        .selectable(
                            selected = isSelected,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { onSelect(step) },
                        )
                        .semantics { contentDescription = description },
                ) {
                    Row(
                        Modifier.heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            step.symbol,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier.clearAndSetSemantics {},
                        )
                    }
                }
            }
        }
    }
}

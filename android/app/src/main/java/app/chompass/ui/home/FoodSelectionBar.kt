package app.chompass.ui.home

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.R
import app.chompass.ui.components.energyText

/** Count, total and actions for the foods picked in select mode. */
@Composable
internal fun FoodSelectionBar(
    selection: FoodSelection,
    addingToMeal: Boolean = false,
    onLog: () -> Unit,
    onCombine: () -> Unit,
    onLeave: () -> Unit,
) {
    SheetStickyPrimaryBar(
        primaryLabel = stringResource(
            if (addingToMeal) R.string.progressive_meal_add_to_meal else R.string.action_log,
        ),
        onPrimary = onLog,
        primaryEnabled = selection.canLog,
        secondaryLabel = stringResource(R.string.add_food_select_combine),
        onSecondary = onCombine,
        secondaryEnabled = selection.canCombine,
        header = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.home_selected_count, selection.count) +
                        " · " + energyText(selection.calories),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                )
                TextButton(onClick = onLeave) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

/** First line of the saved list: enters select mode, then says what to do in it. */
@Composable
internal fun FoodSelectHeader(selecting: Boolean, onSelect: () -> Unit) {
    Row(
        // Same height in both states, so the rows do not move under the finger.
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (selecting) stringResource(R.string.add_food_select_hint) else "",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (!selecting) FoodSelectButton(onSelect)
    }
}

@Composable
internal fun FoodSelectButton(onSelect: () -> Unit) {
    TextButton(onClick = onSelect) {
        Icon(Icons.Outlined.Checklist, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.add_food_select), modifier = Modifier.padding(start = 6.dp))
    }
}

/** Trailing mark of a row in select mode. The row itself carries the state for TalkBack. */
@Composable
internal fun FoodSelectMark(selected: Boolean) {
    Icon(
        if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
        contentDescription = null,
        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        modifier = Modifier.size(24.dp),
    )
}

package app.chompass.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.R
import app.chompass.data.SavedRowGroup

/** One line of a saved-food list: a group's head, or one of its variants once expanded. */
internal data class SavedRowLine<T>(val item: T, val group: SavedRowGroup<T>, val isVariant: Boolean)

/** Puts the variants of the groups in [expanded] right under their head. */
internal fun <T> savedRowLines(
    groups: List<SavedRowGroup<T>>,
    expanded: Set<String>,
    keyOf: (T) -> String,
): List<SavedRowLine<T>> = groups.flatMap { group ->
    val head = SavedRowLine(group.head, group, isVariant = false)
    if (keyOf(group.head) !in expanded) {
        listOf(head)
    } else {
        listOf(head) + group.variants.map { SavedRowLine(it, group, isVariant = true) }
    }
}

/** Opens [ChangeMealSheet] for a saved food or recipe. Nothing is logged by the tap. */
@Composable
internal fun ChangeMealButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            Icons.Outlined.Tune,
            contentDescription = stringResource(R.string.cd_change_meal),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** "3 more variants": shows or hides the variants collapsed into this row. */
@Composable
internal fun VariantsToggle(count: Int, expanded: Boolean, onToggle: () -> Unit) {
    if (count == 0) return
    val action = stringResource(if (expanded) R.string.cd_hide_variants else R.string.cd_show_variants)
    Row(
        Modifier
            .clickable(onClickLabel = action, role = Role.Button, onClick = onToggle)
            .minimumInteractiveComponentSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            pluralStringResource(R.plurals.saved_row_more_variants, count, count),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.primary,
        )
        Icon(
            if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
        )
    }
}

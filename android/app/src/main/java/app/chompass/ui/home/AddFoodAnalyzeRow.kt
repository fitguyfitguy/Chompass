package app.chompass.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.chompass.R

/** The row exists only while there is text to send and AI features are on. */
internal fun shouldShowAnalyzeRow(query: String, aiFeaturesEnabled: Boolean): Boolean =
    aiFeaturesEnabled && query.isNotBlank()

/** The query as quoted in the row label: one line, cut so the words after it stay visible. */
internal fun analyzeRowQuery(query: String, maxChars: Int = 40): String {
    val line = query.trim().replace(Regex("\\s+"), " ")
    if (line.length <= maxChars) return line
    // Never cut an emoji in half.
    val end = if (line[maxChars - 1].isHighSurrogate()) maxChars - 1 else maxChars
    return line.take(end).trimEnd() + "…"
}

/**
 * Says in words what Enter and the sparkle icon do: send the typed text to the
 * AI. Renders nothing when [shouldShowAnalyzeRow] is false.
 */
@Composable
internal fun AddFoodAnalyzeRow(
    query: String,
    aiFeaturesEnabled: Boolean,
    onAnalyze: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!shouldShowAnalyzeRow(query, aiFeaturesEnabled)) return
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button) { onAnalyze(query.trim()) }
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            stringResource(R.string.add_food_analyze_query, analyzeRowQuery(query)),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

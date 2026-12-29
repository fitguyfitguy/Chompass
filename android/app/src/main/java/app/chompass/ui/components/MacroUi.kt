package app.chompass.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import app.chompass.ui.theme.MacroKind
import app.chompass.ui.theme.AppSpacing

@Composable
fun MacroChip(
    kind: MacroKind,
    value: Double,
    modifier: Modifier = Modifier,
) {
    val color = kind.color()
    val glyph = stringResource(kind.glyphRes())
    Box(
        modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = AppSpacing.Sm, vertical = 3.dp)
    ) {
        Text(
            "$glyph ${macroGramsText(value)}",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            // Accent-on-12%-tint failed 4.5:1 for every macro; the tinted pill
            // still carries the macro identity.
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
        )
    }
}

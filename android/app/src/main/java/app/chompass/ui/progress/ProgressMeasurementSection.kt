package app.chompass.ui.progress

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.R
import app.chompass.models.BodyMeasurement
import app.chompass.models.UnitFormat
import java.util.Locale

private fun formatMeasurementLength(context: android.content.Context, cm: Double, useMetric: Boolean): String =
    if (useMetric) String.format(Locale.getDefault(), "%.1f %s", cm, context.getString(R.string.unit_cm))
    else String.format(Locale.getDefault(), "%.1f %s", UnitFormat.cmToInches(cm), context.getString(R.string.unit_in))

private fun formatMeasurementChange(context: android.content.Context, deltaCm: Double, useMetric: Boolean): String =
    if (useMetric) "${UnitFormat.signedDelta(deltaCm)} ${context.getString(R.string.unit_cm)}"
    else "${UnitFormat.signedDelta(UnitFormat.cmToInches(deltaCm))} ${context.getString(R.string.unit_in)}"

/**
 * One Progress-tab plot card for a single measurement site: header (site name +
 * latest value), Current / Net-change stat badges, and a compact trend chart
 * over the selected time range. Renders nothing when the range holds no data
 * for the site — an enabled site only ever appears with its chart.
 */
@Composable
internal fun MeasurementPlotCard(
    site: BodyMeasurement.Site,
    entries: List<BodyMeasurement>,
    useMetric: Boolean,
    chartsImmediate: Boolean = false,
    /** Day-type/untracked marker lane inputs (UI-UX §10). */
    dayTypeByDay: Map<String, String> = emptyMap(),
    untrackedDays: Set<String> = emptySet(),
    typeColorOf: (String) -> androidx.compose.ui.graphics.Color = { androidx.compose.ui.graphics.Color.Transparent },
    onLog: () -> Unit = {},
    /** Only the first enabled site opens expanded; the rest start collapsed. */
    initiallyExpanded: Boolean = true,
) {
    val series = remember(entries, site) {
        entries.mapNotNull { entry ->
            entry.value(site)?.let { cm -> TrendPoint(entry.date.toEpochMilli(), cm) }
        }
    }
    var expanded by rememberSaveable(site) { mutableStateOf(initiallyExpanded) }
    if (series.isEmpty()) return
    val latest = series.last().value
    val first = series.first().value
    val netChange = latest - first
    val context = LocalContext.current

    CardSection {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.progressCollapseHeader(expanded) { expanded = !expanded },
            ) {
                Text(
                    stringResource(site.labelRes),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    formatMeasurementLength(context, latest, useMetric),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(4.dp))
                MeasurementAddButton(
                    siteLabel = stringResource(site.labelRes),
                    onClick = onLog,
                )
                Spacer(Modifier.width(4.dp))
                CollapseChevron(expanded)
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatBadgeRow(
                        listOf(
                            stringResource(R.string.progress_stat_current) to formatMeasurementLength(context, latest, useMetric),
                            stringResource(R.string.progress_stat_net_change) to formatMeasurementChange(context, netChange, useMetric),
                        )
                    )
                    DeferredChart(immediate = chartsImmediate) {
                        MeasurementChartCanvas(
                            series = series,
                            immediate = chartsImmediate,
                            tagFormatter = { formatMeasurementLength(context, it, useMetric) },
                            title = stringResource(site.labelRes),
                            dayTypeByDay = dayTypeByDay,
                            untrackedDays = untrackedDays,
                            typeColorOf = typeColorOf,
                        )
                    }
                }
            }
        }
    }
}

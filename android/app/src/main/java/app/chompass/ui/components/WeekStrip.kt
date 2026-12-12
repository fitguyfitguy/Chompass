package app.chompass.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.R
import app.chompass.models.LocaleFormat
import app.chompass.models.WeekStartDay
import app.chompass.ui.theme.AppMotion
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Verbatim port of struct WeekEnergyStrip in
 * ios/calorietracker/Views/HomeComponents.swift.
 *
 * SwiftUI:
 *   ScrollViewReader { proxy in
 *     ScrollView(.horizontal) {
 *       LazyHStack(spacing: 0) {
 *         ForEach(0..<53) { weekIndex in weekRow(for: weekIndex) }
 *       }
 *       .scrollTargetLayout()
 *     }
 *     .scrollTargetBehavior(.paging)
 *     .onAppear { proxy.scrollTo(weekIndex(for: selectedDate), anchor: .trailing) }
 *   }
 *
 *   weekRow = HStack(spacing: 0) { ForEach(0..<7) { dayTile } }
 *
 *   dayTile = Button {
 *     UIImpactFeedbackGenerator(style: .light).impactOccurred()
 *     withAnimation(.snappy(duration: 0.3)) { selectedDate = date }
 *   } label: VStack(spacing: 6) {
 *     Text(weekday-narrow) .font(.system(.caption2, design: .rounded, weight: .medium))
 *                          .foregroundStyle(isSel ? Calorie : .secondary.opacity(0.6))
 *     Text(day) .font(.system(.body, design: .rounded, weight: .semibold))
 *               .foregroundStyle(isSel ? .white : (isToday ? Calorie : .primary))
 *               .frame(width: 36, height: 36)
 *               .background {
 *                 if isSel { Circle().fill(LinearGradient).shadow(Calorie*0.35, r=6, y=3) }
 *                 else if isToday { Circle().strokeBorder(Calorie*0.35, lineWidth: 1.5) }
 *               }
 *   }.frame(maxWidth: .infinity)
 */
private const val PAST_WEEKS = 52
/** Keep in lockstep with [app.chompass.ui.home.DIARY_FUTURE_WEEKS]. */
private const val FUTURE_WEEKS = 8
private const val TOTAL_WEEKS = PAST_WEEKS + 1 + FUTURE_WEEKS
private const val CURRENT_WEEK_INDEX = PAST_WEEKS

@Composable
fun WeekEnergyStrip(
    selectedDate: LocalDate,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    weekStartDay: WeekStartDay = WeekStartDay.MONDAY,
    /** Resolved day-type color per visible date (UI-UX §10); empty = no dots. */
    typeColorsByDate: Map<LocalDate, androidx.compose.ui.graphics.Color> = emptyMap(),
    /** Day-type names per visible date — TalkBack suffix for the type dot. */
    typeNamesByDate: Map<LocalDate, String> = emptyMap(),
    /** Dates marked not tracked (#106): muted tile + hollow dot. */
    untrackedDates: Set<LocalDate> = emptySet(),
    /** Names the week in view. The paste sheet turns this on; Home already has a date line. */
    showMonth: Boolean = false,
) {
    val firstDow = remember(weekStartDay) { weekStartDay.javaDay }
    // Re-read the clock every minute so the strip rolls over at midnight
    // instead of freezing on the day the screen was first composed.
    val today by produceState(initialValue = LocalDate.now()) {
        while (true) {
            value = LocalDate.now()
            delay(60_000)
        }
    }
    val startOfCurrentWeek = remember(today, firstDow) {
        val daysBack = ((today.dayOfWeek.value - firstDow.value) + 7) % 7
        today.minusDays(daysBack.toLong())
    }
    val targetIndex = remember(selectedDate, startOfCurrentWeek) {
        val selectedWeekStart = run {
            val daysBack = ((selectedDate.dayOfWeek.value - firstDow.value) + 7) % 7
            selectedDate.minusDays(daysBack.toLong())
        }
        val weeksDiff = ChronoUnit.WEEKS.between(startOfCurrentWeek, selectedWeekStart).toInt()
        (CURRENT_WEEK_INDEX + weeksDiff).coerceIn(0, TOTAL_WEEKS - 1)
    }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = targetIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    // Scroll to the week containing the selected day — on first frame and whenever the selection
    // crosses into another week (e.g. the Home day-swipe steps past a week boundary).
    LaunchedEffect(targetIndex) {
        listState.animateScrollToItem(targetIndex)
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val pageWidth = maxWidth
        val visibleWeekStart = if (showMonth) {
            val pagePx = (pageWidth.value * LocalDensity.current.density).toInt().coerceAtLeast(1)
            val pastHalf = listState.firstVisibleItemScrollOffset > pagePx / 2
            val index = (listState.firstVisibleItemIndex + if (pastHalf) 1 else 0)
                .coerceIn(0, TOTAL_WEEKS - 1)
            startOfCurrentWeek.plusWeeks((index - CURRENT_WEEK_INDEX).toLong())
        } else {
            startOfCurrentWeek
        }
        Column(Modifier.fillMaxWidth()) {
            if (showMonth) {
                Text(
                    text = weekMonthLabel(visibleWeekStart, today),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 2.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyRow(
                state = listState,
                flingBehavior = flingBehavior,
                modifier = Modifier.fillMaxWidth()
            ) {
                items((0 until TOTAL_WEEKS).toList()) { weekIndex ->
                    val weekStart = startOfCurrentWeek.plusWeeks((weekIndex - CURRENT_WEEK_INDEX).toLong())
                    Box(modifier = Modifier.width(pageWidth)) {
                        WeekRow(
                            weekStart = weekStart,
                            selectedDate = selectedDate,
                            today = today,
                            onSelect = onSelect,
                            typeColorsByDate = typeColorsByDate,
                            typeNamesByDate = typeNamesByDate,
                            untrackedDates = untrackedDates,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekRow(
    weekStart: LocalDate,
    selectedDate: LocalDate,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
    typeColorsByDate: Map<LocalDate, androidx.compose.ui.graphics.Color>,
    typeNamesByDate: Map<LocalDate, String>,
    untrackedDates: Set<LocalDate>,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        for (i in 0..6) {
            val date = weekStart.plusDays(i.toLong())
            DayTile(
                date = date,
                isSelected = date == selectedDate,
                isToday = date == today,
                onTap = { onSelect(date) },
                typeColor = typeColorsByDate[date],
                typeName = typeNamesByDate[date],
                untracked = date in untrackedDates,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DayTile(
    date: LocalDate,
    isSelected: Boolean,
    isToday: Boolean,
    onTap: () -> Unit,
    typeColor: androidx.compose.ui.graphics.Color? = null,
    typeName: String? = null,
    untracked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val typeA11y = typeName?.let { stringResource(R.string.a11y_day_marker_type, it) }
    val untrackedA11y = if (untracked) stringResource(R.string.a11y_day_untracked) else null
    val markerA11y = listOfNotNull(typeA11y, untrackedA11y).joinToString(", ").ifEmpty { null }
    val narrowLabel = narrowDay(date.dayOfWeek)
    val baseA11y = "$narrowLabel ${date.dayOfMonth}"
    val fullA11y = stringResource(R.string.a11y_week_strip_day, baseA11y, markerA11y ?: "")
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            // Draw-only sink while held (AppMotion press recipe); layout and
            // touch target stay full-size.
            .pressScale(interactionSource)
            // selectable exposes the selected state + Tab role to TalkBack
            // (UI-audit 2.7); indication stays null to keep the iOS look.
            .selectable(
                selected = isSelected,
                onClick = onTap,
                role = Role.Tab,
                interactionSource = interactionSource,
                indication = null,
            )
            .then(
                if (markerA11y != null) {
                    Modifier.semantics {
                        contentDescription = fullA11y
                    }
                } else {
                    Modifier
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Narrow weekday label; unselected reads as secondary text.
        Text(
            narrowDay(date.dayOfWeek),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Selection circle: fades/springs in on selection instead of snapping.
        // The circle layer scales behind the number (draw-only), so the tile's
        // resting look is unchanged — an unselected circle is transparent at
        // any scale. Morphe-style pop per docs/local/MORPHE_DESIGN_ANALYSIS.md
        // §1.2–§1.3 (parameters reimplemented; reference is GPL-3.0).
        val circleColor by animateColorAsState(
            targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
            animationSpec = AppMotion.spatialSpring(),
            label = "dayTileCircleColor",
        )
        val circleScale = animateFloatAsState(
            targetValue = if (isSelected) 1f else 0.8f,
            animationSpec = AppMotion.spatialSpring(),
            label = "dayTileCircleScale",
        )
        val numberColor by animateColorAsState(
            targetValue = when {
                isSelected -> MaterialTheme.colorScheme.onPrimary
                isToday -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            },
            animationSpec = AppMotion.spatialSpring(),
            label = "dayTileNumberColor",
        )
        Box(
            modifier = Modifier
                .size(36.dp)
                .let {
                    if (!isSelected && isToday) {
                        it
                            .clip(CircleShape)
                            .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape)
                    } else it
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    // Scale state read in the layer block: selection pops
                    // without recomposing the tile per frame.
                    .graphicsLayer {
                        val s = circleScale.value
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .background(circleColor),
            )
            Text(
                date.dayOfMonth.toString(),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = numberColor,
            )
        }
        // Marker lane under the day circle: solid type dot, hollow dash for
        // untracked days (UI-UX §10).
        if (untracked) {
            Box(
                Modifier
                    .size(4.dp)
                    .border(1.5.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
            )
        } else if (typeColor != null) {
            Box(
                Modifier
                    .size(4.dp)
                    .background(typeColor, CircleShape),
            )
        }
    }
}

/**
 * SwiftUI's `.dateTime.weekday(.narrow)` — single-letter short day name,
 * localized (e.g. es: L M M J V S D). Recreated when the configuration
 * locale changes.
 */
@Composable
private fun narrowDay(dow: DayOfWeek): String {
    val locale = LocaleFormat.first(LocalConfiguration.current.locales[0])
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("EEEEE", locale) }
    return formatter.format(dow)
}

@Composable
private fun weekMonthLabel(weekStart: LocalDate, today: LocalDate): String {
    val weekEnd = weekStart.plusDays(6)
    val locale = LocaleFormat.first(LocalConfiguration.current.locales[0])
    val showYear = weekStart.year != today.year || weekEnd.year != today.year
    val pattern = if (showYear) "MMMM yyyy" else "MMMM"
    val fmt = remember(locale, pattern) { DateTimeFormatter.ofPattern(pattern, locale) }
    val start = weekStart.format(fmt)
    val end = weekEnd.format(fmt)
    return if (start == end) start else stringResource(R.string.plan_week_range, start, end)
}

/** Pure equivalent of [narrowDay] for tests: narrow weekday name in [locale]. */
internal fun narrowDayName(dow: DayOfWeek, locale: Locale = Locale.getDefault()): String =
    DateTimeFormatter.ofPattern("EEEEE", LocaleFormat.first(locale)).format(dow)

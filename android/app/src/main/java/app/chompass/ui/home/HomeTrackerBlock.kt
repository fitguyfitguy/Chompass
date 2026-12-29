package app.chompass.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.chompass.R
import app.chompass.models.WaterAmountFormat
import app.chompass.models.WaterQuickPresets
import app.chompass.ui.util.formatClockMillis
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The optional tracker cards on Home, in their fixed order. */
@Composable
internal fun HomeTrackerBlock(
    ui: HomeUiState,
    onStartFast: () -> Unit,
    onStopFast: () -> Unit,
    onOpenSettings: (() -> Unit)?,
    onOpenWaterHistory: () -> Unit,
    onLogWater: (Int) -> Unit,
    onOpenNicotineHistory: () -> Unit,
    onOpenCaffeineHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    Column(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (ui.fastingEnabled) {
            FastingProgressRow(
                phase = ui.fastingPhase,
                fastHours = ui.fastingGoalHours,
                eatHours = ui.fastingEatHours,
                fastElapsedMillis = ui.fastingElapsedMillis,
                eatElapsedMillis = ui.fastingEatingElapsedMillis,
                nextFastStartMillis = ui.fastingNextFastStartMillis,
                nowMillis = ui.fastingNowMillis,
                goalReached = ui.fastingGoalReached,
                autoStarted = ui.fastingAutoStarted,
                autoMode = ui.fastingAutoWindows && ui.fastingGoalHours > 0,
                onStart = onStartFast,
                onStop = onStopFast,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        if (ui.waterTrackingEnabled) {
            val nextDrinkLabel = ui.waterNextPlan?.let { plan ->
                val amount = if (ui.weightMetric) {
                    stringResource(R.string.water_amount_ml, plan.drinkMl)
                } else {
                    stringResource(
                        R.string.water_amount_fl_oz,
                        WaterAmountFormat.flOzFromMl(plan.drinkMl).coerceAtLeast(1),
                    )
                }
                val fireZone = Instant.ofEpochMilli(plan.nextFireMillis)
                    .atZone(ZoneId.systemDefault())
                val time = formatClockMillis(ctx, plan.nextFireMillis)
                if (fireZone.toLocalDate().isAfter(LocalDate.now())) {
                    stringResource(R.string.home_water_next_tomorrow, amount, time)
                } else {
                    stringResource(R.string.home_water_next, amount, time)
                }
            }
            WaterProgressRow(
                current = ui.waterTodayMl,
                goal = ui.waterDailyGoalMl,
                useMetric = ui.weightMetric,
                auto = ui.waterGoalDynamic,
                onAutoClick = onOpenSettings,
                nextDrinkLabel = nextDrinkLabel,
                onClick = onOpenWaterHistory,
                quickAmountMl = WaterQuickPresets(ui.waterQuickPresetsMl).defaultAmountMl,
                onQuickLog = onLogWater,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        if (ui.nicotineTrackingEnabled) {
            NicotineProgressRow(
                current = ui.nicotineTodayCount,
                limit = ui.nicotineDailyLimit,
                onClick = onOpenNicotineHistory,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        if (ui.caffeineTrackingEnabled) {
            CaffeineProgressRow(
                currentMg = ui.caffeineTodayMg,
                limit = ui.optionalNutrientGoals.caffeine,
                onClick = onOpenCaffeineHistory,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

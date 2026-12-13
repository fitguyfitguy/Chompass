package app.chompass.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.chompass.ui.components.glassDialogColor
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.chompass.AppContainer
import app.chompass.R
import app.chompass.models.CalorieSafety
import app.chompass.models.WeightGoal
import java.time.LocalDate
import java.time.Period
import app.chompass.services.ondevice.OnDeviceCapability
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(container: AppContainer, onComplete: () -> Unit) {
    val vm: OnboardingViewModel = viewModel(factory = OnboardingViewModel.Factory(container))
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val onDeviceAvailable = remember(context) { OnDeviceCapability.isSupported(context) }
    var showAiSkipDialog by remember { mutableStateOf(false) }
    var showMinorDialog by remember { mutableStateOf(false) }

    // System back steps back through the wizard instead of leaving the app.
    // DISCLAIMERS has no chevron but still returns to PLAN_READY.
    BackHandler(enabled = ui.step != OnboardingStep.WELCOME) { vm.back() }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            // Shrink for the keyboard so the API-key field (Provider step) and the
            // footer CTA stay reachable while typing instead of being covered.
            .imePadding()
            .navigationBarsPadding()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // iOS shows a chevron-left back button + a thin Capsule progress bar at
        // the top on every step except Welcome; the final step (DISCLAIMERS)
        // drops only the chevron. BUILDING_PLAN keeps the header so the plan
        // build has an exit: back returns to Provider and cancels the in-flight
        // AI calc (rerun fresh if the user advances again).
        if (ui.step != OnboardingStep.WELCOME) {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (ui.step != OnboardingStep.DISCLAIMERS) {
                    IconButton(onClick = vm::back, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.onboarding_back),
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                val totalSteps = OnboardingStep.entries.size
                val progress = ui.step.ordinal.toFloat() / (totalSteps - 1).toFloat()
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.weight(1f).height(4.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f),
                    strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
            }
            Spacer(Modifier.height(8.dp))
        } else {
            Spacer(Modifier.height(24.dp))
        }

        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp)) {
            when (ui.step) {
                OnboardingStep.WELCOME -> WelcomeStep()
                OnboardingStep.GENDER -> GenderStep(selected = ui.gender, onSelect = vm::setGender)
                OnboardingStep.BIRTHDAY -> BirthdayStep(current = ui.birthday, onChange = vm::setBirthday)
                OnboardingStep.HEIGHT_WEIGHT -> HeightWeightStep(
                    cm = ui.heightCm,
                    kg = ui.weightKg,
                    heightMetric = ui.heightMetric,
                    weightMetric = ui.weightMetric,
                    onHeightChange = vm::setHeight,
                    onWeightChange = vm::setWeight,
                    onToggle = vm::setUseMetric
                )
                OnboardingStep.BODY_FAT -> BodyFatStep(
                    bodyFat = ui.bodyFatPercentage,
                    goalBodyFat = ui.goalBodyFatPercentage,
                    onChange = vm::setBodyFat,
                    onGoalChange = vm::setGoalBodyFat
                )
                OnboardingStep.ACTIVITY -> ActivityStep(
                    selected = ui.activity,
                    onSelect = vm::setActivity
                )
                OnboardingStep.GOAL -> {
                    // WHO BMI bands suggest the starting goal; the badge marks it,
                    // selection default stays MAINTAIN (never preselects).
                    val bmi = if (ui.heightCm > 0 && ui.weightKg > 0.0) {
                        ui.weightKg / Math.pow(ui.heightCm / 100.0, 2.0)
                    } else {
                        null
                    }
                    val suggested = bmi?.let {
                        when {
                            it < 18.5 -> WeightGoal.GAIN
                            it < 25.0 -> WeightGoal.MAINTAIN
                            else -> WeightGoal.LOSE
                        }
                    }
                    GoalStep(
                        selected = ui.goal,
                        onSelect = vm::setGoal,
                        suggested = suggested,
                        bmi = bmi,
                    )
                }
                OnboardingStep.DIET_MODE -> DietModeStep(
                    selected = ui.dietMode,
                    ketoCarbMode = ui.ketoCarbMode,
                    ketoCarbManualTarget = ui.ketoCarbManualTarget,
                    onSelect = vm::setDietMode,
                    onKetoCarbModeSelect = vm::setKetoCarbMode,
                    onKetoCarbManualTargetChange = vm::setKetoCarbManualTarget
                )
                OnboardingStep.GOAL_WEIGHT -> GoalWeightStep(
                    current = ui.goalWeightKg,
                    goal = ui.goal,
                    heightMetric = ui.heightMetric,
                    weightMetric = ui.weightMetric,
                    onChange = vm::setGoalWeight,
                    onToggle = vm::setUseMetric
                )
                OnboardingStep.GOAL_SPEED -> {
                    val draft = vm.previewProfile(ui)
                    GoalSpeedStep(
                        weeklyKg = ui.weeklyChangeKg,
                        goal = ui.goal,
                        useMetric = ui.weightMetric,
                        currentKg = ui.weightKg,
                        targetKg = ui.goalWeightKg,
                        onSelect = vm::setWeeklyChange,
                        paceCappedTarget = draft.takeIf { it.rawDailyCalories < it.dailyCalories }?.dailyCalories,
                    )
                }
                OnboardingStep.NOTIFICATIONS -> NotificationsStep(
                    enabled = ui.notificationsEnabled,
                    ongoingSummaryEnabled = ui.ongoingSummaryEnabled,
                    onToggle = vm::setNotificationsEnabled,
                    onOngoingToggle = vm::setOngoingSummaryEnabled
                )
                OnboardingStep.HEALTH_CONNECT -> HealthConnectStep(
                    container = container,
                    enabled = ui.healthConnectEnabled,
                    onToggle = vm::setHealthConnectEnabled
                )
                OnboardingStep.HOME_LOOK -> HomeLookStep(
                    display = ui.homeDisplay,
                    onCalorieMode = vm::setHomeCalorieDisplayMode,
                    onShowActiveCalories = vm::setHomeShowActiveCalories,
                    onShowSteps = vm::setHomeShowSteps,
                    onStepGoal = vm::setHomeStepGoal,
                    onTopNutrients = vm::setHomeTopNutrients,
                    onFoodLogChips = vm::setFoodLogMacroChips,
                    onCalorieLayout = vm::setHomeCalorieHeroLayout,
                    onNutrientCardLayout = vm::setHomeMacroCardLayout,
                    onFoodLogLayout = vm::setHomeFoodLogLayout,
                )
                OnboardingStep.PROVIDER -> ProviderStep(
                    provider = ui.aiProvider,
                    model = ui.aiModel,
                    apiKey = ui.apiKey,
                    apiKeyTesting = ui.apiKeyTesting,
                    apiKeyTestMessage = ui.apiKeyTestMessage,
                    apiKeyTestOk = ui.apiKeyTestOk,
                    onDeviceAvailable = onDeviceAvailable,
                    onProviderChange = vm::setAiProvider,
                    onModelChange = vm::setAiModel,
                    onKeyChange = vm::setApiKey,
                    onTestKey = { vm.testApiKey(advanceOnSuccess = false) },
                )
                OnboardingStep.BUILDING_PLAN -> BuildingPlanStep(vm = vm, onComplete = vm::next)
                OnboardingStep.PLAN_READY -> PlanReadyStep(state = ui, vm = vm)
                OnboardingStep.DISCLAIMERS -> DisclaimersStep()
            }
        }

        when (ui.step) {
            OnboardingStep.WELCOME -> {
                // iOS Welcome: full-width pink-gradient "Get Started" capsule.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 36.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(
                                MaterialTheme.colorScheme.primary
                            )
                            .clickable { vm.next() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            stringResource(R.string.action_get_started),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            OnboardingStep.BUILDING_PLAN -> {
                // Auto-advancing animation; no CTA. Reserve the same footer
                // height so layout doesn't jump when we land on this step.
                Spacer(Modifier.height(54.dp + 36.dp + 24.dp))
            }
            OnboardingStep.DISCLAIMERS -> {
                // Final step — completes onboarding after the user has room to
                // read safety + accuracy notices (kept off the crowded plan screen).
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 36.dp)
                        .height(54.dp)
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(
                            MaterialTheme.colorScheme.primary
                        )
                        .clickable { vm.complete(onComplete) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(R.string.onboarding_finish),
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            OnboardingStep.PROVIDER -> {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Button(
                        onClick = {
                            if (ui.needsAiSkipConfirm) showAiSkipDialog = true
                            else vm.next()
                        },
                        enabled = ui.canAdvance,
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.onBackground,
                            contentColor = MaterialTheme.colorScheme.background
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Text(
                            stringResource(R.string.action_continue),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    TextButton(onClick = { showAiSkipDialog = true }) {
                        Text(stringResource(R.string.onboarding_skip_ai))
                    }
                }
            }
            else -> {
                // iOS continueButton: full-width inverse-coloured capsule.
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Optional steps: notifications, Health Connect, and the
                    // home look can all be set up later in Settings.
                    if (ui.step == OnboardingStep.NOTIFICATIONS ||
                        ui.step == OnboardingStep.HEALTH_CONNECT ||
                        ui.step == OnboardingStep.HOME_LOOK
                    ) {
                        TextButton(onClick = { vm.next() }) {
                            Text(stringResource(R.string.onboarding_skip))
                        }
                    }
                    Button(
                        onClick = {
                            app.chompass.ui.components.MagnitudeDrafts.commitAll()
                            val age = Period.between(ui.birthday, LocalDate.now()).years
                            if (ui.step == OnboardingStep.BIRTHDAY && age < CalorieSafety.ADULT_MIN_AGE) {
                                showMinorDialog = true
                            } else vm.next()
                        },
                        enabled = ui.canAdvance,
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.onBackground,
                            contentColor = MaterialTheme.colorScheme.background
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .padding(bottom = 36.dp)
                            .height(54.dp)
                    ) {
                        Text(
                            stringResource(R.string.action_continue),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    if (showMinorDialog) {
        AlertDialog(
            onDismissRequest = { showMinorDialog = false },
            containerColor = glassDialogColor(MaterialTheme.colorScheme.surfaceContainerHigh),
            title = { Text(stringResource(R.string.onboarding_minor_title)) },
            text = { Text(stringResource(R.string.onboarding_minor_message)) },
            confirmButton = {
                TextButton(onClick = { showMinorDialog = false; vm.next() }) {
                    Text(stringResource(R.string.onboarding_minor_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMinorDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
    if (showAiSkipDialog) {
        AlertDialog(
            onDismissRequest = { showAiSkipDialog = false },
            containerColor = glassDialogColor(MaterialTheme.colorScheme.surfaceContainerHigh),
            title = { Text(stringResource(R.string.onboarding_skip_ai_title)) },
            text = {
                Text(
                    stringResource(
                        if (onDeviceAvailable) R.string.onboarding_skip_ai_body
                        else R.string.onboarding_skip_ai_later_body
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAiSkipDialog = false
                        vm.skipAiSetup(useOnDevice = onDeviceAvailable)
                    }
                ) {
                    Text(stringResource(R.string.onboarding_skip_ai_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAiSkipDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

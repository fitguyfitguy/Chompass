package app.chompass.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.chompass.AppContainer
import app.chompass.data.NAV_BAR_STYLE_CLASSIC
import app.chompass.data.NAV_BAR_STYLE_PILL
import app.chompass.models.EnergyUnit
import app.chompass.ui.components.AmbientBackground
import app.chompass.ui.components.AmbientTouchState
import app.chompass.ui.components.ambientTouchObserver
import app.chompass.ui.components.LocalBackdropHaze
import app.chompass.ui.components.LocalBottomBarHaze
import app.chompass.ui.components.bottomBarHazeSource
import app.chompass.services.update.AndroidUpdateChecker
import app.chompass.services.update.AndroidUpdateState
import app.chompass.ui.about.AboutSettingsScreen
import app.chompass.ui.about.LegalSettingsScreen
import app.chompass.ui.about.SupportSettingsScreen
import app.chompass.ui.coach.CoachScreen
import app.chompass.ui.home.HomeScreen
import app.chompass.ui.home.PlanWeekScreen
import app.chompass.ui.onboarding.OnboardingScreen
import app.chompass.ui.progress.BodyMeasurementsScreen
import app.chompass.ui.progress.ProgressScreen
import app.chompass.ui.settings.AiSettingsScreen
import app.chompass.ui.settings.AppSettingsScreen
import app.chompass.ui.settings.CalculationMethodsScreen
import app.chompass.ui.settings.CoachSettingsScreen
import app.chompass.ui.settings.CustomizeProgressScreen
import app.chompass.ui.settings.GoalPhasesScreen
import app.chompass.ui.settings.DataSettingsScreen
import app.chompass.ui.settings.DayTypesSettingsScreen
import app.chompass.ui.settings.FoodEntrySettingsScreen
import app.chompass.ui.settings.GoalsSettingsScreen
import app.chompass.ui.settings.HealthDataSettingsScreen
import app.chompass.ui.settings.HomeDisplaySettingsScreen
import app.chompass.ui.settings.NutritionTargetsSettingsScreen
import app.chompass.ui.settings.NotificationsSettingsScreen
import app.chompass.ui.settings.OptionalNutrientGoalsScreen
import app.chompass.ui.settings.PersonalSettingsScreen
import app.chompass.ui.settings.SavedFoodsScreen
import app.chompass.ui.settings.SettingsScreen
import app.chompass.ui.settings.SpeechSettingsScreen
import app.chompass.ui.settings.SyncSettingsScreen
import app.chompass.ui.settings.TrackersSettingsScreen
import app.chompass.ui.settings.WaterSettingsScreen
import app.chompass.ui.settings.CaffeineSettingsScreen
import app.chompass.ui.settings.NicotineSettingsScreen
import app.chompass.ui.settings.NotesSettingsScreen
import app.chompass.ui.settings.FastingSettingsScreen
import app.chompass.ui.settings.SupplementsSettingsScreen
import app.chompass.ui.theme.AppMotion
import app.chompass.ui.theme.ChompassNavTransitions

/**
 * Increments each time the app is opened: 1 on cold launch, then +1 on every
 * return from the background (ON_START after a real ON_STOP). Read by the Home
 * gauge + macro bars to replay their fill-from-zero reveal. It lives above the
 * NavHost, so tab switches (which recompose Home) never change it.
 */
val LocalLaunchFillEpoch = compositionLocalOf { 1 }

val LocalEnergyUnit = compositionLocalOf { EnergyUnit.KCAL }

/** Signed ordinal distance between the tab the transition starts on and the tab it lands on;
 *  null when either end is not a bottom tab (keep the fade-through fallback then). */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabDelta(): Int? {
    val initial = ChompassRoutes.bottomTabs.indexOfFirst { it == initialState.destination.route }
    val target = ChompassRoutes.bottomTabs.indexOfFirst { it == targetState.destination.route }
    return if (initial >= 0 && target >= 0) target - initial else null
}

private val tabEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    tabDelta()?.let { ChompassNavTransitions.tabEnter(it) } ?: ChompassNavTransitions.tabEnter()
}
private val tabExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    tabDelta()?.let { ChompassNavTransitions.tabExit(it) } ?: ChompassNavTransitions.tabExit()
}

@Composable
fun ChompassNavHost(
    container: AppContainer,
    startOnboarding: Boolean
) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    // Hide the bar while a food analysis is in flight so the AnalyzingOverlay
    // is the only thing on screen — matches iOS, where the analyzing sheet
    // covers the tab bar.
    val analyzing by container.analyzingFood.collectAsStateWithLifecycle()
    val showTabs = currentRoute in ChompassRoutes.bottomTabs && !analyzing
    val context = LocalContext.current
    val currentVersion = remember(context) { AndroidUpdateChecker.currentVersion(context) }
    var updateAvailable by remember { mutableStateOf(false) }

    LaunchedEffect(currentVersion) {
        val state = AndroidUpdateChecker.check(context, currentVersion)
        updateAvailable = state is AndroidUpdateState.Available
        // A newer version is out — fire a one-shot notification (de-duped per version, gated by the
        // "App Updates" toggle) so the user finds out even without opening the About section.
        if (state is AndroidUpdateState.Available &&
            container.prefs.appUpdateNotificationsEnabled.first() &&
            container.notifications.canPostNotifications() &&
            container.prefs.lastNotifiedUpdateVersion.first() != state.latest
        ) {
            container.notifications.showUpdateAvailable()
            container.prefs.setLastNotifiedUpdateVersion(state.latest)
        }
    }

    // A photo was shared into the app while another tab (or a detail screen) was
    // showing — bring Home forward so it can consume the share inbox and open
    // FoodPhotoSession review. No-op during onboarding (HOME isn't on the stack yet);
    // the inbox is sticky, so Home picks it up once it composes. RESUMED-only
    // so a stopped duplicate MainActivity cannot mutate this nav controller.
    // The pop carries saveState so the displaced screen comes back via the tab's
    // restoreState once the share/shortcut flow is done (audit M1: the yank).
    // In-app gallery does not use sharedImageInbox (Activity FoodPhotoSession).
    val lifecycleOwner = LocalLifecycleOwner.current
    val sharedImages by container.sharedImageInbox.collectAsStateWithLifecycle()
    LaunchedEffect(sharedImages, currentRoute, lifecycleOwner) {
        if (sharedImages.isEmpty()) return@LaunchedEffect
        if (currentRoute == null || currentRoute == ChompassRoutes.HOME) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (container.sharedImageInbox.value.isEmpty()) return@repeatOnLifecycle
            val route = nav.currentBackStackEntry?.destination?.route
            if (route != null && route != ChompassRoutes.HOME) {
                nav.popBackStack(ChompassRoutes.HOME, inclusive = false, saveState = true)
            }
        }
    }
    val shortcutEntry by container.shortcutEntryInbox.collectAsStateWithLifecycle()
    LaunchedEffect(shortcutEntry, currentRoute, lifecycleOwner) {
        if (shortcutEntry == null) return@LaunchedEffect
        if (currentRoute == null || currentRoute == ChompassRoutes.HOME) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (container.shortcutEntryInbox.value == null) return@repeatOnLifecycle
            val route = nav.currentBackStackEntry?.destination?.route
            if (route != null && route != ChompassRoutes.HOME) {
                nav.popBackStack(ChompassRoutes.HOME, inclusive = false, saveState = true)
            }
        }
    }
    // Notification tap destination (Codeberg #27): navigate once, clear the inbox.
    val launchDestination by container.launchDestinationInbox.collectAsStateWithLifecycle()
    LaunchedEffect(launchDestination, lifecycleOwner) {
        val dest = launchDestination ?: return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (container.launchDestinationInbox.value != dest) return@repeatOnLifecycle
            val route = nav.currentBackStackEntry?.destination?.route
            // Onboarding has no HOME on the stack yet; ignore the tap there.
            if (route == null || route == ChompassRoutes.ONBOARDING) return@repeatOnLifecycle
            if (route != ChompassRoutes.HOME && route != dest) {
                nav.popBackStack(ChompassRoutes.HOME, inclusive = false, saveState = true)
            }
            if (container.launchDestinationInbox.value != dest) return@repeatOnLifecycle
            if (route != dest) {
                nav.navigate(dest) {
                    popUpTo(ChompassRoutes.HOME) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            container.launchDestinationInbox.value = null
        }
    }

    // App-open epoch for the Home fill-from-zero reveal. Bumped only on ON_START
    // that follows an ON_STOP (a genuine background -> foreground return), so
    // transient pauses (notification shade, permission dialog) don't retrigger it.
    var launchFillEpoch by remember { mutableIntStateOf(1) }
    var hasStopped by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> hasStopped = true
                Lifecycle.Event.ON_START -> if (hasStopped) { launchFillEpoch++; hasStopped = false }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val energyUnitRaw by container.prefs.energyUnit.collectAsStateWithLifecycle(initialValue = "kcal")
    val bottomBarHaze = rememberHazeState()
    // Passive touch feed for the wax field. Recorded on the root container in the
    // Initial pass and never consumed, so content keeps every gesture.
    val ambientTouch = remember { AmbientTouchState() }
    // Source for the content panes' frost: the ambient wax field (see AmbientBackground
    // below). Panes are separate subtrees, so they never blur themselves.
    val backdropHaze = rememberHazeState()
    // Wax-field parallax: every bottom tab rests the ambient lamp at its own camera
    // position, so tab switches pan the field over the same 300 ms as the content slide
    // but a fraction of the distance — depth without changing the look. The sign puts the
    // leftmost tab's camera rightmost so the field sweeps the same way the pages do.
    // Routes outside the tabs (pushed screens, onboarding) hold the last tab's camera.
    val tabCamera = remember { mutableStateOf(0) }
    val cameraIndex = ChompassRoutes.bottomTabs.indexOfFirst { it == currentRoute }
    if (cameraIndex >= 0) tabCamera.value = cameraIndex
    val waxPanFraction by animateFloatAsState(
        targetValue =
            (ChompassRoutes.bottomTabs.lastIndex / 2f - tabCamera.value) *
                ChompassNavTransitions.TabParallaxStepFraction,
        animationSpec = tween(AppMotion.TweenNavMs, easing = AppMotion.EasingDecelerate),
        label = "waxParallax",
    )
    CompositionLocalProvider(
        LocalLaunchFillEpoch provides launchFillEpoch,
        LocalEnergyUnit provides EnergyUnit.fromStorage(energyUnitRaw),
        LocalBottomBarHaze provides bottomBarHaze,
        LocalBackdropHaze provides backdropHaze,
    ) {
    // Codeberg #20: phase 1 hides the coach tab (View-only); phase 2's master
    // AI-off switch hides it too — with AI off the coach has nothing to say.
    val coachTabEnabled by container.prefs.coachTabEnabled.collectAsStateWithLifecycle(initialValue = true)
    val aiFeaturesEnabled by container.prefs.aiFeaturesEnabled.collectAsStateWithLifecycle(initialValue = true)
    val showCoachTab = coachTabEnabled && aiFeaturesEnabled
    // Codeberg #158: floating pill (default) or classic docked bottom bar.
    val navBarStyle by container.prefs.navBarStyle.collectAsStateWithLifecycle(initialValue = NAV_BAR_STYLE_PILL)
    Scaffold(
        bottomBar = {
            if (showTabs) {
                // Shared mapping keeps the HOME popBackStack quirk and the update badge
                // identical across both bar styles (Codeberg #158).
                val pillItems = bottomTabs(showCoachTab).map { tab ->
                    FloatingPillItem(
                        icon = tab.icon,
                        label = stringResource(tab.labelRes),
                        onClick = {
                            val target = tab.route
                            // Tapping HOME (the start destination) needs popBackStack
                            // — `navigate(HOME) { popUpTo(HOME); launchSingleTop = true }`
                            // is a no-op because NavController sees HOME at the top of
                            // the stack and skips re-emitting currentBackStackEntry, so
                            // the bar stays selected on the previous tab.
                            if (target != currentRoute) {
                                if (target == ChompassRoutes.HOME) {
                                    nav.popBackStack(ChompassRoutes.HOME, inclusive = false)
                                } else {
                                    nav.navigate(target) {
                                        popUpTo(ChompassRoutes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                        },
                        selected = tab.route == currentRoute,
                        badge = updateAvailable && tab.route == ChompassRoutes.SETTINGS,
                    )
                }
                when (navBarStyle) {
                    NAV_BAR_STYLE_CLASSIC -> ChompassClassicBottomBar(pillItems)
                    else -> ChompassFloatingPillBar(pillItems)
                }
            }
        }
    ) { _ ->
        Box(
            Modifier
                .fillMaxSize()
                .ambientTouchObserver(ambientTouch)
                .bottomBarHazeSource(bottomBarHaze)
        ) {
            AmbientBackground(
                Modifier
                    .fillMaxSize()
                    .hazeSource(backdropHaze),
                panFraction = waxPanFraction,
                touch = ambientTouch,
            )
            NavHost(
                navController = nav,
                startDestination = if (startOnboarding) ChompassRoutes.ONBOARDING else ChompassRoutes.HOME,
                enterTransition = {
                    if (targetState.destination.route in ChompassRoutes.bottomTabs) tabEnter()
                    else ChompassNavTransitions.pushEnter()
                },
                exitTransition = {
                    if (tabDelta() != null) tabExit() else ChompassNavTransitions.pushExit()
                },
                popEnterTransition = {
                    if (tabDelta() != null) tabEnter() else ChompassNavTransitions.pushPopEnter()
                },
                popExitTransition = {
                    if (tabDelta() != null) tabExit() else ChompassNavTransitions.pushPopExit()
                },
            ) {
                composable(ChompassRoutes.ONBOARDING) {
                    OnboardingScreen(container = container, onComplete = {
                        nav.navigate(ChompassRoutes.HOME) {
                            popUpTo(ChompassRoutes.ONBOARDING) { inclusive = true }
                            launchSingleTop = true
                        }
                    })
                }
                composable(ChompassRoutes.HOME) {
                    HomeScreen(
                        container = container,
                        onOpenSettings = {
                            nav.navigate(ChompassRoutes.SETTINGS) {
                                popUpTo(ChompassRoutes.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenFoodSettings = {
                            nav.navigate(ChompassRoutes.SETTINGS_FOOD) {
                                popUpTo(ChompassRoutes.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onPlanWeek = {
                            nav.navigate(ChompassRoutes.PLAN_WEEK) {
                                popUpTo(ChompassRoutes.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenDayTypes = {
                            nav.navigate(ChompassRoutes.SETTINGS_DAY_TYPES) {
                                popUpTo(ChompassRoutes.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
                composable(ChompassRoutes.PLAN_WEEK) {
                    PlanWeekScreen(container = container, nav = nav)
                }
                composable(ChompassRoutes.PROGRESS) {
                    ProgressScreen(
                        container = container,
                        onOpenCustomize = {
                            nav.navigate(ChompassRoutes.CUSTOMIZE_PROGRESS) { launchSingleTop = true }
                        },
                    )
                }
                composable(ChompassRoutes.COACH) {
                    if (showCoachTab) {
                        CoachScreen(container = container)
                    } else {
                        // Deep link or stale back stack with the tab off: pop back to
                        // Home instead of pushing a second HOME entry on top of COACH
                        // (that stack made back bounce off COACH and then exit).
                        LaunchedEffect(Unit) {
                            nav.popBackStack(ChompassRoutes.HOME, inclusive = false)
                        }
                    }
                }
                composable(ChompassRoutes.SETTINGS) { SettingsScreen(container = container, nav = nav) }
                composable(ChompassRoutes.SETTINGS_PERSONAL) {
                    PersonalSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(ChompassRoutes.SETTINGS_GOALS) {
                    GoalsSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(ChompassRoutes.SETTINGS_DAY_TYPES) {
                    DayTypesSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(ChompassRoutes.SETTINGS_APP) {
                    AppSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(ChompassRoutes.SETTINGS_TRACKERS) {
                    TrackersSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(ChompassRoutes.SETTINGS_AI) {
                    AiSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(ChompassRoutes.SETTINGS_DATA) {
                    DataSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(ChompassRoutes.SETTINGS_NUTRITION_TARGETS) {
                    NutritionTargetsSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(ChompassRoutes.SETTINGS_SPEECH) {
                    SpeechSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(ChompassRoutes.SETTINGS_COACH) {
                    CoachSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(ChompassRoutes.SETTINGS_HEALTH) {
                    HealthDataSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(ChompassRoutes.SETTINGS_FOOD_LIBRARY) {
                    SavedFoodsScreen(
                        container = container,
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(ChompassRoutes.SETTINGS_ABOUT) {
                    AboutSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(ChompassRoutes.SETTINGS_SUPPORT) {
                    SupportSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(ChompassRoutes.SETTINGS_LEGAL) {
                    LegalSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(ChompassRoutes.SETTINGS_FOOD) {
                    FoodEntrySettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                    )
                }
                composable(
                    route = ChompassRoutes.SETTINGS_WATER,
                    arguments = listOf(navArgument("from") {
                        type = NavType.StringType
                        defaultValue = "app"
                    }),
                ) { entry ->
                    WaterSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                        from = entry.arguments?.getString("from") ?: "app",
                    )
                }
                composable(
                    route = ChompassRoutes.SETTINGS_NICOTINE,
                    arguments = listOf(navArgument("from") {
                        type = NavType.StringType
                        defaultValue = "app"
                    }),
                ) { entry ->
                    NicotineSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                        from = entry.arguments?.getString("from") ?: "app",
                    )
                }
                composable(
                    route = ChompassRoutes.SETTINGS_CAFFEINE,
                    arguments = listOf(navArgument("from") {
                        type = NavType.StringType
                        defaultValue = "app"
                    }),
                ) { entry ->
                    CaffeineSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                        from = entry.arguments?.getString("from") ?: "app",
                    )
                }
                composable(
                    route = ChompassRoutes.SETTINGS_NOTES,
                    arguments = listOf(navArgument("from") {
                        type = NavType.StringType
                        defaultValue = "app"
                    }),
                ) { entry ->
                    NotesSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                        from = entry.arguments?.getString("from") ?: "app",
                    )
                }
                composable(
                    route = ChompassRoutes.SETTINGS_FASTING,
                    arguments = listOf(navArgument("from") {
                        type = NavType.StringType
                        defaultValue = "app"
                    }),
                ) { entry ->
                    FastingSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                        from = entry.arguments?.getString("from") ?: "app",
                    )
                }
                composable(
                    route = ChompassRoutes.SETTINGS_SUPPLEMENTS,
                    arguments = listOf(navArgument("from") {
                        type = NavType.StringType
                        defaultValue = "app"
                    }),
                ) { entry ->
                    SupplementsSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                        from = entry.arguments?.getString("from") ?: "app",
                    )
                }
                composable(
                    route = ChompassRoutes.SETTINGS_NOTIFICATIONS,
                    arguments = listOf(navArgument("from") {
                        type = NavType.StringType
                        defaultValue = "app"
                    }),
                ) { entry ->
                    NotificationsSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                        from = entry.arguments?.getString("from") ?: "app",
                    )
                }
                composable(
                    route = ChompassRoutes.SETTINGS_SYNC,
                    arguments = listOf(navArgument("from") {
                        type = NavType.StringType
                        defaultValue = "data"
                    }),
                ) { entry ->
                    SyncSettingsScreen(
                        container = container,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                        from = entry.arguments?.getString("from") ?: "data",
                    )
                }
                composable(ChompassRoutes.OPTIONAL_NUTRIENT_GOALS) {
                    OptionalNutrientGoalsScreen(container = container, nav = nav, onBack = { nav.popBackStack() })
                }
                composable(ChompassRoutes.HOME_DISPLAY) {
                    HomeDisplaySettingsScreen(container = container, nav = nav, onBack = { nav.popBackStack() })
                }
                composable(ChompassRoutes.CUSTOMIZE_PROGRESS) {
                    CustomizeProgressScreen(container = container, nav = nav, onBack = { nav.popBackStack() })
                }
                composable(ChompassRoutes.GOAL_PHASES) {
                    GoalPhasesScreen(container = container, nav = nav, onBack = { nav.popBackStack() })
                }
                composable(ChompassRoutes.CALCULATION_METHODS) {
                    CalculationMethodsScreen(onBack = { nav.popBackStack() })
                }
                composable(ChompassRoutes.BODY_MEASUREMENTS) {
                    BodyMeasurementsScreen(container = container, onBack = { nav.popBackStack() })
                }
            }
        }
    }
    }
}

internal fun NavHostController.current(): String? = currentBackStackEntry?.destination?.route

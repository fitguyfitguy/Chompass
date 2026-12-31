package app.chompass.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import app.chompass.R
import app.chompass.models.HomeTopNutrient

enum class AppThemeColor(
    val key: String,
    @param:StringRes val displayNameRes: Int,
    val primary: Color,
    /** Fixed second stop for the settings swatch / launcher gradient; null = derived. */
    private val iconEnd: Color? = null,
) {
    /** Follows the device wallpaper / Material You palette (Android 12+). */
    SYSTEM("system", R.string.theme_color_system, Color(0xFF6750A4)),

    /** Brand plum (fig) — the default accent: warm neutrals, fig primary. */
    PLUM("plum", R.string.theme_color_plum, BrandPalette.Fig500, BrandPalette.Fig800),

    /** Brand peach — the alternative brand accent; identical launcher icon to [PLUM]. */
    PEACH("peach", R.string.theme_color_peach, BrandPalette.PeachAccent, Color(0xFF8C2E4A)),
    TEAL("teal", R.string.theme_color_teal, Color(0xFF006B5E)),
    BLUE("blue", R.string.theme_color_blue, Color(0xFF0061A4)),
    GREEN("green", R.string.theme_color_green, Color(0xFF386A20)),
    PURPLE("purple", R.string.theme_color_purple, Color(0xFF6750A4)),
    PINK("pink", R.string.theme_color_pink, Color(0xFF984061)),
    ORANGE("orange", R.string.theme_color_orange, Color(0xFF8B5000)),
    INDIGO("indigo", R.string.theme_color_indigo, Color(0xFF4F378B)),
    NEUTRAL("neutral", R.string.theme_color_neutral, Color(0xFF5E5E62));

    /** Flat accent for non-Compose surfaces. Compose reads `colorScheme.primary`. */
    val start: Color
        get() = if (this == SYSTEM) fromKey(DEFAULT_KEY).primary else primary

    /** Widget-gauge / swatch blend. Compose surfaces do not read this. */
    val end: Color
        get() = iconEnd
            ?: if (this == SYSTEM) fromKey(DEFAULT_KEY).end else lerp(primary, Color.White, 0.28f)

    val macroPalette: MacroPalette
        get() = ThemeMacroPalettes.getValue(if (this == SYSTEM) fromKey(DEFAULT_KEY) else this)

    val usesSystemPalette: Boolean
        get() = this == SYSTEM

    companion object {
        /** Default accent. Flip to `"peach"` to switch the default without a redesign. */
        const val DEFAULT_KEY = "plum"

        private val LEGACY_KEY_MIGRATION = mapOf(
            "fudPink" to PINK,
            "babyPink" to PINK,
            "red" to PINK,
            "roseGold" to PINK,
            "coral" to PINK,
            "yellow" to ORANGE,
            "mochaBrown" to ORANGE,
            "mint" to GREEN,
            "lime" to GREEN,
            "skyCyan" to BLUE,
            "lavender" to PURPLE,
            "graphite" to NEUTRAL,
        )

        /** Absent prefs mean "first launch on the current build" → the brand default. */
        fun fromKey(key: String?): AppThemeColor {
            if (key.isNullOrBlank()) return PLUM
            values().firstOrNull { it.key == key }?.let { return it }
            LEGACY_KEY_MIGRATION[key]?.let { return it }
            return SYSTEM
        }

        fun migrateKey(key: String?): String = fromKey(key).key

        /** Accent colors selectable in settings (excludes [SYSTEM]). */
        fun iconSelectableColors(): List<AppThemeColor> =
            entries.filter { !it.usesSystemPalette }
    }
}

private data class LauncherIconAccent(
    val theme: AppThemeColor,
    val accent: Color,
)

/** Representative launcher-icon gradient colors from [scripts/generate_icons.py]. */
private val LauncherIconAccents: List<LauncherIconAccent> = listOf(
    LauncherIconAccent(AppThemeColor.PLUM, Color(0xFF8F4B78)),
    LauncherIconAccent(AppThemeColor.PEACH, Color(0xFFC44428)),
    LauncherIconAccent(AppThemeColor.TEAL, Color(0xFF006B5E)),
    LauncherIconAccent(AppThemeColor.BLUE, Color(0xFF0A84FF)),
    LauncherIconAccent(AppThemeColor.GREEN, Color(0xFF34C759)),
    LauncherIconAccent(AppThemeColor.PURPLE, Color(0xFFAF52DE)),
    LauncherIconAccent(AppThemeColor.PINK, Color(0xFFFF8FAB)),
    LauncherIconAccent(AppThemeColor.ORANGE, Color(0xFFFF9500)),
    LauncherIconAccent(AppThemeColor.INDIGO, Color(0xFF5856D6)),
    LauncherIconAccent(AppThemeColor.NEUTRAL, Color(0xFF8E8E93)),
)

private data class Hsl(val h: Float, val s: Float, val l: Float)

/** Below this saturation a Material You accent reads as gray (light wallpapers). */
private const val GRAY_ACCENT_MAX_SATURATION = 0.12f

private fun Color.toHsl(): Hsl {
    val r = red
    val g = green
    val b = blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val l = (max + min) / 2f
    if (max == min) return Hsl(0f, 0f, l)
    val d = max - min
    val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
    val h = when (max) {
        r -> ((g - b) / d + if (g < b) 6f else 0f) * 60f
        g -> ((b - r) / d + 2f) * 60f
        else -> ((r - g) / d + 4f) * 60f
    }
    return Hsl(h, s, l)
}

private fun hueDistanceDegrees(a: Float, b: Float): Float {
    val d = kotlin.math.abs(a - b) % 360f
    return minOf(d, 360f - d)
}

/**
 * Maps a Material You / wallpaper accent to the closest pre-rendered launcher icon.
 * Uses hue/chroma-aware distance so warm Material You primaries do not collapse onto pink.
 */
fun nearestLauncherIconTheme(accent: Color): AppThemeColor {
    val target = accent.toHsl()
    return LauncherIconAccents.minBy { candidate ->
        val c = candidate.accent.toHsl()
        // Near-gray accents: match on saturation + lightness (and RGB), not hue.
        if (target.s < GRAY_ACCENT_MAX_SATURATION) {
            val ds = target.s - c.s
            val dl = target.l - c.l
            val dr = accent.red - candidate.accent.red
            val dg = accent.green - candidate.accent.green
            val db = accent.blue - candidate.accent.blue
            return@minBy ds * ds * 4f + dl * dl + (dr * dr + dg * dg + db * db) * 0.25f
        }
        val dh = hueDistanceDegrees(target.h, c.h) / 180f
        val ds = target.s - c.s
        val dl = target.l - c.l
        // Hue dominates; lightness is secondary so pastel Material You tones still track hue.
        dh * dh * 5f + ds * ds + dl * dl * 0.35f
    }.theme
}

/**
 * Launcher icon theme for a Material You / wallpaper accent.
 * Near-gray accents (common on light wallpapers) resolve to the default brand accent
 * icon instead of the gray Graphite one, so a light wallpaper never turns the launcher
 * icon gray (#13). Saturated accents still map by hue via [nearestLauncherIconTheme].
 *
 * The brand accents ([AppThemeColor.PLUM] and [AppThemeColor.PEACH]) share one cream
 * launcher icon, so the fallback never depends on which of the two is the default.
 */
fun launcherIconThemeFor(accent: Color): AppThemeColor =
    if (accent.toHsl().s < GRAY_ACCENT_MAX_SATURATION) {
        AppThemeColor.fromKey(AppThemeColor.DEFAULT_KEY)
    } else {
        nearestLauncherIconTheme(accent)
    }

/**
 * Pure launcher-icon decision: fixed icon wins, fixed theme colors map 1:1, and
 * System resolves the wallpaper accent via [launcherIconThemeFor]. Context-free so
 * the whole decision is JVM-testable (see AppThemeColorLauncherTest).
 */
fun AppThemeColor.resolveLauncherIconTheme(accent: Color, fixedIcon: Boolean = false): AppThemeColor {
    if (fixedIcon) return AppThemeColor.fromKey(AppThemeColor.DEFAULT_KEY)
    if (!usesSystemPalette) return this
    return launcherIconThemeFor(accent)
}

/** Context-based wrapper used by [AndroidAppIconManager] (reads the Material You accent). */
fun AppThemeColor.resolveLauncherIconTheme(context: Context, fixedIcon: Boolean = false): AppThemeColor =
    resolveLauncherIconTheme(widgetAccentColors(context).first, fixedIcon)

/**
 * Resolves the app's appearance-mode string to a dark flag. "system" (or null)
 * falls back to the device's current uiMode. Used by non-Compose surfaces
 * (widgets, notifications) that must mirror the app's explicit appearance.
 */
fun appearanceIsDark(appearance: String?, systemDark: Boolean): Boolean = when (appearance) {
    "light" -> false
    "dark", "oled" -> true
    else -> systemDark
}

/** Context-based wrapper of [appearanceIsDark] (reads the device uiMode for "system"). */
fun appearanceIsDark(appearance: String?, context: Context): Boolean {
    val nightMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    return appearanceIsDark(appearance, nightMode == Configuration.UI_MODE_NIGHT_YES)
}

/** Accent colors for widgets and other non-Compose surfaces, resolved against an explicit dark flag. */
fun AppThemeColor.widgetAccentColors(context: Context, dark: Boolean): Pair<Color, Color> {
    if (!usesSystemPalette || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return start to end
    }
    val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    val primary = scheme.primary
    return primary to lerp(primary, Color.White, 0.28f)
}

/** Accent colors for widgets and other non-Compose surfaces (follows the device dark mode). */
fun AppThemeColor.widgetAccentColors(context: Context): Pair<Color, Color> =
    widgetAccentColors(context, appearanceIsDark(null, context))

/**
 * End stop of the hero's accent ramp: [primary] blended 20% toward white.
 *
 * The hero arc and bar are wide progress strokes, so the ramp has to stay a
 * tint of the accent, not a second color, and its tip still carries progress
 * information. 20% is the largest delta that keeps every fixed accent's tip
 * above the 3:1 non-text floor on the cream ground (worst: peach 3.41:1;
 * the widget's 28% blend puts peach at 2.97:1). On the plum ground the scheme
 * primary is already lightened, so the same blend only adds glow.
 */
fun heroGradientEnd(primary: Color): Color = lerp(primary, Color.White, 0.2f)

object AppColors {
    // Observable, so a new accent redraws the screens in place. MainActivity used
    // to rebuild them all, which threw away the open screen and its input.
    private var activeThemeColor: AppThemeColor by mutableStateOf(AppThemeColor.SYSTEM)
    private var primaryOverride: Color? by mutableStateOf(null)

    /**
     * Sets the active theme and the scheme primary (UI-audit 2.4): [Calorie]/[CalorieStart]
     * mirror `colorScheme.primary` in every mode (dynamic, fixed light, fixed dark — where
     * the scheme lightens the accent), so Compose surfaces and widget/notification reads
     * cannot drift. Called once per [ChompassTheme] composition (idempotent write).
     */
    fun setThemeColor(themeColor: AppThemeColor, primary: Color? = null) {
        activeThemeColor = themeColor
        primaryOverride = primary
    }

    val ThemeColor: AppThemeColor
        get() = activeThemeColor

    val CalorieStart: Color
        get() = primaryOverride ?: activeThemeColor.start

    /** Flat accent. Mirrors [CalorieStart] and `colorScheme.primary`. */
    val Calorie: Color
        get() = CalorieStart

    /**
     * Fixed chart-series palette for the unified body overlay chart: a single
     * set for light and dark, Material-400 family per the day-type palette
     * convention (DayTypePalette.kt). [0] is body fat; measurement sites cycle
     * [1..size-1]. Weight keeps [Calorie] (the theme accent) so the primary
     * metric stays visually first.
     */
    val ChartSeries: List<Color> = listOf(
        Color(0xFFAB47BC), // purple — body fat
        Color(0xFF42A5F5), // blue
        Color(0xFFFFB300), // amber
        Color(0xFFEC407A), // pink
        Color(0xFF66BB6A), // green
    )

    /**
     * Light-theme counterpart of [ChartSeries]: the same five hues one Material
     * step darker, so each clears 3:1 against the light card instead of washing
     * out. Same order — index 0 is body fat.
     */
    val ChartSeriesLight: List<Color> = listOf(
        Color(0xFF7B1FA2), // purple — body fat
        Color(0xFF1976D2), // blue
        Color(0xFFFFA000), // amber
        Color(0xFFC2185B), // pink
        Color(0xFF388E3C), // green
    )

    val Protein: Color
        get() = activeThemeColor.macroPalette.protein

    val Carbs: Color
        get() = activeThemeColor.macroPalette.carbs

    val Fat: Color
        get() = activeThemeColor.macroPalette.fat

    val Fiber: Color
        get() = activeThemeColor.macroPalette.fiber

    fun nutrientColor(nutrient: HomeTopNutrient): Color =
        activeThemeColor.macroPalette.colorFor(nutrient)

    // Brand neutrals, warm: cream light surfaces, blush text, plum dark surfaces.
    val AppBackgroundLight = Color(0xFFFFF6EC)
    val AppBackgroundDark = Color(0xFF170E16)

    val AppCardLight = Color(0xFFFFFFFF)
    val AppCardDark = Color(0xFF221621)

    val SurfaceContainerLowLight = Color(0xFFFFFAF6)
    val SurfaceContainerLowDark = Color(0xFF1E131D)

    val SurfaceContainerHighLight = Color(0xFFFBF0F4)
    val SurfaceContainerHighDark = Color(0xFF2A1B28)

    val OnLight = Color(0xFF1C131A)
    val OnDark = Color(0xFFFBF0F4)

    val MutedLight = Color(0xFF6E5C63)
    val MutedDark = Color(0xFFB9A8B3)

    val DividerLight = Color(0xFFE7D9CF)
    val DividerDark = Color(0xFF3A2A38)

    val TranslucentSurfaceLight = SurfaceContainerLowLight.copy(alpha = 0.92f)
    val TranslucentSurfaceDark = SurfaceContainerLowDark.copy(alpha = 0.92f)

    val TranslucentFieldLight = DividerLight.copy(alpha = 0.65f)
    val TranslucentFieldDark = DividerDark.copy(alpha = 0.55f)

    val HairlineBorderLight = MutedNeutral.copy(alpha = 0.24f)
    val HairlineBorderDark = MutedDark.copy(alpha = 0.20f)

    val NavBarLight = SurfaceContainerLowLight
    val NavBarDark = SurfaceContainerLowDark

    val ActivePillLight = Color(0xFFFFD9C2)
    val ActivePillDark = Color(0xFF3A2A38)

    /** Semantic water-tracker accent (icon + value caption; bar stays primary). */
    val WaterLight = Color(0xFF0061A4)
    val WaterDark = Color(0xFF9ECAFF)

    /** Semantic caffeine-tracker accent (icon + value caption; bar stays primary). */
    val CaffeineLight = Color(0xFF9A6700)
    val CaffeineDark = Color(0xFFFFC14D)

    /** Semantic fasting-tracker accent (icon + value caption; bar stays primary). */
    // Fig ramp mid steps (BrandPalette Fig500 light / Fig300 dark) — the one unused brand ramp.
    val FastingLight = Color(0xFF8F4B78)
    val FastingDark = Color(0xFFD6A2BE)

    /** Semantic warning tone (non-destructive caution states). */
    val WarningLight = Color(0xFF8B5000)
    val WarningDark = Color(0xFFFFB77C)

    /** Semantic success tone (goal-met, positive confirmation states). */
    val SuccessLight = Color(0xFF386A20)
    val SuccessDark = Color(0xFF9CD67D)

    // OLED mode: true-black neutrals so OLED panels can turn pixels off.
    // Text and accent colors reuse the Dark values (unchanged).
    val AppBackgroundOled = Color(0xFF000000)
    val AppCardOled = Color(0xFF000000)
    // Sheets and low-elevation surfaces are pure black too, so modal sheets
    // blend with the app background (maintainer device-pass feedback 2026-08-19).
    val SurfaceContainerLowOled = Color(0xFF000000)
    val SurfaceContainerHighOled = Color(0xFF141414)
    val NavBarOled = Color(0xFF000000)
    val ActivePillOled = Color(0xFF3A3A3A)
    val OnOled = OnDark
    val MutedOled = MutedDark
    val DividerOled = DividerDark
    val HairlineBorderOled = HairlineBorderDark
    val WarningOled = WarningDark
    val SuccessOled = SuccessDark
}

/** Resolves [AppColors.WarningLight]/[AppColors.WarningDark] against the active theme. */
val androidx.compose.material3.ColorScheme.warning: Color
    get() = if (background.luminance() < 0.5f) AppColors.WarningDark else AppColors.WarningLight

/** Resolves [AppColors.SuccessLight]/[AppColors.SuccessDark] against the active theme. */
val androidx.compose.material3.ColorScheme.success: Color
    get() = if (background.luminance() < 0.5f) AppColors.SuccessDark else AppColors.SuccessLight

/** Resolves [AppColors.WaterLight]/[AppColors.WaterDark] against the active theme. */
val androidx.compose.material3.ColorScheme.water: Color
    get() = if (background.luminance() < 0.5f) AppColors.WaterDark else AppColors.WaterLight

/** Resolves [AppColors.CaffeineLight]/[AppColors.CaffeineDark] against the active theme. */
val androidx.compose.material3.ColorScheme.caffeine: Color
    get() = if (background.luminance() < 0.5f) AppColors.CaffeineDark else AppColors.CaffeineLight

/** Resolves [AppColors.FastingLight]/[AppColors.FastingDark] against the active theme. */
val androidx.compose.material3.ColorScheme.fasting: Color
    get() = if (background.luminance() < 0.5f) AppColors.FastingDark else AppColors.FastingLight

/** Canonical muted neutral base — warm (not gray), one literal (UI-audit 2.4). */
val MutedNeutral: Color = Color(0xFF6E5C63)

/** Muted tone for non-core nutrients (sodium, vitamins…), theme/dark aware (UI-audit 2.4). */
val androidx.compose.material3.ColorScheme.mutedNutrient: Color
    get() = if (background.luminance() < 0.5f) AppColors.MutedDark else MutedNeutral

/**
 * Accent for a nutrient row: palette color for the four core macros, scheme-muted
 * otherwise (UI-audit 2.4 — the old hardcoded light gray was not dark aware).
 */
@Composable
fun nutrientAccentColor(nutrient: HomeTopNutrient): Color = when (nutrient) {
    HomeTopNutrient.CALORIES -> AppColors.Calorie
    HomeTopNutrient.PROTEIN, HomeTopNutrient.CARBS, HomeTopNutrient.FAT, HomeTopNutrient.FIBER ->
        AppColors.nutrientColor(nutrient)
    else -> MaterialTheme.colorScheme.mutedNutrient
}

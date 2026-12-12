package app.chompass.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LocalDining
import androidx.compose.material.icons.outlined.Male
import androidx.compose.material.icons.outlined.Female
import androidx.compose.material.icons.outlined.Wc
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material.icons.outlined.SportsMartialArts
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.R
import app.chompass.models.LocaleFormat
import app.chompass.models.ActivityLevel
import app.chompass.models.Gender
import app.chompass.models.UserProfile
import app.chompass.models.WeightGoal
import app.chompass.ui.components.ChompassSurface
import app.chompass.ui.components.ChompassTextField
import app.chompass.ui.components.ChompassIconBubble
import app.chompass.ui.components.pressScale
import app.chompass.ui.theme.AppThemeColor
import app.chompass.ui.theme.AppSpacing
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import app.chompass.models.UnitFormat

internal enum class SettingsSheet {
    AI_PROFILE, ADD_PROFILE_NAME, PROFILE_RENAME, FALLBACK_PROFILE,
    AI_FEATURE_ROUTING, AI_FEATURE_PROFILE,
    AI_PROVIDER, AI_MODEL, VISION_MODEL, COACH_MODEL, ANALYSIS_MODEL, AI_REASONING_EFFORT, GOAL_RECALC_TIER, AI_READ_TIMEOUT, API_KEY, CUSTOM_BASE_URL, ON_DEVICE_MODEL, FILL_GAPS, SPEECH_PROVIDER, SPEECH_LANGUAGE, SPEECH_KEY,
    SERVING_UNIT_MODE, SERVING_UNIT_HEURISTICS, SERVING_WHEEL_STEP,
    GENDER, BIRTHDAY, HEIGHT, WEIGHT, BODY_FAT, GOAL_BODY_FAT, ACTIVITY, GOAL, DIET_MODE, DIET_CARB_MODE, DIET_CARB_TARGET, GOAL_WEIGHT, GOAL_SPEED,
    CALORIES, PROTEIN, CARBS, FAT, OPTIONAL_NUTRIENTS, WATER_GOAL, WATER_QUICK_PRESETS,
    WATER_DYNAMIC_BASE, WATER_MANUAL_TEMP, WATER_REMINDER_PLAN, DAILY_SUMMARY_TIME, FOOD_REMINDER_TIME, WEIGHT_REMINDER_TIME, BODY_FAT_REMINDER_TIME,
    NICOTINE_LIMIT,
    CAFFEINE_LIMIT,
    FASTING_GOAL, FASTING_START_TIME, FASTING_END_LEAD, FASTING_START_LEAD,
    WEATHER_SOURCE, WEATHER_OM_CITY,
    APPEARANCE, LANGUAGE, FOOD_LOG_SORT, WEEK_START, PROGRESS_DEFAULT_RANGE, MEAL_TIMES,
    THEME_COLOR, UNITS, ENERGY_UNIT,
}

internal enum class HealthConnectPermissionAction {
    SYNC, ENERGY_GOALS, BACKGROUND_SYNC
}

@Composable
internal fun ThemeColorSwatch(themeColor: AppThemeColor, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(CircleShape)
            .then(
                if (themeColor.usesSystemPalette) {
                    Modifier.background(
                        Brush.sweepGradient(
                            listOf(
                                Color(0xFF6750A4),
                                Color(0xFF7D5260),
                                Color(0xFFB3261E),
                                Color(0xFF006E1C),
                                Color(0xFF0061A4),
                                Color(0xFF6750A4),
                            )
                        )
                    )
                } else {
                    Modifier.background(
                        Brush.linearGradient(listOf(themeColor.primary, themeColor.end))
                    )
                }
            ),
    )
}

@Composable
internal fun SectionCard(title: String, content: @Composable () -> Unit) {
    // iOS uses sentence-case section titles ("Personal Info", "Goals & Nutrition")
    // in a small grey caption. Match that — no uppercase transform.
    Column {
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = AppSpacing.Xs, bottom = 6.dp)
        )
        ChompassSurface(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 16.dp,
            padding = 0.dp,
        ) {
            Column(Modifier.padding(vertical = 4.dp)) { content() }
        }
    }
}

@Composable
internal fun SettingRow(
    label: String,
    value: String,
    icon: ImageVector? = null,
    // iOS `.menu` Picker rows render a `chevron.up.chevron.down` instead of a
    // right-chevron to signal the inline dropdown affordance. Pass inlineMenu=true
    // for Gender, Weight Goal, and Activity Level.
    inlineMenu: Boolean = false,
    /** False for rows that open a file picker rather than a screen. */
    showChevron: Boolean = true,
    onClick: () -> Unit
) {
    val rowInteraction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .pressScale(rowInteraction)
            .clickable(interactionSource = rowInteraction, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            ChompassIconBubble(icon = icon, size = 22.dp, iconSize = 14.dp)
            Spacer(Modifier.width(14.dp))
        }
        // Label keeps its natural width (no weight) so a long sibling value can
        // never squeeze it to zero width (letter-by-letter vertical stacking); it
        // wraps at 2 lines and ellipsizes. The flexible spacer absorbs ALL leftover
        // space, so the value + trailing icon stay pinned to the row's right edge.
        // The value lives in a trailing Box with a fixed-size icon: the icon can
        // never collapse, and the value ellipsizes against whatever width the label
        // leaves behind. widthIn(max) only caps the label in the extreme small-phone
        // + max-font-scale case so the icon always keeps its 24dp slot.
        Text(
            label,
            modifier = Modifier.widthIn(max = 180.dp),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.weight(1f))
        Box {
            if (showChevron) {
                Icon(
                    if (inlineMenu) Icons.Filled.UnfoldMore else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(if (inlineMenu) 18.dp else 24.dp)
                )
            }
            Text(
                value,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(
                        end = when {
                            !showChevron -> 0.dp
                            inlineMenu -> 18.dp
                            else -> 24.dp
                        }
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
internal fun ActivityLevelSettingRow(
    level: ActivityLevel,
    value: String,
    onClick: () -> Unit
) {
    val rowInteraction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .pressScale(rowInteraction)
            .clickable(interactionSource = rowInteraction, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ChompassIconBubble(icon = Icons.AutoMirrored.Outlined.DirectionsRun, size = 22.dp, iconSize = 14.dp)
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                stringResource(R.string.settings_activity_level),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            value,
            modifier = Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            Icons.Filled.UnfoldMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * A goal row (calories or a macro). Tapping the row opens the value picker; the
 * trailing UnfoldMore glyph mirrors [SettingRow]'s picker affordance so the row
 * reads as editable. The chip is a Locked / Auto toggle. Tapping the chip pins
 * or releases the current number; tapping the row still opens the value picker.
 * Saving a picker value also locks it; the picker's "Reset to Auto-balance"
 * snaps.
 */
@Composable
internal fun LockableGoalRow(
    label: String,
    value: String,
    icon: ImageVector,
    locked: Boolean,
    onClick: () -> Unit,
    onToggleLock: () -> Unit,
    iconTint: Color = MaterialTheme.colorScheme.primary,
) {
    val rowInteraction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .pressScale(rowInteraction)
            .clickable(interactionSource = rowInteraction, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ChompassIconBubble(icon = icon, size = 22.dp, iconSize = 14.dp, tint = iconTint)
        Spacer(Modifier.width(14.dp))
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(10.dp))
        // Same picker glyph SettingRow uses for wheel/menu rows (Gender, Weight
        // Goal, Activity Level), so the row body reads as editable at a glance
        // instead of a static value next to the lock chip (#162).
        Icon(
            Icons.Filled.UnfoldMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        GoalStatusChip(locked = locked, onClick = onToggleLock)
    }
}

/** Tappable Locked / Auto chip for [LockableGoalRow]. */
@Composable
internal fun GoalStatusChip(locked: Boolean, onClick: () -> Unit) {
    val chipText = if (locked) {
        stringResource(R.string.settings_macro_locked)
    } else {
        stringResource(R.string.settings_goal_auto)
    }
    val chipColor = if (locked) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline
    }
    val chipCd = if (locked) {
        stringResource(R.string.settings_goal_chip_locked_cd)
    } else {
        stringResource(R.string.settings_goal_chip_auto_cd)
    }
    val chipInteraction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .minimumInteractiveComponentSize()
            .pressScale(chipInteraction)
            .clip(MaterialTheme.shapes.small)
            .semantics { contentDescription = chipCd }
            .clickable(interactionSource = chipInteraction, indication = LocalIndication.current, onClick = onClick, role = Role.Button)
            .background(chipColor.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            chipText,
            modifier = Modifier.clearAndSetSemantics { },
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = chipColor,
        )
    }
}

/**
 * Multi-line text editor with a Save row at the bottom that pulses brand pink
 * when the current text differs from the persisted value, mirrors iOS Custom
 * AI Instructions section.
 */
@Composable
internal fun CustomInstructionsBlock(
    initial: String,
    placeholder: String,
    onSave: (String) -> Unit
) {
    var text by remember(initial) { mutableStateOf(initial) }
    var saved by remember(initial) { mutableStateOf(initial) }
    val hasChanges = text != saved
    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        ChompassTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = placeholder,
            modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp),
            singleLine = false,
            minLines = 4,
            maxLines = 6
        )
        Spacer(Modifier.height(8.dp))
        TextButton(
            onClick = {
                onSave(text)
                saved = text.trim()
                text = saved
            },
            enabled = hasChanges,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = if (hasChanges) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.settings_save),
                color = if (hasChanges) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
internal fun ToggleRow(
    label: String,
    checked: Boolean,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    description: String? = null,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            ChompassIconBubble(icon = icon, size = 22.dp, iconSize = 14.dp)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.outline
                },
            )
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.outline
                    },
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
internal fun ToggleRowWithInfo(
    label: String,
    checked: Boolean,
    icon: ImageVector? = null,
    onInfo: () -> Unit,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            ChompassIconBubble(icon = icon, size = 22.dp, iconSize = 14.dp)
            Spacer(Modifier.width(14.dp))
        }
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium
        )
        IconButton(onClick = onInfo, modifier = Modifier.size(36.dp)) {
            Icon(
                Icons.Outlined.Info,
                contentDescription = stringResource(R.string.action_info),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/**
 * Toggle row with an optional busy spinner and an optional ⓘ explainer — the
 * shared form for Adaptive Goals and Energy Burn Goals.
 */
@Composable
internal fun BusyToggleRow(
    label: String,
    checked: Boolean,
    icon: ImageVector,
    busy: Boolean = false,
    onInfo: (() -> Unit)? = null,
    subtitle: String? = null,
    onSubtitleClick: (() -> Unit)? = null,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = !busy, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ChompassIconBubble(icon = icon, size = 22.dp, iconSize = 14.dp)
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = if (onSubtitleClick != null) {
                        Modifier.clickable(onClick = onSubtitleClick)
                    } else {
                        Modifier
                    },
                )
            }
        }
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(14.dp))
        }
        if (onInfo != null) {
            IconButton(onClick = onInfo, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Outlined.Info,
                    contentDescription = stringResource(R.string.action_info),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = !busy)
    }
}

/** Standard one-line helper text under settings rows (13.sp / onSurfaceVariant). */
@Composable
internal fun SettingFootnote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 10.dp)
    )
}

@Composable
internal fun feetInchesLabel(cm: Int): String {
    // Round to the nearest inch — truncating shows 5'6" for a 170 cm / 5'7" pick.
    val totalInches = UnitFormat.cmToInchesRounded(cm)
    val feet = totalInches / 12
    val inches = totalInches % 12
    return stringResource(R.string.feet_inches_format, feet, inches)
}

internal val birthdayFormatter: DateTimeFormatter =
    LocaleFormat.mediumDate()

@Composable
internal fun birthdayDisplay(profile: UserProfile): String {
    val date = profile.birthday.atZone(ZoneId.systemDefault()).toLocalDate()
    return stringResource(R.string.settings_birthday_age_format, date.format(birthdayFormatter), profile.age)
}

// Closest Material mappings for the iOS SF Symbols used in picker rows.
internal fun genderIcon(g: Gender): ImageVector = when (g) {
    Gender.MALE -> Icons.Outlined.Male
    Gender.FEMALE -> Icons.Outlined.Female
    Gender.OTHER -> Icons.Outlined.Wc
}

internal fun activityIcon(a: ActivityLevel): ImageVector = when (a) {
    ActivityLevel.SEDENTARY -> Icons.Outlined.SelfImprovement
    ActivityLevel.LIGHT -> Icons.AutoMirrored.Outlined.DirectionsWalk
    ActivityLevel.MODERATE -> Icons.AutoMirrored.Outlined.DirectionsRun
    ActivityLevel.ACTIVE -> Icons.Outlined.LocalDining
    ActivityLevel.VERY_ACTIVE -> Icons.Outlined.FitnessCenter
    ActivityLevel.EXTRA_ACTIVE -> Icons.Outlined.SportsMartialArts
}

internal fun goalIcon(g: WeightGoal): ImageVector = when (g) {
    WeightGoal.LOSE -> Icons.AutoMirrored.Filled.TrendingDown
    WeightGoal.MAINTAIN -> Icons.AutoMirrored.Filled.TrendingFlat
    WeightGoal.GAIN -> Icons.AutoMirrored.Outlined.TrendingUp
}

internal fun appearanceIcon(key: String): ImageVector = when (key) {
    "light" -> Icons.Outlined.LightMode
    "dark" -> Icons.Outlined.DarkMode
    "oled" -> Icons.Outlined.DarkMode
    else -> Icons.Outlined.SettingsBrightness
}

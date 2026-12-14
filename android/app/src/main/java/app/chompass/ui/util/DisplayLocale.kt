package app.chompass.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import app.chompass.models.LocaleFormat
import java.util.Locale

/**
 * The display locale, read through [LocalConfiguration] so a language change recomposes the
 * caller.
 *
 * `Locale.getDefault()` is not observable: a composable that reads it keeps formatting in the
 * old locale until it is recreated (Compose lint `NonObservableLocale`). Use this in composables;
 * non-composable code keeps calling [LocaleFormat] directly.
 */
@Composable
fun displayLocale(): Locale = LocaleFormat.first(LocalConfiguration.current.locales[0])

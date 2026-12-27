package com.personal.LessScreen.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

@Immutable
data class LessScreenAccents(
    val streak: Color,
    val xp: Color,
    val beastMode: Color,
    val shield: Color,
    val warning: Color,
)

private val LightAccents = LessScreenAccents(
    streak = StreakAmberLight,
    xp = XpIndigoLight,
    beastMode = BeastCrimsonLight,
    shield = ShieldTealLight,
    warning = WarningAmberLight,
)

private val DarkAccents = LessScreenAccents(
    streak = StreakAmberDark,
    xp = XpIndigoDark,
    beastMode = BeastCrimsonDark,
    shield = ShieldTealDark,
    warning = WarningAmberDark,
)

val LocalLessScreenAccents = staticCompositionLocalOf { LightAccents }

object LessScreenThemeTokens {
    val accents: LessScreenAccents
        @Composable get() = LocalLessScreenAccents.current
}

private val DarkColorScheme = darkColorScheme(
    primary = Indigo80,
    secondary = Slate80,
    tertiary = Teal80,
)

private val LightColorScheme = lightColorScheme(
    primary = Indigo40,
    secondary = Slate40,
    tertiary = Teal40,
)

@Composable
fun LessScreenTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val accents = if (darkTheme) DarkAccents else LightAccents

    CompositionLocalProvider(LocalLessScreenAccents provides accents) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}

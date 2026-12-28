package `in`.satishyadav.setulan.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import `in`.satishyadav.setulan.data.model.DayNightMode
import `in`.satishyadav.setulan.data.model.ThemePalette
import java.time.LocalTime

@Immutable
data class SetuLanExtraColors(
    val cardContainer: Color,
    val danger: Color,
    val onDanger: Color,
    val dangerContainer: Color,
    val success: Color,
    val successContainer: Color,
    val mutedText: Color,
    val isDark: Boolean,
    val palette: ThemePalette
)

val LocalSetuLanColors = staticCompositionLocalOf {
    SetuLanExtraColors(
        cardContainer = CoffeeDayCard,
        danger = CoffeeDayDanger,
        onDanger = Color.White,
        dangerContainer = CoffeeDayDanger.copy(alpha = 0.14f),
        success = CoffeeDaySuccess,
        successContainer = CoffeeDaySuccess.copy(alpha = 0.14f),
        mutedText = CoffeeDayTextMuted,
        isDark = false,
        palette = ThemePalette.COFFEE_LATTE
    )
}

object SetuLanThemeExtras {
    val colors: SetuLanExtraColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSetuLanColors.current
}

/**
 * Resolves Auto mode using local wall-clock time:
 * - Day: 06:00 through 17:59 (6 AM – 6 PM)
 * - Night: 18:00 through 05:59 (6 PM – 6 AM)
 */
fun resolveIsDark(mode: DayNightMode, now: LocalTime = LocalTime.now()): Boolean = when (mode) {
    DayNightMode.DAY -> false
    DayNightMode.NIGHT -> true
    DayNightMode.AUTO -> now.hour !in 6 until 18
}

private val CoffeeDayColorScheme = lightColorScheme(
    primary = CoffeeDayPrimary,
    onPrimary = CoffeeDayOnPrimary,
    primaryContainer = CoffeeDaySurfaceVariant,
    onPrimaryContainer = CoffeeDayText,
    secondary = CoffeeDayPrimary,
    onSecondary = CoffeeDayOnPrimary,
    secondaryContainer = CoffeeDaySurface,
    onSecondaryContainer = CoffeeDayText,
    background = CoffeeDayBackground,
    onBackground = CoffeeDayText,
    surface = CoffeeDaySurface,
    onSurface = CoffeeDayText,
    surfaceVariant = CoffeeDaySurfaceVariant,
    onSurfaceVariant = CoffeeDayTextMuted,
    outline = CoffeeDayOutline,
    outlineVariant = CoffeeDayOutline.copy(alpha = 0.6f),
    error = CoffeeDayDanger,
    onError = Color.White,
    errorContainer = CoffeeDayDanger.copy(alpha = 0.15f),
    onErrorContainer = CoffeeDayDanger
)

private val CoffeeNightColorScheme = darkColorScheme(
    primary = CoffeeNightPrimary,
    onPrimary = CoffeeNightOnPrimary,
    primaryContainer = CoffeeNightSurfaceVariant,
    onPrimaryContainer = CoffeeNightText,
    secondary = CoffeeNightPrimary,
    onSecondary = CoffeeNightOnPrimary,
    secondaryContainer = CoffeeNightSurface,
    onSecondaryContainer = CoffeeNightText,
    background = CoffeeNightBackground,
    onBackground = CoffeeNightText,
    surface = CoffeeNightSurface,
    onSurface = CoffeeNightText,
    surfaceVariant = CoffeeNightSurfaceVariant,
    onSurfaceVariant = CoffeeNightTextMuted,
    outline = CoffeeNightOutline,
    outlineVariant = CoffeeNightOutline.copy(alpha = 0.65f),
    error = CoffeeNightDanger,
    onError = Color.White,
    errorContainer = CoffeeNightDanger.copy(alpha = 0.22f),
    onErrorContainer = Color(0xFFFFCFC7)
)

private val SlateDayColorScheme = lightColorScheme(
    primary = SlateDayPrimary,
    onPrimary = SlateDayOnPrimary,
    primaryContainer = SlateDaySurfaceVariant,
    onPrimaryContainer = SlateDayText,
    secondary = SlateDayPrimary,
    onSecondary = SlateDayOnPrimary,
    secondaryContainer = SlateDaySurface,
    onSecondaryContainer = SlateDayText,
    background = SlateDayBackground,
    onBackground = SlateDayText,
    surface = SlateDaySurface,
    onSurface = SlateDayText,
    surfaceVariant = SlateDaySurfaceVariant,
    onSurfaceVariant = SlateDayTextMuted,
    outline = SlateDayOutline,
    outlineVariant = SlateDayOutline.copy(alpha = 0.7f),
    error = SlateDayDanger,
    onError = Color.White,
    errorContainer = SlateDayDanger.copy(alpha = 0.14f),
    onErrorContainer = SlateDayDanger
)

private val SlateNightColorScheme = darkColorScheme(
    primary = SlateNightPrimary,
    onPrimary = SlateNightOnPrimary,
    primaryContainer = SlateNightSurfaceVariant,
    onPrimaryContainer = SlateNightText,
    secondary = SlateNightPrimary,
    onSecondary = SlateNightOnPrimary,
    secondaryContainer = SlateNightSurface,
    onSecondaryContainer = SlateNightText,
    background = SlateNightBackground,
    onBackground = SlateNightText,
    surface = SlateNightSurface,
    onSurface = SlateNightText,
    surfaceVariant = SlateNightSurfaceVariant,
    onSurfaceVariant = SlateNightTextMuted,
    outline = SlateNightOutline,
    outlineVariant = SlateNightOutline.copy(alpha = 0.65f),
    error = SlateNightDanger,
    onError = Color.White,
    errorContainer = SlateNightDanger.copy(alpha = 0.22f),
    onErrorContainer = Color(0xFFFECACA)
)

@Composable
fun SetuLanTheme(
    palette: ThemePalette = ThemePalette.COFFEE_LATTE,
    isDark: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when (palette) {
        ThemePalette.COFFEE_LATTE -> if (isDark) CoffeeNightColorScheme else CoffeeDayColorScheme
        ThemePalette.SLATE_BLUE -> if (isDark) SlateNightColorScheme else SlateDayColorScheme
    }

    val extraColors = when (palette) {
        ThemePalette.COFFEE_LATTE -> if (isDark) {
            SetuLanExtraColors(
                cardContainer = CoffeeNightCard,
                danger = CoffeeNightDanger,
                onDanger = Color.White,
                dangerContainer = CoffeeNightDanger.copy(alpha = 0.20f),
                success = CoffeeNightSuccess,
                successContainer = CoffeeNightSuccess.copy(alpha = 0.18f),
                mutedText = CoffeeNightTextMuted,
                isDark = true,
                palette = palette
            )
        } else {
            SetuLanExtraColors(
                cardContainer = CoffeeDayCard,
                danger = CoffeeDayDanger,
                onDanger = Color.White,
                dangerContainer = CoffeeDayDanger.copy(alpha = 0.13f),
                success = CoffeeDaySuccess,
                successContainer = CoffeeDaySuccess.copy(alpha = 0.14f),
                mutedText = CoffeeDayTextMuted,
                isDark = false,
                palette = palette
            )
        }

        ThemePalette.SLATE_BLUE -> if (isDark) {
            SetuLanExtraColors(
                cardContainer = SlateNightCard,
                danger = SlateNightDanger,
                onDanger = Color.White,
                dangerContainer = SlateNightDanger.copy(alpha = 0.20f),
                success = SlateNightSuccess,
                successContainer = SlateNightSuccess.copy(alpha = 0.18f),
                mutedText = SlateNightTextMuted,
                isDark = true,
                palette = palette
            )
        } else {
            SetuLanExtraColors(
                cardContainer = SlateDayCard,
                danger = SlateDayDanger,
                onDanger = Color.White,
                dangerContainer = SlateDayDanger.copy(alpha = 0.12f),
                success = SlateDaySuccess,
                successContainer = SlateDaySuccess.copy(alpha = 0.13f),
                mutedText = SlateDayTextMuted,
                isDark = false,
                palette = palette
            )
        }
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !isDark
            insetsController.isAppearanceLightNavigationBars = !isDark
        }
    }

    CompositionLocalProvider(LocalSetuLanColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SetuLanTypography,
            shapes = SetuLanShapes,
            content = content
        )
    }
}

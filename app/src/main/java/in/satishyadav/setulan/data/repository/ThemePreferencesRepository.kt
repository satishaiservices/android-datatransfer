package `in`.satishyadav.setulan.data.repository

import android.content.Context
import androidx.core.content.edit
import `in`.satishyadav.setulan.data.model.DayNightMode
import `in`.satishyadav.setulan.data.model.ThemePalette
import `in`.satishyadav.setulan.data.model.ThemePreferences

class ThemePreferencesRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): ThemePreferences {
        val paletteName = prefs.getString(KEY_PALETTE, ThemePalette.COFFEE_LATTE.name)
        val modeName = prefs.getString(KEY_DAY_NIGHT_MODE, DayNightMode.AUTO.name)

        val palette = ThemePalette.entries.firstOrNull { it.name == paletteName }
            ?: ThemePalette.COFFEE_LATTE
        val mode = DayNightMode.entries.firstOrNull { it.name == modeName }
            ?: DayNightMode.AUTO

        return ThemePreferences(palette = palette, dayNightMode = mode)
    }

    fun save(preferences: ThemePreferences) {
        prefs.edit {
            putString(KEY_PALETTE, preferences.palette.name)
            putString(KEY_DAY_NIGHT_MODE, preferences.dayNightMode.name)
        }
    }

    private companion object {
        const val PREFS_NAME = "setulan_theme_prefs"
        const val KEY_PALETTE = "theme_palette"
        const val KEY_DAY_NIGHT_MODE = "day_night_mode"
    }
}

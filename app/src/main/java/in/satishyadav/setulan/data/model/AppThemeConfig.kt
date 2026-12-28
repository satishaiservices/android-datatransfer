package `in`.satishyadav.setulan.data.model

enum class ThemePalette(val displayName: String, val subtitle: String) {
    COFFEE_LATTE(
        displayName = "Dark Coffee & Latte",
        subtitle = "Warm roasted espresso & cream"
    ),
    SLATE_BLUE(
        displayName = "Slate Blue & Gray",
        subtitle = "Crisp architectural blue & slate"
    )
}

enum class DayNightMode(val label: String) {
    AUTO("Auto"),
    DAY("Day"),
    NIGHT("Night")
}

data class ThemePreferences(
    val palette: ThemePalette = ThemePalette.COFFEE_LATTE,
    val dayNightMode: DayNightMode = DayNightMode.AUTO
)

package `in`.satishyadav.setulan.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.satishyadav.setulan.data.model.DayNightMode
import `in`.satishyadav.setulan.data.model.ThemePalette
import `in`.satishyadav.setulan.data.model.ThemePreferences
import `in`.satishyadav.setulan.ui.theme.CoffeeDayBackground
import `in`.satishyadav.setulan.ui.theme.CoffeeDayPrimary
import `in`.satishyadav.setulan.ui.theme.CoffeeNightBackground
import `in`.satishyadav.setulan.ui.theme.CoffeeNightPrimary
import `in`.satishyadav.setulan.ui.theme.SetuLanThemeExtras
import `in`.satishyadav.setulan.ui.theme.SlateDayBackground
import `in`.satishyadav.setulan.ui.theme.SlateDayPrimary
import `in`.satishyadav.setulan.ui.theme.SlateNightBackground
import `in`.satishyadav.setulan.ui.theme.SlateNightPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeSettingsSheet(
    preferences: ThemePreferences,
    onSelectPalette: (ThemePalette) -> Unit,
    onSelectDayNightMode: (DayNightMode) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extras = SetuLanThemeExtras.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Choose one of two curated palettes and Day/Night schedule.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = extras.mutedText
                )
            }

            // Strictly 2-Theme Selector
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ThemePaletteCard(
                    palette = ThemePalette.COFFEE_LATTE,
                    selected = preferences.palette == ThemePalette.COFFEE_LATTE,
                    swatches = listOf(
                        CoffeeDayBackground,
                        CoffeeDayPrimary,
                        CoffeeNightBackground,
                        CoffeeNightPrimary
                    ),
                    onClick = { onSelectPalette(ThemePalette.COFFEE_LATTE) }
                )

                ThemePaletteCard(
                    palette = ThemePalette.SLATE_BLUE,
                    selected = preferences.palette == ThemePalette.SLATE_BLUE,
                    swatches = listOf(
                        SlateDayBackground,
                        SlateDayPrimary,
                        SlateNightBackground,
                        SlateNightPrimary
                    ),
                    onClick = { onSelectPalette(ThemePalette.SLATE_BLUE) }
                )
            }

            // Day / Night / Auto Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Day / Night Mode",
                    style = MaterialTheme.typography.titleSmall
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val modes = DayNightMode.entries
                    modes.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = preferences.dayNightMode == mode,
                            onClick = { onSelectDayNightMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                            icon = {
                                val icon = when (mode) {
                                    DayNightMode.AUTO -> Icons.Rounded.Schedule
                                    DayNightMode.DAY -> Icons.Rounded.LightMode
                                    DayNightMode.NIGHT -> Icons.Rounded.DarkMode
                                }
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        ) {
                            Text(text = mode.label)
                        }
                    }
                }
                Text(
                    text = "Auto mode switches to Day (6:00 AM–6:00 PM) and Night (6:00 PM–6:00 AM) using local time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
private fun ThemePaletteCard(
    palette: ThemePalette,
    selected: Boolean,
    swatches: List<Color>,
    onClick: () -> Unit
) {
    val extras = SetuLanThemeExtras.colors
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else extras.cardContainer,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                swatches.forEach { swatch ->
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), CircleShape)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = palette.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = palette.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedText
                )
            }

            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected theme",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

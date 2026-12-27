package com.prehmus.selli.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import com.prehmus.selli.ui.components.StoryIllustrations

// Folgt automatisch dem System-Theme (kein manueller Umschalter) — siehe Designkonzept.
// Dynamic Color (Material You) bleibt bewusst aus: Die Personenfarben Lila/Grün sind
// Teil der App-Identität und sollen nicht vom System-Wallpaper überschrieben werden.
private val LightColors = lightColorScheme(
    primary = MelliPurple,
    onPrimary = WarmSurface,
    primaryContainer = MelliPurpleSoft,
    onPrimaryContainer = InkText,
    secondary = ForestGreen,
    onSecondary = WarmSurface,
    secondaryContainer = BastiGreenSoft,
    onSecondaryContainer = InkText,
    background = WarmBackground,
    onBackground = InkText,
    surface = WarmSurface,
    surfaceContainerLowest = WarmSurface,
    surfaceContainerLow = WarmSurface,
    surfaceContainer = WarmBackground,
    surfaceContainerHigh = WarmBackground,
    surfaceContainerHighest = WarmSurfaceVariant,
    tertiary = FolderHoney,
    onTertiary = WarmSurface,
    tertiaryContainer = FolderHoneySoft,
    onTertiaryContainer = InkText,
    onSurface = InkText,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = InkTextSoft,
    outline = WarmOutline,
    outlineVariant = WarmSurfaceVariant,
)

private val DarkColors = darkColorScheme(
    primary = MelliPurpleDark,
    onPrimary = NightBackground,
    primaryContainer = MelliPurpleSoftDark,
    onPrimaryContainer = MilkText,
    secondary = BastiGreenDark,
    onSecondary = NightBackground,
    secondaryContainer = BastiGreenSoftDark,
    onSecondaryContainer = MilkText,
    background = NightBackground,
    onBackground = MilkText,
    surface = NightSurface,
    surfaceContainerLowest = NightBackground,
    surfaceContainerLow = NightSurface,
    surfaceContainer = NightSurface,
    surfaceContainerHigh = NightSurfaceVariant,
    surfaceContainerHighest = NightSurfaceVariant,
    tertiary = FolderHoneyDark,
    onTertiary = NightBackground,
    tertiaryContainer = FolderHoneySoftDark,
    onTertiaryContainer = MilkText,
    onSurface = MilkText,
    surfaceVariant = NightSurfaceVariant,
    onSurfaceVariant = MilkTextSoft,
    outline = NightOutline,
    outlineVariant = NightSurfaceVariant,
)

@Composable
fun SelliTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        shapes = SelliShapes,
        content = { StoryIllustrations(content) },
    )
}

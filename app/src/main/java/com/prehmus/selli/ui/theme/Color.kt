package com.prehmus.selli.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.prehmus.selli.domain.model.NoteFolderColor
import com.prehmus.selli.domain.model.Person

// Personenfarben für Avatare, Termine und die gemeinsame Wortmarke.
val MelliPurple = Color(0xFF7E58B4)
val BastiGreen = Color(0xFF3E8A5C)

// Auf kleinen beschrifteten Flächen erreicht das Waldgrün mehr Kontrast mit heller Schrift.
internal val ForestGreen = Color(0xFF357A51)

val MelliPurpleDark = Color(0xFFB49BD9)
val BastiGreenDark = Color(0xFF7FC79A)

// Sanfte Container-Töne für Flächen, auf denen die Personenfarbe nur anklingt
// (z. B. Termin-Karten im Tagesdetail).
val MelliPurpleSoft = Color(0xFFEFE7F8)
val BastiGreenSoft = Color(0xFFE2F1E7)
val MelliPurpleSoftDark = Color(0xFF372C49)
val BastiGreenSoftDark = Color(0xFF223B2C)

// Warmes Zeichenpapier, erdige Tinte und das Blaugrün der Berge bei Nacht.
val WarmBackground = Color(0xFFFAF4E5)
val WarmSurface = Color(0xFFFFFCF3)
val WarmSurfaceVariant = Color(0xFFEDE6D3)
val WarmOutline = Color(0xFF8C816D)
val InkText = Color(0xFF293B34)
val InkTextSoft = Color(0xFF515A4F)

val NightBackground = Color(0xFF101D28)
val NightSurface = Color(0xFF1B303B)
val NightSurfaceVariant = Color(0xFF28434B)
val NightOutline = Color(0xFF8CA29F)
val MilkText = Color(0xFFFFF3DC)
val MilkTextSoft = Color(0xFFC1D3D0)

/** Farbe der Person, passend zum aktuellen Hell-/Dunkel-Theme. */
@Composable
@ReadOnlyComposable
fun personColor(person: Person): Color = personColor(person, isSystemInDarkTheme())

fun personColor(person: Person, darkTheme: Boolean): Color = when (person) {
    Person.MELLI -> if (darkTheme) MelliPurpleDark else MelliPurple
    Person.BASTI -> if (darkTheme) BastiGreenDark else BastiGreen
}

@Composable
@ReadOnlyComposable
internal fun personLabelColor(person: Person): Color = personLabelColor(person, isSystemInDarkTheme())

internal fun personLabelColor(person: Person, darkTheme: Boolean): Color =
    if (!darkTheme && person == Person.BASTI) ForestGreen else personColor(person, darkTheme)

/** Sanfter Container-Ton der Person (für Kartenhintergründe). */
@Composable
@ReadOnlyComposable
fun personSoftColor(person: Person): Color {
    val dark = isSystemInDarkTheme()
    return when (person) {
        Person.MELLI -> if (dark) MelliPurpleSoftDark else MelliPurpleSoft
        Person.BASTI -> if (dark) BastiGreenSoftDark else BastiGreenSoft
    }
}

/**
 * Text-/Icon-Farbe auf den kräftigen Akzentflächen (Personenfarben, selliGradient):
 * Weiß im Light Mode; im Dark Mode sind die Personenfarben pastellig-hell,
 * dort braucht es dunkle Tinte für die 4,5:1-Kontrastgrenze.
 */
@Composable
@ReadOnlyComposable
fun onAccentColor(): Color = onAccentColor(isSystemInDarkTheme())

fun onAccentColor(darkTheme: Boolean): Color = if (darkTheme) NightBackground else Color.White

/**
 * Der Lila-Grün-Verlauf: App-weites Branding-Element (Header, Splash) und
 * zugleich die dritte Kennung für gemeinsam erstellte Termine.
 */
@Composable
@ReadOnlyComposable
fun selliGradient(): Brush = selliGradient(isSystemInDarkTheme())

fun selliGradient(darkTheme: Boolean): Brush = Brush.linearGradient(
    colors = listOf(
        personColor(Person.MELLI, darkTheme),
        personLabelColor(Person.BASTI, darkTheme),
    )
)

// Feste Ideen-Palette: Akzente mit kontrastreichen, sanften Symbolflächen.
val FolderLavender = Color(0xFF78559C)
val FolderLavenderDark = Color(0xFFB9A0D7)
val FolderLavenderSoft = Color(0xFFEEE6F5)
val FolderLavenderSoftDark = Color(0xFF382C46)
val FolderMeadow = Color(0xFF39764D)
val FolderMeadowDark = Color(0xFF91C6A1)
val FolderMeadowSoft = Color(0xFFE3EEE5)
val FolderMeadowSoftDark = Color(0xFF263C2D)
val FolderPeach = Color(0xFF96583D)
val FolderPeachDark = Color(0xFFE1AD91)
val FolderPeachSoft = Color(0xFFF8E7DC)
val FolderPeachSoftDark = Color(0xFF48332A)
val FolderSky = Color(0xFF416D8B)
val FolderSkyDark = Color(0xFF9CBFD6)
val FolderSkySoft = Color(0xFFE3EDF3)
val FolderSkySoftDark = Color(0xFF293B47)
val FolderRose = Color(0xFF96516C)
val FolderRoseDark = Color(0xFFD9A2B7)
val FolderRoseSoft = Color(0xFFF5E3EB)
val FolderRoseSoftDark = Color(0xFF462D39)
val FolderHoney = Color(0xFF806418)
val FolderHoneyDark = Color(0xFFD5C07D)
val FolderHoneySoft = Color(0xFFF4ECD6)
val FolderHoneySoftDark = Color(0xFF403923)

@Composable
@ReadOnlyComposable
fun folderAccentColor(color: NoteFolderColor): Color = folderAccentColor(color, isSystemInDarkTheme())

fun folderAccentColor(color: NoteFolderColor, darkTheme: Boolean): Color = when (color) {
    NoteFolderColor.LAVENDER -> if (darkTheme) FolderLavenderDark else FolderLavender
    NoteFolderColor.MEADOW -> if (darkTheme) FolderMeadowDark else FolderMeadow
    NoteFolderColor.PEACH -> if (darkTheme) FolderPeachDark else FolderPeach
    NoteFolderColor.SKY -> if (darkTheme) FolderSkyDark else FolderSky
    NoteFolderColor.ROSE -> if (darkTheme) FolderRoseDark else FolderRose
    NoteFolderColor.HONEY -> if (darkTheme) FolderHoneyDark else FolderHoney
}

@Composable
@ReadOnlyComposable
fun folderSoftColor(color: NoteFolderColor): Color = folderSoftColor(color, isSystemInDarkTheme())

fun folderSoftColor(color: NoteFolderColor, darkTheme: Boolean): Color = when (color) {
    NoteFolderColor.LAVENDER -> if (darkTheme) FolderLavenderSoftDark else FolderLavenderSoft
    NoteFolderColor.MEADOW -> if (darkTheme) FolderMeadowSoftDark else FolderMeadowSoft
    NoteFolderColor.PEACH -> if (darkTheme) FolderPeachSoftDark else FolderPeachSoft
    NoteFolderColor.SKY -> if (darkTheme) FolderSkySoftDark else FolderSkySoft
    NoteFolderColor.ROSE -> if (darkTheme) FolderRoseSoftDark else FolderRoseSoft
    NoteFolderColor.HONEY -> if (darkTheme) FolderHoneySoftDark else FolderHoneySoft
}

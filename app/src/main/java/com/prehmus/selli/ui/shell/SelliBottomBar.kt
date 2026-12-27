package com.prehmus.selli.ui.shell

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.ui.theme.personColor

/**
 * Schmale Bottom-Navigation mit den Zielen aus [SelliDestination.bottomNavigation]
 * (Kalender | Wir | Standort). Symbol und Indikator tragen die Personenfarbe der angemeldeten
 * Person — kleine Personalisierung, ohne ein neues Farbsystem zu erfinden. Der Tabtext bleibt
 * in `onSurface`, weil die Personenfarbe als kleiner Text die Kontrastgrenze von 4,5:1 nicht
 * in jedem Modus erreicht (Basti-Grün hell: 4,14:1).
 *
 * [isOnWirSubpage]: Auf Haushalt, Ideen (inkl. Ordner) und Kosten bleibt „Wir" ausgewählt.
 * TalkBack bietet bei einem ausgewählten Tab kein Antippen an — deshalb bekommt „Wir" dort
 * eine benannte Bedienhilfe-Aktion zurück zur Übersicht.
 */
@Composable
fun SelliBottomBar(
    current: SelliDestination,
    ownPerson: Person,
    onSelect: (SelliDestination) -> Unit,
    modifier: Modifier = Modifier,
    isOnWirSubpage: Boolean = false,
) {
    val accent = personColor(ownPerson)
    NavigationBar(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        SelliDestination.bottomNavigation.forEach { destination ->
            val offersReturnToWir =
                isOnWirSubpage && destination == SelliDestination.HOME && destination == current
            NavigationBarItem(
                selected = destination == current,
                onClick = { onSelect(destination) },
                modifier = if (offersReturnToWir) {
                    Modifier.semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(label = "Zurück zur Wir-Übersicht") {
                                onSelect(SelliDestination.HOME)
                                true
                            },
                        )
                    }
                } else {
                    Modifier
                },
                icon = {
                    Icon(
                        imageVector = destination.icon(),
                        contentDescription = destination.label,
                    )
                },
                label = {
                    Text(text = destination.label, style = navigationLabelStyle())
                },
                alwaysShowLabel = true,
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = accent,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    indicatorColor = accent.copy(alpha = 0.14f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

/**
 * Tabtext-Stil. Bei normaler Schrift unverändert `labelMedium`. Bei sehr großer Systemschrift
 * passten „Kalender" und „Standort" auf schmalen Geräten nicht mehr in eine Zeile und brachen
 * zeichenweise um (einzelnes „r"/„t" in Zeile zwei). Dort deshalb: deutsche Silbentrennung
 * als Rückfall und die Schrift ab [MaxLabelFontScale] gedeckelt — bleibt deutlich vergrößert.
 */
@Composable
private fun navigationLabelStyle(): TextStyle {
    val base = MaterialTheme.typography.labelMedium
    val fontScale = LocalDensity.current.fontScale
    if (fontScale <= LargeLabelFontScale) return base
    val shrink = (MaxLabelFontScale / fontScale).coerceAtMost(1f)
    return base.copy(
        fontSize = if (base.fontSize.isSpecified) base.fontSize * shrink else base.fontSize,
        lineHeight = if (base.lineHeight.isSpecified) base.lineHeight * shrink else base.lineHeight,
        hyphens = Hyphens.Auto,
        localeList = LocaleList("de"),
    )
}

/** Ab dieser Systemschrift-Skalierung greift die Sonderbehandlung der Tabtexte. */
private const val LargeLabelFontScale = 1.3f

/** Höchste wirksame Skalierung der Tabtexte (12 sp × 1,7 ≈ 20 sp). */
private const val MaxLabelFontScale = 1.7f

// Bewusst nur Icons aus material-icons-core — die App bindet material-icons-extended
// nicht ein, "CalendarMonth" & Co. wären hier nicht auflösbar. Ideen und Kosten stehen nicht
// mehr in der Leiste, bleiben aber für die vollständige Abdeckung der Hauptrouten erhalten.
private fun SelliDestination.icon(): ImageVector = when (this) {
    SelliDestination.CALENDAR -> Icons.Default.DateRange
    SelliDestination.IDEEN -> Icons.AutoMirrored.Filled.List
    SelliDestination.HOME -> Icons.Default.Favorite
    SelliDestination.EXPENSES -> Icons.Default.ShoppingCart
    SelliDestination.LOCATION -> Icons.Default.Place
}

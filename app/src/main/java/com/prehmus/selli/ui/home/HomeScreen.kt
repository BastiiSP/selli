package com.prehmus.selli.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prehmus.selli.domain.countdown.calculateWirZeitCountdown
import com.prehmus.selli.ui.calendar.CalendarUiState
import com.prehmus.selli.ui.components.StoryArt
import com.prehmus.selli.ui.components.StoryMotif
import com.prehmus.selli.ui.components.storyPaper
import com.prehmus.selli.ui.theme.selliGradient
import java.time.LocalDateTime
import kotlinx.coroutines.delay

/**
 * Das zentrale Ziel („Wir"): oben die Wanderweg-Szene zur nächsten Wir-Zeit, darunter die
 * Absprungpunkte zu den gemeinsamen Bereichen. Neue gemeinsame Funktionen kommen als weiterer
 * [WirEntry] in die Liste — die Karten ersetzen eigene Leistenpunkte, die untere Leiste
 * bleibt bei Kalender | Wir | Standort.
 *
 * Im Hochformat scrollt die ganze Seite. Auf breiten Displays bleiben die Szene links
 * und alle Karten in einer eigenen, scrollbaren Spalte rechts erreichbar.
 *
 * Tickt minütlich, solange diese Composable in der Komposition ist — kein Hintergrundlauf.
 */
@Composable
fun HomeScreen(
    uiState: CalendarUiState,
    onOpenNextWirZeit: () -> Unit,
    onOpenHousehold: () -> Unit,
    onOpenIdeen: () -> Unit,
    onOpenExpenses: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = LocalDateTime.now()
        }
    }

    val entries = listOf(
        WirEntry(
            title = "Haushalt",
            description = "Aufgaben und Punkte",
            icon = StoryMotif.HOUSEHOLD,
            onClick = onOpenHousehold,
        ),
        WirEntry(
            title = "Ideen",
            description = "Pläne und Listen sammeln",
            icon = StoryMotif.IDEAS,
            onClick = onOpenIdeen,
        ),
        WirEntry(
            title = "Kosten",
            description = "Ausgaben teilen und ausgleichen",
            icon = StoryMotif.EXPENSES,
            onClick = onOpenExpenses,
        ),
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize().storyPaper()) {
        val fontScale = LocalDensity.current.fontScale
        val wide = maxWidth >= 600.dp && maxWidth > maxHeight && maxHeight >= 180.dp * fontScale
        if (wide) {
            val compact = maxHeight < 290.dp
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                JourneyHero(
                    uiState = uiState,
                    now = now,
                    onClick = onOpenNextWirZeit,
                    modifier = Modifier.weight(1f).fillMaxHeight().padding(vertical = 12.dp),
                )
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
                ) {
                    entries.forEach { WirEntryCard(entry = it, compact = compact) }
                }
            }
            return@BoxWithConstraints
        }
        val heroHeight = journeyHeroHeight(viewportHeight = maxHeight, fontScale = fontScale)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            JourneyHero(
                uiState = uiState,
                now = now,
                onClick = onOpenNextWirZeit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heroHeight),
            )
            entries.forEach { entry ->
                WirEntryCard(entry = entry)
            }
        }
    }
}

/**
 * Feste, aus dem Viewport abgeleitete Höhe statt unbeschränkter Messung im Scroll-Container:
 * großzügiger Anteil für die Szene, aber gedeckelt, damit die Einträge auf normalen Phones
 * noch sichtbar bleiben. Die Mindesthöhe wächst mit der Systemschrift, damit Countdown-Text
 * und Figuren nicht gequetscht werden — reicht der Platz nicht, scrollt die Seite.
 */
private fun journeyHeroHeight(viewportHeight: Dp, fontScale: Float): Dp {
    val minHeight = (HeroMinHeight * fontScale.coerceAtLeast(1f)).coerceAtMost(HeroMinHeightCap)
    return (viewportHeight * HeroViewportFraction).coerceIn(minHeight, HeroMaxHeight)
}

private const val HeroViewportFraction = 0.58f
private val HeroMinHeight = 200.dp
private val HeroMinHeightCap = 340.dp
private val HeroMaxHeight = 560.dp

/** Der gemeinsame Verlauf rahmt die gemalte Himmelskulisse beim Laden ein. */
@Composable
private fun JourneyHero(
    uiState: CalendarUiState,
    now: LocalDateTime,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val countdown = remember(uiState.nextWirZeitEvent, now) {
        calculateWirZeitCountdown(uiState.nextWirZeitEvent, now)
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(selliGradient()),
        ) {
            WirZeitCountdownScene(
                countdown = countdown,
                isSyncing = uiState.isSyncing,
                onClick = onClick,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Ein Absprungpunkt auf dem Wir-Screen; neue gemeinsame Bereiche ergänzen nur die Liste. */
private data class WirEntry(
    val title: String,
    val description: String,
    val icon: StoryMotif,
    val onClick: () -> Unit,
)

/** Einstiegskarte mit dem Motiv der zugehörigen Unterseite. */
@Composable
private fun WirEntryCard(
    entry: WirEntry,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Surface(
        onClick = entry.onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = if (compact) 4.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StoryArt(entry.icon, Modifier.size(if (compact) 40.dp else 56.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = entry.title, style = MaterialTheme.typography.titleMedium)
                if (!compact) {
                    Text(
                        text = entry.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

package com.prehmus.selli.ui.location

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.prehmus.selli.R
import com.prehmus.selli.domain.location.FollowState
import com.prehmus.selli.domain.location.LiveShareDuration
import com.prehmus.selli.domain.location.validAt
import com.prehmus.selli.domain.model.LocationFreshness
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.domain.model.PersonLocation
import com.prehmus.selli.domain.model.freshness
import com.prehmus.selli.domain.model.isLiveSharing
import com.prehmus.selli.domain.model.liveRemaining
import com.prehmus.selli.domain.model.measurementAge
import com.prehmus.selli.domain.repository.OwnLiveShareState
import com.prehmus.selli.ui.components.PersonAvatar
import com.prehmus.selli.ui.components.StoryArt
import com.prehmus.selli.ui.components.StoryMotif
import com.prehmus.selli.ui.components.storyPaper
import com.prehmus.selli.ui.theme.onAccentColor
import com.prehmus.selli.ui.theme.personLabelColor
import com.prehmus.selli.ui.theme.personSoftColor
import java.time.Instant

/**
 * Untere Karte des Standort-Tabs, Bedienprinzip wie bei WhatsApp: wer gerade live teilt (mit
 * Restzeit und echtem Messalter), darunter die eigene Steuerung — „Live teilen“ bzw. Restzeit
 * mit „Beenden“. Ohne Live-Freigabe erklärt sie den sparsamen Normalbetrieb.
 */
@Composable
fun LiveSharePanel(
    ownPerson: Person,
    ownState: OwnLiveShareState,
    locations: List<PersonLocation>,
    now: Instant,
    follow: FollowState?,
    onFollow: (Person) -> Unit,
    onResumeFollow: () -> Unit,
    onStopFollow: () -> Unit,
    startProblem: LiveStartProblem?,
    showBackgroundHint: Boolean,
    onStartRequest: () -> Unit,
    onStop: () -> Unit,
    onDismissProblem: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onRoute: (() -> Unit)? = null,
) {
    val partnerLive = locations.filter { it.person != ownPerson && it.isLiveSharing(now) }
    val ownShare = ownState.share.validAt(now)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 4.dp,
    ) {
        Column(
            modifier = Modifier.storyPaper().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            partnerLive.forEach { location ->
                PartnerLiveRow(
                    location = location,
                    now = now,
                    follow = follow?.takeIf { it.person == location.person },
                    onFollow = { onFollow(location.person) },
                    onResumeFollow = onResumeFollow,
                    onStopFollow = onStopFollow,
                    onRoute = onRoute,
                )
            }
            if (partnerLive.isNotEmpty()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (ownShare != null) {
                OwnLiveRow(
                    ownPerson = ownPerson,
                    remainingLabel = formatRemaining(ownShare.remaining(now)),
                    endsAtLabel = formatClockTime(ownShare.endsAt),
                    statusLabel = ownState.statusLabel(ownPerson.partner()),
                    showBackgroundHint = showBackgroundHint,
                    onStop = onStop,
                    onRoute = onRoute.takeIf { partnerLive.isEmpty() },
                )
            } else {
                NormalModeRow(ownPerson, onStartRequest, onRoute.takeIf { partnerLive.isEmpty() })
            }

            if (startProblem != null) {
                StartProblemRow(
                    problem = startProblem,
                    onDismiss = onDismissProblem,
                    onOpenSettings = onOpenSettings,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartnerLiveRow(
    location: PersonLocation,
    now: Instant,
    follow: FollowState?,
    onFollow: () -> Unit,
    onResumeFollow: () -> Unit,
    onStopFollow: () -> Unit,
    onRoute: (() -> Unit)?,
) {
    val remaining = location.liveRemaining(now)?.let(::formatRemaining).orEmpty()
    val age = formatMeasurementAge(location.measurementAge(now)).replace(' ', '\u00A0')
    val stale = location.freshness(now) == LocationFreshness.STALE
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            // Eine Ansage statt vier Fokusziele (Avatar, Titel, Restzeit, Pill).
            modifier = Modifier.semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PersonAvatar(person = location.person, size = 40.dp, modifier = Modifier.clearAndSetSemantics {})
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${location.person.displayName()} teilt live",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "Gemessen $age · $remaining",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (stale) {
                    Text(
                        // Freigabe läuft noch, aber es kommen keine Messungen an (Funkloch, Akku …).
                        text = "Keine neuen Positionen — Anzeige ist veraltet",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            if (LocalDensity.current.fontScale <= 1.25f) {
                LivePill(person = location.person, modifier = Modifier.clearAndSetSemantics {})
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onRoute != null) RouteButton(location.person, onRoute)
            when {
                follow == null -> OutlinedButton(onClick = onFollow, contentPadding = CompactPadding) {
                    Text("${location.person.displayName()} folgen")
                }
                follow.paused -> {
                    Button(
                        onClick = onResumeFollow,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = personLabelColor(location.person),
                            contentColor = onAccentColor(),
                        ),
                    ) { Text("Folgen fortsetzen") }
                    TextButton(
                        onClick = onStopFollow,
                        modifier = Modifier.semantics { contentDescription = "Folgen beenden" },
                    ) { Text("Beenden") }
                }
                else -> OutlinedButton(onClick = onStopFollow) { Text("Folgen beenden") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OwnLiveRow(
    ownPerson: Person,
    remainingLabel: String,
    endsAtLabel: String,
    statusLabel: String,
    showBackgroundHint: Boolean,
    onStop: () -> Unit,
    onRoute: (() -> Unit)?,
) {
    val separateActions = onRoute != null || LocalDensity.current.fontScale > 1.25f
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PersonAvatar(person = ownPerson, size = 40.dp, modifier = Modifier.clearAndSetSemantics {})
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Du teilst live",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = "$remainingLabel · bis $endsAtLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!separateActions) StopLiveButton(onStop)
        }
        if (separateActions) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onRoute != null) RouteButton(ownPerson.partner(), onRoute)
                StopLiveButton(onStop)
            }
        }
        Text(
            text = statusLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (showBackgroundHint) {
            Text(
                text = "Läuft auch bei gesperrtem Bildschirm. Mit Standort „Immer erlauben“ " +
                    "übersteht die Freigabe zusätzlich einen Neustart der App durch Android.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val CompactPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)

@Composable
private fun StopLiveButton(onStop: () -> Unit) {
    OutlinedButton(
        onClick = onStop,
        contentPadding = CompactPadding,
        modifier = Modifier.semantics { contentDescription = "Eigene Live-Freigabe beenden" },
    ) { Text("Beenden") }
}

@Composable
private fun RouteButton(partner: Person, onRoute: () -> Unit) {
    Button(
        onClick = onRoute,
        contentPadding = CompactPadding,
        colors = ButtonDefaults.buttonColors(
            containerColor = personSoftColor(partner),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Icon(painterResource(R.drawable.ic_map_route), contentDescription = null, modifier = Modifier.size(20.dp))
        Text("Route zu ${partner.displayName()}", modifier = Modifier.padding(start = 6.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NormalModeRow(ownPerson: Person, onStartRequest: () -> Unit, onRoute: (() -> Unit)?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Normalbetrieb · Dein Standort etwa alle 15 Min.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onRoute != null) RouteButton(ownPerson.partner(), onRoute)
            Button(
                onClick = onStartRequest,
                contentPadding = CompactPadding,
                colors = ButtonDefaults.buttonColors(
                    containerColor = personLabelColor(ownPerson),
                    contentColor = onAccentColor(),
                ),
            ) { Text("Live teilen") }
        }
    }
}

@Composable
private fun StartProblemRow(
    problem: LiveStartProblem,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column {
        Text(
            text = when (problem) {
                LiveStartProblem.MISSING_PRECISE_PERMISSION ->
                    "Für die Live-Freigabe braucht Selli den genauen Standort. Bitte in den " +
                        "App-Einstellungen „Genauen Standort verwenden“ erlauben."
                LiveStartProblem.NOT_CONFIGURED -> "Die Standortfreigabe ist noch nicht eingerichtet."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (problem == LiveStartProblem.MISSING_PRECISE_PERMISSION) {
                TextButton(onClick = onOpenSettings) { Text("Einstellungen") }
            }
            TextButton(onClick = onDismiss) { Text("OK") }
        }
    }
}

/** Kleiner „● LIVE“-Hinweis in der Personenfarbe. */
@Composable
fun LivePill(person: Person, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, color = personLabelColor(person), shape = CircleShape) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(onAccentColor(), CircleShape),
            )
            Text(text = "LIVE", style = MaterialTheme.typography.labelSmall, color = onAccentColor())
        }
    }
}

/**
 * Dauerauswahl beim Start. Der Akku-Hinweis steht bewusst hier und nicht erst in den
 * Einstellungen: die erhöhte Taktung kostet spürbar Akku und soll eine bewusste Wahl sein.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveShareDurationSheet(
    ownPerson: Person,
    onSelect: (LiveShareDuration) -> Unit,
    onDismiss: () -> Unit,
) {
    val partnerName = ownPerson.partner().displayName()
    // Voll aufgeklappt und scrollbar: auch auf kleinen Displays oder bei großer Schrift sind alle
    // acht Laufzeiten erreichbar.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .storyPaper()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StoryArt(StoryMotif.LOCATION, Modifier.size(44.dp))
                Text(
                    text = "Live-Standort teilen",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
            }
            Text(
                text = "$partnerName sieht deine Bewegung laufend auf der Karte. Selli misst dafür " +
                    "etwa alle 10 Sekunden per GPS — das braucht spürbar mehr Akku. Danach geht es " +
                    "automatisch zurück zum sparsamen Normalbetrieb.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Zwei Spalten in aufsteigender Reihenfolge: halbiert die Höhe gegenüber einer Liste.
            LiveShareDuration.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { duration ->
                        DurationTile(
                            duration = duration,
                            ownPerson = ownPerson,
                            onSelect = onSelect,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DurationTile(
    duration: LiveShareDuration,
    ownPerson: Person,
    onSelect: (LiveShareDuration) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 56.dp)
            .clickable(role = Role.Button) { onSelect(duration) },
        shape = RoundedCornerShape(16.dp),
        color = personSoftColor(ownPerson),
    ) {
        Box(contentAlignment = Alignment.CenterStart) {
            Text(
                text = duration.label(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            )
        }
    }
}

private fun OwnLiveShareState.statusLabel(partner: Person): String = when {
    published -> "Für ${partner.displayName()} sichtbar."
    syncError != null -> "Noch nicht für ${partner.displayName()} sichtbar — keine Verbindung, " +
        "Selli versucht es weiter."
    else -> "Wird für ${partner.displayName()} sichtbar gemacht …"
}

package com.prehmus.selli.ui.location

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.prehmus.selli.R
import com.prehmus.selli.domain.location.MapPlace
import com.prehmus.selli.domain.location.NearbyCategory
import com.prehmus.selli.domain.location.PartnerRoute
import com.prehmus.selli.domain.location.TravelMode
import com.prehmus.selli.domain.model.LocationFreshness
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.domain.model.PersonLocation
import com.prehmus.selli.domain.model.freshness
import com.prehmus.selli.domain.model.isImprecise
import com.prehmus.selli.ui.components.StoryArt
import com.prehmus.selli.ui.components.StoryMotif
import com.prehmus.selli.ui.components.storyPaper
import com.prehmus.selli.ui.theme.onAccentColor
import com.prehmus.selli.ui.theme.personLabelColor
import java.time.Instant

@Composable
internal fun PartnerRouteSheet(
    partner: Person,
    route: PartnerRoute?,
    now: Instant,
    checkedUrl: (PartnerRoute, TravelMode) -> String?,
    onOpen: (String) -> Boolean,
    onDismiss: () -> Unit,
) {
    MapActionSheet("Route zu ${partner.displayName()}", onOpen, onDismiss) { launch ->
        if (route == null) {
            Warning("Das Ziel ist gerade nicht verfügbar. Prüfe den Standort und die Anmeldung.")
        } else {
            Text(
                if (route.live) {
                    "Selli übergibt nur die letzten Zielkoordinaten. Auch bei Live-Freigabe bleibt das Ziel in Google Maps fest."
                } else {
                    "Selli übergibt nur die letzten Zielkoordinaten an Google Maps. Maps bestimmt den Startpunkt."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            RouteChoice(partner, onConfirm = { launch(checkedUrl(route, it)) }) {
                Measurement(route.location, now)
            }
        }
    }
}

@Composable
internal fun PlaceSheet(place: MapPlace, onOpen: (String) -> Boolean, onDismiss: () -> Unit) {
    MapActionSheet(place.name, onOpen, onDismiss) { launch ->
        OutlinedButton(onClick = { launch(place.detailsUrl()) }, modifier = Modifier.fillMaxWidth()) {
            Text("In Google Maps öffnen")
        }
        Text("Wie möchtest du hin?", style = MaterialTheme.typography.titleMedium)
        RouteChoice(onConfirm = { launch(place.mapsUrl(it)) })
    }
}

@Composable
internal fun NearbySheet(
    ownLocation: PersonLocation?,
    now: Instant,
    onZoom: () -> Unit,
    onOpen: (String) -> Boolean,
    onDismiss: () -> Unit,
) {
    MapActionSheet("In der Nähe", onOpen, onDismiss) { launch ->
        if (ownLocation != null) {
            Text("Dein letzter Standort", style = MaterialTheme.typography.titleMedium)
            Measurement(ownLocation, now)
            Button(onClick = onZoom, modifier = Modifier.fillMaxWidth()) {
                Text("Orte auf der Selli-Karte zeigen")
            }
            Text("Tippe auf der Karte auf einen Ort für Details und Routen.", style = MaterialTheme.typography.bodySmall)
        } else {
            Text("Dein Standort ist für den Kartenausschnitt gerade nicht verfügbar.")
        }
        Text(
            "In Google Maps suchen",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            "Wähle eine Kategorie für die Trefferliste. Google Maps bestimmt deine Umgebung selbst.",
            style = MaterialTheme.typography.bodyMedium,
        )
        NearbyCategory.entries.forEach { category ->
            val icon = when (category) {
                NearbyCategory.RESTAURANTS -> R.drawable.ic_map_food
                NearbyCategory.CAFES -> R.drawable.ic_map_cafe
                NearbyCategory.SIGHTS -> R.drawable.ic_map_sights
                NearbyCategory.PARKS -> R.drawable.ic_map_park
            }
            Surface(
                onClick = { launch(category.searchUrl()) },
                modifier = Modifier.semantics { role = Role.Button },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Text(category.label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    Icon(painterResource(R.drawable.ic_map_search), contentDescription = null, Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun Measurement(location: PersonLocation, now: Instant) {
    val warning = location.freshness(now) == LocationFreshness.STALE ||
        location.isImprecise() || location.accuracyMeters == null
    Text(
        "${location.markerLabel(now)} · ${location.routeAccuracyLabel()}",
        style = MaterialTheme.typography.titleSmall,
        color = if (warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.semantics { if (warning) liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun RouteChoice(
    partner: Person? = null,
    onConfirm: (TravelMode) -> Unit,
    beforeConfirm: @Composable () -> Unit = {},
) {
    var selected by remember { mutableStateOf(TravelMode.CAR) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 280.dp * LocalDensity.current.fontScale) 2 else 1
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TravelMode.entries.chunked(columns).forEach { modes ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    modes.forEach { mode ->
                        val (label, icon) = when (mode) {
                            TravelMode.CAR -> "Auto" to R.drawable.ic_map_car
                            TravelMode.WALK -> "Zu Fuß" to R.drawable.ic_map_walk
                            TravelMode.BIKE -> "Rad" to R.drawable.ic_map_bike
                            TravelMode.TRANSIT -> "ÖPNV" to R.drawable.ic_map_transit
                        }
                        val active = mode == selected
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(
                                Modifier.selectable(active, role = Role.RadioButton) { selected = mode }
                                    .heightIn(min = 52.dp).padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(painterResource(icon), contentDescription = null)
                                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                                RadioButton(selected = active, onClick = null)
                            }
                        }
                    }
                }
            }
        }
    }
    beforeConfirm()
    Button(
        onClick = { onConfirm(selected) },
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (partner == null) MaterialTheme.colorScheme.primary else personLabelColor(partner),
            contentColor = onAccentColor(),
        ),
    ) { Text("Route in Google Maps öffnen") }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MapActionSheet(
    title: String,
    onOpen: (String) -> Boolean,
    onDismiss: () -> Unit,
    content: @Composable ((String?) -> Unit) -> Unit,
) {
    var error by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().storyPaper().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StoryArt(StoryMotif.LOCATION, Modifier.size(48.dp))
                Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            }
            content { url ->
                when {
                    url == null -> error = "Der Standort hat sich geändert. Prüfe das Ziel noch einmal."
                    onOpen(url) -> onDismiss()
                    else -> error = "Google Maps konnte nicht geöffnet werden. Prüfe die Maps-App oder deinen Browser."
                }
            }
            error?.let { Warning(it) }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            ) { Text("Abbrechen") }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Warning(message: String) {
    val requester = remember { BringIntoViewRequester() }
    Text(
        message,
        modifier = Modifier.bringIntoViewRequester(requester).semantics { liveRegion = LiveRegionMode.Assertive },
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
    )
    LaunchedEffect(message) { requester.bringIntoView() }
}

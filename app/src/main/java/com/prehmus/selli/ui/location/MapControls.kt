package com.prehmus.selli.ui.location

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.prehmus.selli.R
import com.prehmus.selli.domain.location.CenterTarget
import com.prehmus.selli.domain.location.FollowSignal
import com.prehmus.selli.domain.location.FollowState
import com.prehmus.selli.domain.location.MapOrientationMode
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.ui.components.PersonAvatar
import com.prehmus.selli.ui.theme.personLabelColor
import com.prehmus.selli.ui.theme.personSoftColor

/** Mindestgröße für Tippziele auf der Karte. */
private val TouchTarget = 48.dp

/**
 * Drei klar beschriftete Einmal-Aktionen: „Ich“, die andere Person, „Beide“. Sie verschieben die
 * Kamera nur einmal — das dauerhafte Folgen läuft getrennt über die Live-Karte unten.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CenterActions(
    ownPerson: Person,
    onCenter: (CenterTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val partner = ownPerson.partner()
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 4.dp,
    ) {
        FlowRow(
            modifier = Modifier.padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            CenterAction(
                label = "Ich",
                description = "Karte auf meinen Standort zentrieren",
                onClick = { onCenter(CenterTarget.OWN) },
            ) { PersonAvatar(person = ownPerson, size = 24.dp) }
            CenterAction(
                label = partner.displayName(),
                description = "Karte auf den Standort von ${partner.displayName()} zentrieren",
                onClick = { onCenter(CenterTarget.PARTNER) },
            ) { PersonAvatar(person = partner, size = 24.dp) }
            CenterAction(
                label = "Beide",
                description = "Karte so zoomen, dass beide Standorte sichtbar sind",
                onClick = { onCenter(CenterTarget.BOTH) },
            ) {
                Box(modifier = Modifier.size(width = 36.dp, height = 24.dp)) {
                    PersonAvatar(person = ownPerson, size = 24.dp, modifier = Modifier.align(Alignment.CenterStart))
                    PersonAvatar(person = partner, size = 24.dp, modifier = Modifier.align(Alignment.CenterEnd))
                }
            }
        }
    }
}

@Composable
private fun CenterAction(
    label: String,
    description: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val target = Modifier
        .defaultMinSize(minHeight = TouchTarget, minWidth = TouchTarget)
        .clickable(role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) { contentDescription = description }
    if (LocalDensity.current.fontScale > 1.25f) {
        Column(
            target.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            icon()
            Text(label, style = MaterialTheme.typography.labelLarge, softWrap = false)
        }
    } else {
        Row(
            target.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            icon()
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * Kompass-Knopf wie bei Google Maps: die Nadel dreht sich mit der Karte, daneben steht der aktive
 * Modus; ein Tipp öffnet die Auswahl der drei Ausrichtungen.
 */
@Composable
fun OrientationControl(
    mode: MapOrientationMode,
    cameraBearing: () -> Float,
    headingKnown: Boolean,
    onSelect: (MapOrientationMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
        ) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = TouchTarget)
                    .clickable(role = Role.Button) { expanded = true }
                    .semantics(mergeDescendants = true) { contentDescription = mode.controlDescription() }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompassNeedle(bearing = cameraBearing)
                Text(text = mode.shortLabel(), style = MaterialTheme.typography.labelLarge)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            MapOrientationMode.entries.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = option.title(),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = option.description(headingKnown),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    leadingIcon = {
                        Text(
                            text = if (option == mode) "✓" else "",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.size(24.dp),
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                    modifier = Modifier.semantics {
                        contentDescription = "${option.title()}${if (option == mode) ", aktiv" else ""}"
                    },
                )
            }
        }
    }
}

/** Nadel: Nord-Spitze rot, Süd-Spitze grau; dreht gegen die Kartenausrichtung, zeigt also stets nach Norden. */
@Composable
private fun CompassNeedle(bearing: () -> Float, modifier: Modifier = Modifier) {
    val south = MaterialTheme.colorScheme.onSurfaceVariant
    val northColor = MaterialTheme.colorScheme.error
    Canvas(modifier = modifier.size(24.dp).graphicsLayer { rotationZ = -bearing() }) {
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(south, radius = c.x - 0.5.dp.toPx(), style = Stroke(width = 1.dp.toPx()))
        val halfWidth = size.width * 0.2f
        val north = Path().apply {
            moveTo(c.x, 0f)
            lineTo(c.x + halfWidth, c.y)
            lineTo(c.x - halfWidth, c.y)
            close()
        }
        val southPath = Path().apply {
            moveTo(c.x, size.height)
            lineTo(c.x + halfWidth, c.y)
            lineTo(c.x - halfWidth, c.y)
            close()
        }
        drawPath(southPath, south)
        drawPath(north, northColor)
    }
}

/**
 * Statuszeile des Folgemodus samt Aktionen. Pausiert die Karte (Verschieben oder Zentrieren auf
 * etwas anderes), steht „Fortsetzen“ direkt hier; ein veraltetes Signal wird benannt, statt eine
 * Bewegung vorzutäuschen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FollowStatusChip(
    follow: FollowState,
    signal: FollowSignal,
    onResume: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stale = !follow.paused && signal == FollowSignal.STALE
    Surface(
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(24.dp),
        color = if (follow.paused || stale) {
            MaterialTheme.colorScheme.surfaceVariant
        } else {
            personSoftColor(follow.person)
        },
        shadowElevation = 4.dp,
    ) {
        FlowRow(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!follow.paused && !stale) {
                Surface(
                    modifier = Modifier.align(Alignment.CenterVertically).size(8.dp),
                    shape = CircleShape,
                    color = personLabelColor(follow.person),
                ) {}
            }
            Text(
                text = followStatusText(follow.person, follow.paused, signal),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .padding(vertical = 8.dp),
            )
            val colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
            if (follow.paused) {
                TextButton(onClick = onResume, colors = colors) { Text("Fortsetzen") }
            }
            TextButton(
                onClick = onStop,
                colors = colors,
                modifier = Modifier.semantics { contentDescription = "Folgen beenden" },
            ) { Text("Beenden") }
        }
    }
}

/** Kurzer Hinweis, z. B. wenn eine Position noch fehlt. Verschwindet von selbst (siehe Screen). */
@Composable
fun MapNotice(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        shadowElevation = 4.dp,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.inverseOnSurface,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlaceControls(
    showPlaces: Boolean,
    onToggle: (Boolean) -> Unit,
    onNearby: () -> Unit,
    mapReady: Boolean,
) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
        FlowRow(horizontalArrangement = Arrangement.Center) {
            if (mapReady) {
                Row(
                    Modifier.defaultMinSize(minHeight = TouchTarget)
                        .toggleable(showPlaces, role = Role.Checkbox, onValueChange = onToggle)
                        .padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = showPlaces, onCheckedChange = null)
                    Text("Orte", style = MaterialTheme.typography.labelLarge)
                }
            }
            Row(
                Modifier.defaultMinSize(minHeight = TouchTarget)
                    .clickable(role = Role.Button, onClick = onNearby)
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_map_search), null, Modifier.size(20.dp))
                Text("In der Nähe", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

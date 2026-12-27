package com.prehmus.selli.ui.location

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.rememberUpdatedMarkerState
import com.prehmus.selli.R
import com.prehmus.selli.domain.location.CameraMove
import com.prehmus.selli.domain.location.GeoPoint
import com.prehmus.selli.domain.location.MapPlace
import com.prehmus.selli.domain.location.MapViewState
import com.prehmus.selli.domain.location.bearingDelta
import com.prehmus.selli.domain.location.fitCamera
import com.prehmus.selli.domain.location.normalizeBearing
import com.prehmus.selli.domain.model.LocationFreshness
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.domain.model.PersonLocation
import com.prehmus.selli.domain.model.freshness
import com.prehmus.selli.domain.model.isImprecise
import com.prehmus.selli.domain.model.isLiveSharing
import com.prehmus.selli.ui.components.StoryArt
import com.prehmus.selli.ui.components.StoryMotif
import com.prehmus.selli.ui.theme.onAccentColor
import com.prehmus.selli.ui.theme.personColor
import com.prehmus.selli.ui.theme.personLabelColor
import java.time.Instant
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject

private const val SINGLE_POINT_ZOOM = 12f
private const val ROTATION_GESTURE_THRESHOLD_DEGREES = 3.0
private val PAN_PAUSE_DISTANCE = 24.dp

/**
 * Die Karte im Selli-Look: warme, gedämpfte Kartenstile (hell/dunkel folgen dem System-Theme)
 * und je Person ein Marker mit dem gezeichneten Avatar-Gesicht in der Personenfarbe. Unter dem
 * Marker stehen Modus (LIVE) und das echte Messalter; veraltete Positionen werden entsättigt
 * beschriftet, ungenaue bekommen einen Genauigkeitskreis.
 *
 * Kamera: Zustand und Entscheidungen kommen aus der Domain ([viewState], [moveRequest]); diese
 * Funktion führt sie nur aus. Beim Folgen wird die Kamera pro Frame auf die animierte
 * Markerposition gesetzt — dieselbe lineare Bewegung wie der Marker, mit dem vom Nutzer
 * gewählten Zoom. Gesten pausieren das Folgen ([onUserPanned]) bzw. wechseln in den freien
 * Modus ([onUserRotated]). Die Kartenbedienung löst nie eine GPS-Messung aus.
 *
 * Bewusst nicht enthalten: kein Schalter für die Standortfreigabe, keine Entfernungsanzeige.
 */
@Composable
internal fun LocationMap(
    locations: List<PersonLocation>,
    now: Instant,
    viewState: MapViewState,
    moveRequest: MapMoveRequest?,
    cameraPositionState: CameraPositionState,
    onUserPanned: () -> Unit,
    onUserRotated: (Float) -> Unit,
    showPlaces: Boolean,
    onPlaceClick: (MapPlace) -> Unit,
    modifier: Modifier = Modifier,
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
) {
    val darkTheme = isSystemInDarkTheme()
    val context = LocalContext.current
    val density = LocalDensity.current
    val styleOptions = remember(darkTheme, showPlaces) {
        val resource = if (darkTheme) R.raw.map_style_selli_night else R.raw.map_style_selli
        val style = context.resources.openRawResource(resource).bufferedReader().use { it.readText() }
        MapStyleOptions(mapStyle(style, showPlaces))
    }
    var mapSize by remember { mutableStateOf(IntSize.Zero) }
    var hasFramedOnce by remember { mutableStateOf(false) }
    var gestureActive by remember { mutableStateOf(false) }
    var animating by remember { mutableStateOf(false) }
    val positions = remember { mutableMapOf<Person, AnimatedPosition>() }
    // Fortlaufender (nicht auf 0..360 begrenzter) Winkel, damit Drehungen den kürzesten Weg nehmen.
    val bearingAnim = remember { Animatable(viewState.bearing) }

    val currentViewState by rememberUpdatedState(viewState)
    val currentOnUserPanned by rememberUpdatedState(onUserPanned)
    val currentOnUserRotated by rememberUpdatedState(onUserRotated)
    val measured = mapSize.width > 0 && mapSize.height > 0
    val viewport = remember(mapSize, topPadding, bottomPadding, density) {
        with(density) {
            mapViewport(mapSize.width, mapSize.height, topPadding.roundToPx(), bottomPadding.roundToPx(), this.density)
        }
    }

    suspend fun animateCamera(target: LatLng, zoom: Float, bearing: Float, durationMs: Int) {
        animating = true
        try {
            try {
                cameraPositionState.animate(
                    CameraUpdateFactory.newCameraPosition(CameraPosition(target, zoom, 0f, bearing)),
                    durationMs,
                )
            } catch (cancelled: CancellationException) {
                // Eine Geste darf die Animation abbrechen; nur die eigene Abbrechung weiterreichen.
                currentCoroutineContext().ensureActive()
            }
            bearingAnim.snapTo(cameraPositionState.position.bearing)
        } finally {
            animating = false
        }
    }

    suspend fun fitBoth(points: List<GeoPoint>, bearing: Float) {
        if (points.size == 1) {
            val p = points.first()
            animateCamera(LatLng(p.latitude, p.longitude), SINGLE_POINT_ZOOM, bearing, 800)
            return
        }
        val fit = fitCamera(points, bearing.toDouble(), viewport.fit)
        animateCamera(LatLng(fit.center.latitude, fit.center.longitude), fit.zoom.toFloat(), bearing, 800)
    }

    // Nur EINMAL automatisch einpassen. Danach nie mehr von selbst: sonst reißt es dem Nutzer
    // die Karte bei jedem Positionsupdate unter den Fingern weg.
    LaunchedEffect(locations.isNotEmpty(), measured) {
        if (hasFramedOnce || locations.isEmpty() || !measured) return@LaunchedEffect
        hasFramedOnce = true
        fitBoth(locations.map { GeoPoint(it.latitude, it.longitude) }, currentViewState.bearing)
    }

    // Einmalige Bewegungen aus dem Zustandsautomaten (Zentrieren, Folgen starten, Ausrichten).
    LaunchedEffect(moveRequest?.id) {
        val request = moveRequest ?: return@LaunchedEffect
        if (!measured) return@LaunchedEffect
        val camera = cameraPositionState.position
        when (val move = request.move) {
            is CameraMove.Rotate -> {
                // Die Kamera selbst setzt der Frame-Treiber unten; hier läuft nur der Winkel.
                bearingAnim.snapTo(camera.bearing)
                val delta = bearingDelta(normalizeBearing(camera.bearing.toDouble()), move.bearing.toDouble())
                bearingAnim.animateTo(camera.bearing + delta.toFloat(), tween(durationMillis = 700))
            }
            is CameraMove.CenterOn -> animateCamera(
                target = LatLng(move.point.latitude, move.point.longitude),
                zoom = maxOf(camera.zoom, move.minZoom),
                bearing = move.bearing ?: camera.bearing,
                durationMs = 700,
            )
            is CameraMove.FitBoth -> fitBoth(
                points = listOf(move.first, move.second),
                bearing = move.bearing ?: camera.bearing,
            )
        }
    }

    // Folgen und weiches Drehen: pro Frame die Kamera auf die animierte Markerposition setzen.
    LaunchedEffect(Unit) {
        snapshotFlow {
            val follow = currentViewState.follow?.takeIf { !it.paused }
            val followPosition = follow?.let { positions[it.person]?.value }
            FrameInput(followPosition, bearingAnim.value, bearingAnim.isRunning, gestureActive || animating)
        }.collect { input ->
            if (input.busy || (input.followPosition == null && !input.rotating)) return@collect
            val camera = cameraPositionState.position
            cameraPositionState.move(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition(
                        input.followPosition ?: camera.target,
                        camera.zoom,
                        0f,
                        normalizeBearing(input.bearing.toDouble()).toFloat(),
                    ),
                ),
            )
        }
    }

    // Gesten erkennen: Drehen -> freier Modus; Verschieben weg vom verfolgten Marker -> Folgen pausiert.
    LaunchedEffect(cameraPositionState) {
        snapshotFlow { cameraPositionState.isMoving to cameraPositionState.cameraMoveStartedReason }
            .collect { (moving, reason) ->
                if (moving && reason == CameraMoveStartedReason.GESTURE) {
                    gestureActive = true
                } else if (!moving && gestureActive) {
                    // Erst entscheiden, dann freigeben: solange `gestureActive` gilt, zieht der
                    // Frame-Treiber die Kamera nicht auf den verfolgten Marker zurück — sonst wäre
                    // die Verschiebung weg, bevor sie als Pause erkannt wird.
                    val camera = cameraPositionState.position
                    val shown = normalizeBearing(bearingAnim.value.toDouble())
                    val rotated = abs(bearingDelta(shown, camera.bearing.toDouble())) >=
                        ROTATION_GESTURE_THRESHOLD_DEGREES
                    if (rotated) currentOnUserRotated(camera.bearing)
                    val follow = currentViewState.follow?.takeIf { !it.paused }
                    val projection = cameraPositionState.projection
                    val markerPosition = follow?.let { positions[it.person]?.value }
                    if (projection != null && markerPosition != null) {
                        val marker = projection.toScreenLocation(markerPosition)
                        val center = projection.toScreenLocation(camera.target)
                        val distance = hypot((marker.x - center.x).toDouble(), (marker.y - center.y).toDouble())
                        if (distance > with(density) { PAN_PAUSE_DISTANCE.toPx() }) currentOnUserPanned()
                    }
                    bearingAnim.snapTo(camera.bearing)
                    gestureActive = false
                }
            }
    }

    GoogleMap(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { mapSize = it },
        cameraPositionState = cameraPositionState,
        contentPadding = with(density) {
            PaddingValues(top = viewport.topPx.toDp(), bottom = viewport.bottomPx.toDp())
        },
        properties = MapProperties(mapStyleOptions = styleOptions),
        onPOIClick = { poi ->
            if (showPlaces && poi.name.isNotBlank() && poi.placeId.isNotBlank()) {
                onPlaceClick(MapPlace(poi.name, poi.placeId, GeoPoint(poi.latLng.latitude, poi.latLng.longitude)))
            }
        },
        uiSettings = MapUiSettings(
            zoomControlsEnabled = false,
            mapToolbarEnabled = false,
            // Eigener Kompass-Knopf mit Modusauswahl statt des Standard-Kompasses.
            compassEnabled = false,
            rotationGesturesEnabled = true,
        ),
    ) {
        locations.forEach { location ->
            key(location.person) {
                val target = LatLng(location.latitude, location.longitude)
                val position = positions.getOrPut(location.person) { AnimatedPosition(target) }
                LaunchedEffect(target) { position.moveTo(target) }
                PersonMarker(location = location, now = now, position = position.value)
            }
        }
    }
}

internal fun mapStyle(style: String, showPlaces: Boolean): String {
    if (showPlaces) return style
    // Letzte Regel gewinnt. Parkflächen und die Tag-/Nachtfarben bleiben erhalten.
    val hidePlaces = JSONObject("""{"featureType":"poi","elementType":"labels","stylers":[{"visibility":"off"}]}""")
    return JSONArray(style).put(hidePlaces).toString()
}

private data class FrameInput(
    val followPosition: LatLng?,
    val bearing: Float,
    val rotating: Boolean,
    val busy: Boolean,
)

/**
 * Marker als Compose-Inhalt (`MarkerComposable`) statt als vorgerendertes Bitmap — so lässt
 * sich das fertige Pin-Asset direkt zeichnen, ohne BitmapDescriptor-Umweg.
 *
 * Der Anker sitzt bei 0,92 statt 1,0: die Pin-Spitze der Illustration liegt knapp über dem
 * unteren Bildrand (darunter ist der Schlagschatten).
 */
@Composable
private fun PersonMarker(location: PersonLocation, now: Instant, position: LatLng) {
    val animated = position
    // rememberUpdatedMarkerState zieht die Position selbst nach, sobald sich `animated` ändert.
    val markerState = rememberUpdatedMarkerState(position = animated)

    val freshness = location.freshness(now)
    val label = location.markerLabel(now)
    val imprecision = location.imprecisionLabel()
    val live = location.isLiveSharing(now)
    val color = personColor(location.person)

    // Genauigkeitskreis nur bei ungenauen Messungen: dort ist der Pin allein irreführend genau.
    val accuracy = location.accuracyMeters
    if (accuracy != null && location.isImprecise()) {
        Circle(
            center = animated,
            radius = accuracy,
            fillColor = color.copy(alpha = 0.12f),
            strokeColor = color.copy(alpha = 0.45f),
            strokeWidth = 2f,
        )
    }

    MarkerComposable(
        // MarkerComposable rendert nur bei geänderten Keys neu — die Beschriftung gehört dazu.
        keys = arrayOf(location.person, freshness, label, imprecision.orEmpty(), live),
        state = markerState,
        anchor = Offset(0.5f, 0.92f),
        title = location.person.displayName(),
        // Modus/Alter stehen sonst nur im Marker-Bitmap und wären für TalkBack unerreichbar.
        snippet = listOfNotNull(label, imprecision).joinToString(" · "),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(
                    if (location.person == Person.MELLI) {
                        R.drawable.location_pin_melli
                    } else {
                        R.drawable.location_pin_basti
                    },
                ),
                contentDescription = null,
                modifier = Modifier.size(64.dp),
            )
            FreshnessBadge(
                person = location.person,
                stale = freshness == LocationFreshness.STALE,
                label = label,
                imprecision = imprecision,
            )
        }
    }
}

/**
 * „LIVE · vor 10 s“ / „vor 8 Min.“ / „veraltet · vor 2 Std.“ — Alter statt Entfernung.
 * Veraltete Angaben stehen bewusst nicht in der kräftigen Personenfarbe, damit eine alte
 * Position nicht wie eine aktuelle wirkt.
 */
@Composable
private fun FreshnessBadge(
    person: Person,
    stale: Boolean,
    label: String,
    imprecision: String?,
) {
    Surface(
        color = if (stale) MaterialTheme.colorScheme.surfaceVariant else personLabelColor(person),
        shape = CircleShape,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val textColor = if (stale) MaterialTheme.colorScheme.onSurface else onAccentColor()
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = textColor)
            if (imprecision != null) {
                Text(text = imprecision, style = MaterialTheme.typography.labelSmall, color = textColor)
            }
        }
    }
}

/**
 * Weicher Positionswechsel über 1,2 s. **Linear** statt mit Easing: eine Autofahrt verläuft
 * gleichmäßig, ein Ease-in-out würde an jedem Datenpunkt ein Bremsen und Anfahren
 * vortäuschen, das es nicht gibt.
 *
 * Interpoliert in `Double` (nicht über einen `TwoWayConverter` auf `AnimationVector2D`), weil
 * `Float` bei Geokoordinaten nur ~1 m Auflösung hat. Startet bei einer neuen Position von der
 * aktuell angezeigten Stelle, damit auch eine unterbrochene Animation nicht springt. Marker und
 * Kamera-Folgen lesen denselben Wert und bewegen sich dadurch exakt synchron.
 */
@Stable
private class AnimatedPosition(initial: LatLng) {
    private var from by mutableStateOf(initial)
    private var to by mutableStateOf(initial)
    private val progress = Animatable(1f)

    val value: LatLng
        get() {
            val fraction = progress.value.toDouble()
            return LatLng(
                from.latitude + (to.latitude - from.latitude) * fraction,
                from.longitude + (to.longitude - from.longitude) * fraction,
            )
        }

    suspend fun moveTo(target: LatLng) {
        if (target == to) return
        from = value
        to = target
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis = 1_200, easing = LinearEasing))
    }
}

/** Ruhiger Hinweis, wenn noch keine Position vorliegt — statt einer leeren grauen Fläche. */
@Composable
fun LocationEmptyHint(message: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(modifier = Modifier.size(136.dp)) {
                Image(
                    painter = painterResource(R.drawable.mascot_pondering),
                    contentDescription = null,
                    modifier = Modifier.align(Alignment.CenterStart).size(112.dp),
                )
                StoryArt(StoryMotif.LOCATION, Modifier.align(Alignment.BottomEnd).size(44.dp))
            }
            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
    }
}

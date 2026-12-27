package com.prehmus.selli.ui.location

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.rememberCameraPositionState
import com.prehmus.selli.data.location.SelliLocationService
import com.prehmus.selli.domain.location.MapPlace
import com.prehmus.selli.domain.location.MapViewContext
import com.prehmus.selli.domain.location.MapViewEvent
import com.prehmus.selli.domain.location.followSignal
import com.prehmus.selli.domain.location.validAt
import com.prehmus.selli.domain.model.CloudAccessState
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.domain.model.isLiveSharing
import com.prehmus.selli.ui.components.CloudInitialLoading
import com.prehmus.selli.ui.components.CloudIssueBanner
import com.prehmus.selli.ui.components.CloudLoadFailedState
import com.prehmus.selli.ui.components.CloudReconfirmUi
import com.prehmus.selli.ui.components.storyPaper
import java.time.Instant
import kotlinx.coroutines.delay

private sealed interface LocationSheet {
    data object Route : LocationSheet
    data object Nearby : LocationSheet
    data object Duration : LocationSheet
    data class Place(val place: MapPlace) : LocationSheet
}

/**
 * Der Standort-Tab: Karte mit beiden Positionen, darüber die Berechtigungsführung.
 *
 * Die eigene Position erfasst der Foreground-Service; dieser Screen startet ihn, sobald die
 * Vordergrund-Berechtigung vorliegt. Es gibt bewusst keinen Ein/Aus-Schalter für den sparsamen
 * Normalbetrieb — die Freigabe ist Teil des Funktionsversprechens der App. Zusätzlich lässt
 * sich unten eine befristete Live-Freigabe starten und vorzeitig beenden.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocationScreen(
    viewModel: LocationViewModel,
    ownPerson: Person,
    reconfirm: CloudReconfirmUi,
    onReconfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsState()
    val access by viewModel.accessState.collectAsState()
    val context = LocalContext.current

    // Der Systemdialog und die Systemeinstellungen laufen außerhalb der Komposition — der
    // Berechtigungsstand wird deshalb bei jedem Zurückkommen in den Vordergrund neu gelesen,
    // nicht nur einmal beim Aufbau.
    var permissionStep by remember { mutableStateOf(context.locationPermissionStep()) }
    LifecycleResumeEffect(Unit) {
        permissionStep = context.locationPermissionStep()
        onPauseOrDispose { }
    }

    // Tracking läuft, sobald die Vordergrund-Freigabe da ist. Die Hintergrund-Freigabe macht es
    // nur zuverlässiger, ist aber keine Voraussetzung.
    LaunchedEffect(permissionStep, uiState.isConfigured) {
        if (uiState.isConfigured && context.hasForegroundLocationPermission()) {
            SelliLocationService.start(context)
        }
    }

    // Tick für Messalter und Restzeit: während irgendeiner Live-Freigabe alle 5 s (Sekunden-
    // Angaben, Ablauf ohne Verzögerung), sonst alle 30 s für „vor 8 Min.“ und „veraltet“.
    var now by remember { mutableStateOf(Instant.now()) }
    val anyOwnShare = uiState.ownLiveShare.share.validAt(now) != null
    val anyLive = anyOwnShare || uiState.locations.any { it.isLiveSharing(now) }
    var sheet by remember(ownPerson, viewModel) { mutableStateOf<LocationSheet?>(null) }
    val showRoute = sheet == LocationSheet.Route
    LaunchedEffect(anyLive, showRoute) {
        while (true) {
            now = Instant.now()
            delay(if (anyLive || showRoute) 5_000 else 30_000)
        }
    }
    // Eine neue Messung kann jünger als der letzte Uhr-Tick sein.
    val routeTime = remember(uiState.locations, now, sheet) { Instant.now() }
    val route = uiState.partnerRoute(ownPerson, access, routeTime)?.takeUnless { reconfirm.isRunning }
    val ownLocation = uiState.locations.singleOrNull { it.person == ownPerson && it.updatedAt <= routeTime }
        ?.takeIf { access == CloudAccessState.CONNECTED && uiState.loadIssue == null && !reconfirm.isRunning }

    // Kartenzustand: Folgen, Ausrichtung, Zentrieren. Die Entscheidungen trifft die Domain; die
    // Kamera liegt hier, damit der Kompass-Knopf ihre Drehung live lesen kann.
    val mapHolder = rememberMapViewHolder()
    val mapState = mapHolder.state
    val cameraPositionState = rememberCameraPositionState {
        // Startausschnitt zwischen Kassel und Osnabrück – wird beim ersten Datensatz ersetzt.
        position = CameraPosition(LatLng(51.7, 9.2), 7f, 0f, mapState.bearing)
    }
    val mapContext = MapViewContext(uiState.locations, now, ownPerson)
    val currentMapContext by rememberUpdatedState(mapContext)
    LaunchedEffect(uiState.locations, now) {
        mapHolder.dispatch(MapViewEvent.DataChanged, currentMapContext)
    }
    val mapNotice = mapHolder.notice
    LaunchedEffect(mapNotice?.id) {
        val id = mapNotice?.id ?: return@LaunchedEffect
        delay(4_000)
        mapHolder.clearNotice(id)
    }
    val followedLocation = mapState.follow?.let { follow ->
        uiState.locations.firstOrNull { it.person == follow.person }
    }
    val headingSubject = mapState.follow?.person ?: ownPerson
    val mapReady = uiState.isConfigured && uiState.hasLoaded && uiState.locations.isNotEmpty()
    // Die Kamera zentriert zwischen den beiden tatsächlich sichtbaren Bedienbereichen.
    var topOverlayPx by remember { mutableIntStateOf(0) }
    var bottomOverlayPx by remember { mutableIntStateOf(0) }
    val topOverlay = with(LocalDensity.current) { topOverlayPx.toDp() }
    val bottomOverlay = with(LocalDensity.current) { bottomOverlayPx.toDp() }

    val loadIssue = uiState.loadIssue
    BoxWithConstraints(modifier = modifier.fillMaxSize().storyPaper()) {
        val topLimit = (maxHeight - bottomOverlay - 68.dp).coerceAtLeast(64.dp)
        val statusArea = Modifier.fillMaxSize().padding(bottom = bottomOverlay)
        when {
            !uiState.isConfigured -> LocationEmptyHint(
                message = "Standortfreigabe ist noch nicht eingerichtet",
                modifier = statusArea,
            )
            // Noch nie erfolgreich geladen: Fehler bzw. Laden zeigen, nicht „keine Position".
            !uiState.hasLoaded && loadIssue != null -> CloudLoadFailedState(
                issue = loadIssue,
                subject = "Standorte",
                reconfirm = reconfirm,
                onRetry = viewModel::retry,
                onReconfirm = onReconfirm,
                modifier = statusArea,
            )
            !uiState.hasLoaded -> CloudInitialLoading(
                subject = "Standorte",
                modifier = statusArea,
            )
            uiState.locations.isEmpty() -> LocationEmptyHint(
                message = "Noch keine Position bekannt",
                modifier = statusArea,
            )
            else -> LocationMap(
                locations = uiState.locations,
                now = now,
                viewState = mapState,
                moveRequest = mapHolder.move,
                cameraPositionState = cameraPositionState,
                onUserPanned = { mapHolder.dispatch(MapViewEvent.UserPanned, currentMapContext) },
                onUserRotated = { bearing ->
                    mapHolder.dispatch(MapViewEvent.UserRotated(bearing), currentMapContext)
                },
                showPlaces = mapHolder.showPlaces,
                onPlaceClick = { place -> sheet = LocationSheet.Place(place) },
                topPadding = minOf(topOverlay, topLimit),
                bottomPadding = bottomOverlay,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Oben: Fehlerhinweis (bekannte Positionen bleiben auf der Karte, der Hinweis erklärt nur, warum
        // sie gerade nicht frisch sind), darunter Zentrieren/Ausrichtung, Folgestatus und Kurzhinweise.
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .onSizeChanged { topOverlayPx = it.height }
                // Auch im Querformat einen Streifen für Kartengesten und Ortsauswahl freihalten.
                .heightIn(max = topLimit)
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (uiState.hasLoaded && loadIssue != null) {
                CloudIssueBanner(
                    issue = loadIssue,
                    subject = "Standorte",
                    reconfirm = reconfirm,
                    onRetry = viewModel::retry,
                    onReconfirm = onReconfirm,
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (mapReady) {
                    CenterActions(
                        ownPerson = ownPerson,
                        onCenter = { target ->
                            mapHolder.dispatch(MapViewEvent.CenterRequested(target), currentMapContext)
                        },
                    )
                    OrientationControl(
                        mode = mapState.orientation,
                        cameraBearing = { cameraPositionState.position.bearing },
                        headingKnown = mapState.headings[headingSubject]?.bearingDegrees != null,
                        onSelect = { mode ->
                            mapHolder.dispatch(MapViewEvent.OrientationSelected(mode), currentMapContext)
                        },
                    )
                }
                PlaceControls(
                    showPlaces = mapHolder.showPlaces,
                    onToggle = mapHolder::displayPlaces,
                    onNearby = { sheet = LocationSheet.Nearby },
                    mapReady = mapReady,
                )
            }
            if (mapReady) {
                val follow = mapState.follow
                if (follow != null && followedLocation != null) {
                    FollowStatusChip(
                        follow = follow,
                        signal = followSignal(followedLocation, now),
                        onResume = { mapHolder.dispatch(MapViewEvent.FollowResumed, currentMapContext) },
                        onStop = { mapHolder.dispatch(MapViewEvent.FollowStopped, currentMapContext) },
                    )
                }
                if (mapNotice != null) {
                    MapNotice(text = mapNotice.notice.message(ownPerson, mapNotice.subject))
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .onSizeChanged { bottomOverlayPx = it.height }
                .heightIn(max = minOf(maxHeight * 0.6f, (maxHeight - 112.dp).coerceAtLeast(48.dp)))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = if (maxHeight < 360.dp) 6.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (uiState.isConfigured && permissionStep != LocationPermissionStep.GRANTED) {
                LocationPermissionCard(
                    step = permissionStep,
                    onGranted = { permissionStep = context.locationPermissionStep() },
                )
            }
            // Eine laufende eigene Freigabe bleibt beendbar, auch wenn die Karte gerade nicht lädt.
            if (uiState.isConfigured && (uiState.hasLoaded || anyOwnShare)) {
                LiveSharePanel(
                    ownPerson = ownPerson,
                    ownState = uiState.ownLiveShare,
                    locations = uiState.locations,
                    now = now,
                    follow = mapState.follow,
                    onFollow = { person ->
                        mapHolder.dispatch(MapViewEvent.FollowRequested(person), currentMapContext)
                    },
                    onResumeFollow = { mapHolder.dispatch(MapViewEvent.FollowResumed, currentMapContext) },
                    onStopFollow = { mapHolder.dispatch(MapViewEvent.FollowStopped, currentMapContext) },
                    startProblem = uiState.liveStartProblem,
                    showBackgroundHint = permissionStep == LocationPermissionStep.BACKGROUND,
                    onStartRequest = { sheet = LocationSheet.Duration },
                    onRoute = route?.let { { sheet = LocationSheet.Route } },
                    onStop = viewModel::stopLiveShare,
                    onDismissProblem = viewModel::dismissLiveStartProblem,
                    onOpenSettings = context::openAppSettings,
                )
            }
        }
    }

    val open: (String) -> Boolean = { openMaps(context, it) }
    val dismiss: () -> Unit = { sheet = null }
    when (val current = sheet) {
        LocationSheet.Route -> PartnerRouteSheet(
            partner = ownPerson.partner(),
            route = route,
            now = routeTime,
            checkedUrl = { shown, mode ->
                viewModel.checkedRouteUrl(ownPerson, shown, mode, Instant.now())
            },
            onOpen = open,
            onDismiss = dismiss,
        )
        LocationSheet.Nearby -> NearbySheet(
            ownLocation = ownLocation,
            now = routeTime,
            onZoom = {
                val latest = viewModel.uiState.value
                val available = latest.loadIssue == null && viewModel.accessState.value == CloudAccessState.CONNECTED
                val locations = if (available) latest.locations else emptyList()
                mapHolder.dispatch(MapViewEvent.NearbyRequested, MapViewContext(locations, Instant.now(), ownPerson))
                dismiss()
            },
            onOpen = open,
            onDismiss = dismiss,
        )
        is LocationSheet.Place -> PlaceSheet(current.place, open, dismiss)
        LocationSheet.Duration -> LiveShareDurationSheet(
            ownPerson = ownPerson,
            onSelect = { duration ->
                dismiss()
                viewModel.startLiveShare(duration)
            },
            onDismiss = dismiss,
        )
        null -> Unit
    }
}

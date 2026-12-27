package com.prehmus.selli.ui.location

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.prehmus.selli.domain.location.CameraMove
import com.prehmus.selli.domain.location.MapViewContext
import com.prehmus.selli.domain.location.MapViewEvent
import com.prehmus.selli.domain.location.MapViewNotice
import com.prehmus.selli.domain.location.MapViewState
import com.prehmus.selli.domain.location.reduce
import com.prehmus.selli.domain.location.restoredMapViewState
import com.prehmus.selli.domain.model.Person

/** Eine einmalige Kamerabewegung; [id] unterscheidet zwei gleich aussehende Aufträge. */
data class MapMoveRequest(val id: Long, val move: CameraMove)

/** Hinweis samt der Person, auf die er sich bezieht (für den Text). */
data class MapNoticeUi(val id: Long, val notice: MapViewNotice, val subject: Person?)

/**
 * Hält den Kartenzustand der Standort-Ansicht: der Zustandsautomat aus der Domain entscheidet,
 * dieser Halter führt ihn aus, merkt sich Modus und freie Ausrichtung dauerhaft und reicht
 * einmalige Kamerabewegungen und Hinweise an die UI weiter.
 */
@Stable
class MapViewHolder(private val preferences: MapViewStore) {
    var showPlaces by mutableStateOf(preferences.showPlaces)
        private set

    fun displayPlaces(visible: Boolean) {
        showPlaces = visible
        preferences.showPlaces = visible
    }

    var state by mutableStateOf(restoredMapViewState(preferences.orientation, preferences.freeBearing))
        private set

    var move by mutableStateOf<MapMoveRequest?>(null)
        private set

    var notice by mutableStateOf<MapNoticeUi?>(null)
        private set

    private var sequence = 0L

    fun dispatch(event: MapViewEvent, context: MapViewContext) {
        val previous = state
        val update = previous.reduce(event, context)
        state = update.state
        if (event == MapViewEvent.NearbyRequested && update.move != null) displayPlaces(true)
        update.move?.let { move = MapMoveRequest(++sequence, it) }
        update.notice?.let { notice = MapNoticeUi(++sequence, it, noticeSubject(event, previous, it, context)) }
        if (update.state.orientation != previous.orientation || update.state.freeBearing != previous.freeBearing) {
            preferences.save(update.state.orientation, update.state.freeBearing)
        }
    }

    fun clearNotice(id: Long) {
        if (notice?.id == id) notice = null
    }

    private fun noticeSubject(
        event: MapViewEvent,
        previous: MapViewState,
        notice: MapViewNotice,
        context: MapViewContext,
    ): Person? = when (notice) {
        MapViewNotice.OWN_POSITION_UNKNOWN -> context.ownPerson
        MapViewNotice.PARTNER_POSITION_UNKNOWN -> context.ownPerson.partner()
        MapViewNotice.FOLLOW_NOT_AVAILABLE -> (event as? MapViewEvent.FollowRequested)?.person
        MapViewNotice.FOLLOW_ENDED -> previous.follow?.person
    }
}

@Composable
fun rememberMapViewHolder(): MapViewHolder {
    val context = LocalContext.current
    return remember { MapViewHolder(MapViewPreferences.from(context)) }
}

package com.prehmus.selli.domain.location

import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.domain.model.PersonLocation
import com.prehmus.selli.domain.model.isLiveSharing
import com.prehmus.selli.domain.model.measurementAge
import java.time.Duration
import java.time.Instant
import kotlin.math.abs

enum class MapOrientationMode { FREE, NORTH_UP, HEADING_UP }
enum class CenterTarget { OWN, PARTNER, BOTH }
const val HEADING_APPLY_THRESHOLD_DEGREES = 8.0

data class FollowState(val person: Person, val paused: Boolean = false)

data class MapViewState(
    val orientation: MapOrientationMode = MapOrientationMode.FREE,
    val bearing: Float = 0f,
    val freeBearing: Float = 0f,
    val follow: FollowState? = null,
    val headings: Map<Person, HeadingState> = emptyMap(),
)

/** Nach einem Neustart beginnen feste Ausrichtungsmodi zunächst im Norden. */
fun restoredMapViewState(orientation: MapOrientationMode, freeBearing: Float): MapViewState {
    val normalized = freeBearing.toDouble().asMapBearing()
    return MapViewState(orientation, if (orientation == MapOrientationMode.FREE) normalized else 0f, normalized)
}

data class MapViewContext(val locations: List<PersonLocation>, val now: Instant, val ownPerson: Person)

sealed interface MapViewEvent {
    data object DataChanged : MapViewEvent
    data object NearbyRequested : MapViewEvent
    data class FollowRequested(val person: Person) : MapViewEvent
    data object FollowResumed : MapViewEvent
    data object FollowStopped : MapViewEvent
    data object UserPanned : MapViewEvent
    data class UserRotated(val bearing: Float) : MapViewEvent
    data class OrientationSelected(val mode: MapOrientationMode) : MapViewEvent
    data class CenterRequested(val target: CenterTarget) : MapViewEvent
}

sealed interface CameraMove {
    /** Zentriert ohne Zoomänderung; null behält die aktuelle Ausrichtung bei. */
    data class CenterOn(val point: GeoPoint, val bearing: Float?, val minZoom: Float = 0f) : CameraMove
    /** Zeigt beide Punkte; null behält die aktuelle Ausrichtung bei. */
    data class FitBoth(val first: GeoPoint, val second: GeoPoint, val bearing: Float?) : CameraMove
    /** Ändert nur die Ausrichtung, Mittelpunkt und Zoom bleiben erhalten. */
    data class Rotate(val bearing: Float) : CameraMove
}

enum class MapViewNotice { OWN_POSITION_UNKNOWN, PARTNER_POSITION_UNKNOWN, FOLLOW_NOT_AVAILABLE, FOLLOW_ENDED }

data class MapViewUpdate(
    val state: MapViewState,
    val move: CameraMove? = null,
    val notice: MapViewNotice? = null,
)

fun MapViewState.reduce(event: MapViewEvent, context: MapViewContext): MapViewUpdate = when (event) {
    MapViewEvent.DataChanged -> {
        val updatedHeadings = headings.toMutableMap()
        context.locations.sortedBy { it.updatedAt }.forEach { location ->
            updatedHeadings[location.person] = (updatedHeadings[location.person] ?: HeadingState()).withFix(location)
        }
        val ended = follow != null && context.liveLocation(follow.person) == null
        val updated = copy(headings = updatedHeadings, follow = if (ended) null else follow)
        val direction = updated.referenceHeading(context)
        val notice = if (ended) MapViewNotice.FOLLOW_ENDED else null
        if (orientation == MapOrientationMode.HEADING_UP && direction != null &&
            abs(bearingDelta(bearing.toDouble(), direction)) >= HEADING_APPLY_THRESHOLD_DEGREES
        ) {
            val target = direction.asMapBearing()
            MapViewUpdate(updated.copy(bearing = target), CameraMove.Rotate(target), notice)
        } else {
            MapViewUpdate(updated, notice = notice)
        }
    }
    is MapViewEvent.FollowRequested -> {
        val location = context.liveLocation(event.person)
        if (location == null) {
            MapViewUpdate(this, notice = MapViewNotice.FOLLOW_NOT_AVAILABLE)
        } else {
            copy(follow = FollowState(event.person)).centerOn(location, context)
        }
    }
    MapViewEvent.FollowResumed -> {
        if (follow == null || !follow.paused) {
            MapViewUpdate(this)
        } else {
            val location = context.liveLocation(follow.person)
            if (location == null) {
                MapViewUpdate(copy(follow = null), notice = MapViewNotice.FOLLOW_ENDED)
            } else {
                copy(follow = follow.copy(paused = false)).centerOn(location, context)
            }
        }
    }
    MapViewEvent.FollowStopped -> MapViewUpdate(copy(follow = null))
    MapViewEvent.UserPanned -> MapViewUpdate(copy(follow = follow?.copy(paused = true)))
    is MapViewEvent.UserRotated -> {
        val normalized = event.bearing.toDouble().asMapBearing()
        MapViewUpdate(copy(orientation = MapOrientationMode.FREE, bearing = normalized, freeBearing = normalized))
    }
    is MapViewEvent.OrientationSelected -> {
        val selected = copy(orientation = event.mode)
        when (event.mode) {
            MapOrientationMode.FREE -> MapViewUpdate(selected.copy(freeBearing = bearing))
            MapOrientationMode.NORTH_UP -> MapViewUpdate(
                selected.copy(bearing = 0f),
                if (bearing != 0f) CameraMove.Rotate(0f) else null,
            )
            MapOrientationMode.HEADING_UP -> {
                val target = selected.modeBearing(context)!!
                val move = if (abs(bearingDelta(bearing.toDouble(), target.toDouble())) >= 1.0) {
                    CameraMove.Rotate(target)
                } else {
                    null
                }
                MapViewUpdate(selected.copy(bearing = target), move)
            }
        }
    }
    MapViewEvent.NearbyRequested -> {
        val own = context.locations.singleOrNull { it.person == context.ownPerson }
        if (own == null || !own.hasValidCoordinates() || own.updatedAt > context.now) {
            MapViewUpdate(this, notice = MapViewNotice.OWN_POSITION_UNKNOWN)
        } else {
            val paused = copy(follow = follow?.copy(paused = true))
            MapViewUpdate(paused, CameraMove.CenterOn(own.point(), null, minZoom = 16f))
        }
    }
    is MapViewEvent.CenterRequested -> centerRequested(event.target, context)
}

private fun MapViewState.centerRequested(target: CenterTarget, context: MapViewContext): MapViewUpdate {
    val own = context.locations.firstOrNull { it.person == context.ownPerson }
    val partner = context.locations.firstOrNull { it.person != context.ownPerson }
    val modeBearing = modeBearing(context)
    val move = when (target) {
        CenterTarget.OWN -> own?.let { CameraMove.CenterOn(it.point(), modeBearing) }
        CenterTarget.PARTNER -> partner?.let { CameraMove.CenterOn(it.point(), modeBearing) }
        CenterTarget.BOTH -> when {
            own != null && partner != null -> CameraMove.FitBoth(own.point(), partner.point(), modeBearing)
            own != null -> CameraMove.CenterOn(own.point(), modeBearing)
            partner != null -> CameraMove.CenterOn(partner.point(), modeBearing)
            else -> null
        }
    }
    val notice = when {
        target != CenterTarget.PARTNER && own == null -> MapViewNotice.OWN_POSITION_UNKNOWN
        target != CenterTarget.OWN && partner == null -> MapViewNotice.PARTNER_POSITION_UNKNOWN
        else -> null
    }
    // Nur eine tatsächlich beauftragte Kamerabewegung kann dem Folgen widersprechen.
    val conflicts = when (target) {
        CenterTarget.BOTH -> true
        CenterTarget.OWN -> follow?.person != context.ownPerson
        CenterTarget.PARTNER -> follow?.person == context.ownPerson
    }
    val updated = if (move != null) {
        copy(
            bearing = modeBearing ?: bearing,
            follow = if (conflicts) follow?.copy(paused = true) else follow,
        )
    } else {
        this
    }
    return MapViewUpdate(updated, move, notice)
}

private fun MapViewState.centerOn(location: PersonLocation, context: MapViewContext): MapViewUpdate {
    val target = modeBearing(context)
    return MapViewUpdate(copy(bearing = target ?: bearing), CameraMove.CenterOn(location.point(), target))
}

private fun MapViewContext.liveLocation(person: Person): PersonLocation? =
    locations.firstOrNull { it.person == person && it.isLiveSharing(now) }

private fun PersonLocation.point(): GeoPoint = GeoPoint(latitude, longitude)

private fun MapViewState.referenceHeading(context: MapViewContext): Double? =
    headings[follow?.person ?: context.ownPerson]?.bearingDegrees

private fun MapViewState.modeBearing(context: MapViewContext): Float? = when (orientation) {
    MapOrientationMode.FREE -> null
    MapOrientationMode.NORTH_UP -> 0f
    MapOrientationMode.HEADING_UP -> (referenceHeading(context) ?: 0.0).asMapBearing()
}

// Float-Rundung darf aus einer Richtung knapp unter 360° keine ungültigen 360° machen.
private fun Double.asMapBearing(): Float = normalizeBearing(this).toFloat().let { if (it >= 360f) 0f else it }

enum class FollowSignal { LIVE, STALE }

fun followSignal(location: PersonLocation, now: Instant): FollowSignal =
    if (location.measurementAge(now) < Duration.ofMinutes(2)) FollowSignal.LIVE else FollowSignal.STALE

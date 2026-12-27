package com.prehmus.selli.domain.location

import com.prehmus.selli.domain.model.PersonLocation
import com.prehmus.selli.domain.model.isImprecise
import java.time.Duration

const val MIN_HEADING_MOVE_METERS = 30.0
val MAX_HEADING_FIX_GAP: Duration = Duration.ofMinutes(10)

data class HeadingState(val anchor: PersonLocation? = null, val bearingDegrees: Double? = null)

fun HeadingState.withFix(location: PersonLocation): HeadingState {
    val previous = anchor
    if (previous != null && location.updatedAt <= previous.updatedAt) return this
    if (location.isImprecise()) return this
    if (previous == null) return copy(anchor = location)
    if (Duration.between(previous.updatedAt, location.updatedAt) > MAX_HEADING_FIX_GAP) {
        return copy(anchor = location)
    }
    if (location.speedMetersPerSecond != null && location.speedMetersPerSecond < 0.5 && !location.isMoving) {
        return this
    }
    val from = GeoPoint(previous.latitude, previous.longitude)
    val to = GeoPoint(location.latitude, location.longitude)
    val threshold = maxOf(MIN_HEADING_MOVE_METERS, previous.accuracyMeters ?: 0.0, location.accuracyMeters ?: 0.0)
    if (distanceMeters(from, to) < threshold) return this
    return HeadingState(anchor = location, bearingDegrees = initialBearingDegrees(from, to))
}

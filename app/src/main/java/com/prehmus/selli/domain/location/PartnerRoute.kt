package com.prehmus.selli.domain.location

import com.prehmus.selli.domain.model.LocationFreshness
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.domain.model.PersonLocation
import com.prehmus.selli.domain.model.freshness
import com.prehmus.selli.domain.model.isLiveSharing
import java.time.Instant

internal enum class TravelMode(val parameter: String) {
    CAR("driving"), WALK("walking"), BIKE("bicycling"), TRANSIT("transit"),
}

/** Auch die Kamera darf keine ungültigen oder mehrdeutigen Positionen erhalten. */
internal fun List<PersonLocation>.validLocations(): List<PersonLocation> =
    groupBy { it.person }.values.mapNotNull { rows ->
        val fix = rows.singleOrNull()?.takeIf { it.hasValidCoordinates() } ?: return@mapNotNull null
        fix.copy(accuracyMeters = fix.accuracyMeters?.takeIf { it.isFinite() && it > 0 })
    }

internal fun PersonLocation.hasValidCoordinates() = latitude in -90.0..90.0 && longitude in -180.0..180.0

/** Enthält auch die Warnzustände, damit ein Wechsel über die Altersgrenze beim Tippen auffällt. */
@ConsistentCopyVisibility
internal data class PartnerRoute private constructor(
    val location: PersonLocation,
    val stale: Boolean,
    val live: Boolean,
) {
    fun mapsUrl(mode: TravelMode): String =
        directionsUrl(GeoPoint(location.latitude, location.longitude), mode)

    companion object {
        fun from(locations: List<PersonLocation>, ownPerson: Person, now: Instant): PartnerRoute? {
            val fix = locations.singleOrNull { it.person != ownPerson } ?: return null
            if (!fix.hasValidCoordinates() || fix.updatedAt > now) return null
            return PartnerRoute(fix, fix.freshness(now) == LocationFreshness.STALE, fix.isLiveSharing(now))
        }
    }
}

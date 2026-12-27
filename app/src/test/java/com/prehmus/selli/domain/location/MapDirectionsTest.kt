package com.prehmus.selli.domain.location

import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.domain.model.PersonLocation
import java.net.URI
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapDirectionsTest {
    private val now = Instant.parse("2026-01-01T10:00:00Z")
    private val first = PersonLocation(Person.BASTI, 3.75, -0.00001, 14.0, null, false, now)
    private val second = first.copy(person = Person.MELLI, latitude = -24.25, longitude = 136.5)
    private val both = listOf(first, second)
    private val base = "https://www.google.com/maps/dir/?api=1&destination="

    @Test
    fun `normal mode sends only the other persons coordinates for both accounts`() {
        val fromFirst = PartnerRoute.from(both, Person.BASTI, now)!!
        val fromSecond = PartnerRoute.from(both, Person.MELLI, now)!!
        for ((mode, query) in mapOf(
            TravelMode.CAR to "driving&dir_action=navigate",
            TravelMode.WALK to "walking&dir_action=navigate",
            TravelMode.BIKE to "bicycling&dir_action=navigate",
            TravelMode.TRANSIT to "transit",
        )) {
            assertEquals(base + "-24.25%2C136.5&travelmode=$query", fromFirst.mapsUrl(mode))
            assertEquals(base + "3.75%2C-0.00001&travelmode=$query", fromSecond.mapsUrl(mode))
        }
    }

    @Test
    fun `missing ambiguous future and invalid fixes never become a destination`() {
        val invalid = listOf(
            second.copy(latitude = Double.NaN),
            second.copy(longitude = Double.POSITIVE_INFINITY),
            second.copy(latitude = -90.01),
            second.copy(longitude = 180.01),
        )
        for (fix in invalid) {
            assertEquals(listOf(first), listOf(first, fix).validLocations())
            assertNull(PartnerRoute.from(listOf(first, fix), first.person, now))
        }
        assertNull(PartnerRoute.from(listOf(first), first.person, now))
        assertNull(PartnerRoute.from(both + second, first.person, now))
        assertEquals(listOf(first), (both + second).validLocations())
        assertNull(PartnerRoute.from(both, first.person, now.minusSeconds(1)))
        assertTrue(second.copy(latitude = 90.0, longitude = -180.0).hasValidCoordinates())
        for (accuracy in listOf(null, 0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertNull(listOf(second.copy(accuracyMeters = accuracy)).validLocations().single().accuracyMeters)
        }
    }

    @Test
    fun `staleness follows the live and normal measurement limits`() {
        val live = second.copy(liveUntil = now.plusSeconds(600))
        fun route(fix: PersonLocation, seconds: Long) =
            PartnerRoute.from(listOf(fix), Person.BASTI, now.plusSeconds(seconds))!!
        assertFalse(route(second, 2699).stale)
        assertTrue(route(second, 2700).stale)
        assertFalse(route(live, 119).stale)
        assertTrue(route(live, 120).stale)
        assertFalse(route(live, 600).live)
    }

    @Test
    fun `place id and name are encoded and never become extra query parameters`() {
        val place = MapPlace("Café & Hof #1", "abc&x=+/42", GeoPoint(1.25, 2.5))
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=Caf%C3%A9+%26+Hof+%231&query_place_id=abc%26x%3D%2B%2F42",
            place.detailsUrl(),
        )
        val target = base + "1.25%2C2.5&destination_place_id=abc%26x%3D%2B%2F42"
        assertEquals("$target&travelmode=transit", place.mapsUrl(TravelMode.TRANSIT))
        assertEquals("$target&travelmode=walking&dir_action=navigate", place.mapsUrl(TravelMode.WALK))
    }

    @Test
    fun `nearby searches use only a fixed category query and no position`() {
        for (category in NearbyCategory.entries) {
            val url = URI(category.searchUrl())
            assertEquals("https://www.google.com/maps/search/", url.toString().substringBefore('?'))
            assertEquals("api=1&query=${category.label} in der Nähe", url.query.replace('+', ' '))
        }
    }

    @Test
    fun `zooming to nearby places pauses following and never borrows partner location`() {
        for (own in both) {
            val other = both.single { it != own }
            val state = MapViewState(follow = FollowState(other.person))
            val context = MapViewContext(both, now, own.person)
            val zoom = state.reduce(MapViewEvent.NearbyRequested, context)
            assertEquals(FollowState(other.person, paused = true), zoom.state.follow)
            assertEquals(CameraMove.CenterOn(GeoPoint(own.latitude, own.longitude), null, 16f), zoom.move)
            val missing = state.reduce(MapViewEvent.NearbyRequested, context.copy(locations = listOf(other)))
            assertEquals(MapViewNotice.OWN_POSITION_UNKNOWN, missing.notice)
            assertNull(missing.move)
            assertEquals(state, missing.state)
        }
    }
}

package com.prehmus.selli.ui.location

import com.prehmus.selli.domain.location.CameraMove
import com.prehmus.selli.domain.location.MapOrientationMode
import com.prehmus.selli.domain.location.MapViewContext
import com.prehmus.selli.domain.location.MapViewEvent
import com.prehmus.selli.domain.location.MapViewNotice
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.domain.model.PersonLocation
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapViewHolderTest {
    private val now = Instant.parse("2026-10-24T12:00:00Z")

    private class FakeStore(
        override var orientation: MapOrientationMode = MapOrientationMode.FREE,
        override var freeBearing: Float = 0f,
    ) : MapViewStore {
        override var showPlaces: Boolean = true
        var saves = 0
        override fun save(orientation: MapOrientationMode, freeBearing: Float) {
            this.orientation = orientation
            this.freeBearing = freeBearing
            saves++
        }
    }

    private fun location(
        person: Person,
        lat: Double,
        lon: Double,
        age: Duration = Duration.ofSeconds(5),
        live: Boolean = true,
    ) = PersonLocation(
        person = person,
        latitude = lat,
        longitude = lon,
        accuracyMeters = 10.0,
        speedMetersPerSecond = null,
        isMoving = false,
        updatedAt = now.minus(age),
        liveUntil = if (live) now.plusSeconds(900) else null,
    )

    private fun context(vararg locations: PersonLocation) =
        MapViewContext(locations.toList(), now, Person.BASTI)

    @Test
    fun `places default to visible and the quiet view survives recreation`() {
        val store = FakeStore()
        val holder = MapViewHolder(store)
        assertTrue(holder.showPlaces)
        holder.displayPlaces(false)
        assertEquals(false, MapViewHolder(store).showPlaces)
        holder.dispatch(MapViewEvent.NearbyRequested, context(location(Person.MELLI, 2.0, 3.0)))
        assertEquals(false, holder.showPlaces)
        holder.dispatch(MapViewEvent.NearbyRequested, context(location(Person.BASTI, 3.0, 4.0)))
        assertTrue(MapViewHolder(store).showPlaces)
    }

    @Test
    fun `restores saved mode and free bearing after restart`() {
        val first = MapViewHolder(FakeStore())
        first.dispatch(MapViewEvent.UserRotated(123f), context())
        val store = FakeStore(first.state.orientation, first.state.freeBearing)

        val restored = MapViewHolder(store).state
        assertEquals(MapOrientationMode.FREE, restored.orientation)
        assertEquals(123f, restored.bearing, 0.001f)
        assertEquals(123f, restored.freeBearing, 0.001f)
    }

    @Test
    fun `persisted fixed mode starts north up but keeps the free bearing`() {
        val state = MapViewHolder(FakeStore(MapOrientationMode.HEADING_UP, 200f)).state
        assertEquals(MapOrientationMode.HEADING_UP, state.orientation)
        assertEquals(0f, state.bearing, 0.001f)
        assertEquals(200f, state.freeBearing, 0.001f)
    }

    @Test
    fun `mode selection and manual rotation are saved, camera chatter is not`() {
        val store = FakeStore()
        val holder = MapViewHolder(store)
        holder.dispatch(MapViewEvent.OrientationSelected(MapOrientationMode.NORTH_UP), context())
        assertEquals(MapOrientationMode.NORTH_UP, store.orientation)
        val savesAfterMode = store.saves
        holder.dispatch(MapViewEvent.DataChanged, context(location(Person.BASTI, 52.0, 13.0)))
        holder.dispatch(MapViewEvent.DataChanged, context(location(Person.BASTI, 52.0, 13.0)))
        assertEquals(savesAfterMode, store.saves)
        holder.dispatch(MapViewEvent.UserRotated(45f), context())
        assertEquals(MapOrientationMode.FREE, store.orientation)
        assertEquals(45f, store.freeBearing, 0.001f)
    }

    @Test
    fun `each move gets a new id and notices name their subject`() {
        val holder = MapViewHolder(FakeStore())
        val both = context(location(Person.BASTI, 52.0, 13.0), location(Person.MELLI, 52.1, 13.1))
        holder.dispatch(MapViewEvent.CenterRequested(com.prehmus.selli.domain.location.CenterTarget.OWN), both)
        val first = holder.move
        holder.dispatch(MapViewEvent.CenterRequested(com.prehmus.selli.domain.location.CenterTarget.OWN), both)
        assertTrue(holder.move?.move is CameraMove.CenterOn)
        assertNotEquals(first?.id, holder.move?.id)

        holder.dispatch(
            MapViewEvent.CenterRequested(com.prehmus.selli.domain.location.CenterTarget.PARTNER),
            context(location(Person.BASTI, 52.0, 13.0)),
        )
        assertEquals(MapViewNotice.PARTNER_POSITION_UNKNOWN, holder.notice?.notice)
        assertEquals(Person.MELLI, holder.notice?.subject)
    }

    @Test
    fun `ended follow reports the previously followed person and clears on request`() {
        val holder = MapViewHolder(FakeStore())
        val live = context(location(Person.BASTI, 52.0, 13.0), location(Person.MELLI, 52.1, 13.1))
        holder.dispatch(MapViewEvent.FollowRequested(Person.MELLI), live)
        assertEquals(Person.MELLI, holder.state.follow?.person)

        val ended = context(location(Person.BASTI, 52.0, 13.0), location(Person.MELLI, 52.1, 13.1, live = false))
        holder.dispatch(MapViewEvent.DataChanged, ended)
        assertNull(holder.state.follow)
        assertEquals(MapViewNotice.FOLLOW_ENDED, holder.notice?.notice)
        assertEquals(Person.MELLI, holder.notice?.subject)

        holder.clearNotice(holder.notice!!.id - 1)
        assertEquals(MapViewNotice.FOLLOW_ENDED, holder.notice?.notice)
        holder.clearNotice(holder.notice!!.id)
        assertNull(holder.notice)
    }
}

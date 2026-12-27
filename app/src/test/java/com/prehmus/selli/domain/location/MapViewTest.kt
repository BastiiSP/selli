package com.prehmus.selli.domain.location

import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.domain.model.PersonLocation
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapViewTest {
    private val now = Instant.parse("2026-10-24T12:00:00Z")
    private val own = location(Person.BASTI, 0.0, 0.0)
    private val partner = location(Person.MELLI, 1.0, 1.0)
    private val context = MapViewContext(listOf(own, partner), now, Person.BASTI)

    @Test
    fun `follow starts only for an available live person and does not change free bearing`() {
        val initial = MapViewState(bearing = 27f, freeBearing = 27f)
        val started = initial.reduce(MapViewEvent.FollowRequested(Person.MELLI), context)
        assertEquals(FollowState(Person.MELLI), started.state.follow)
        assertEquals(CameraMove.CenterOn(GeoPoint(1.0, 1.0), null), started.move)
        assertEquals(27f, started.state.bearing)
        val unavailable = listOf(emptyList(), listOf(partner.copy(liveUntil = now)), listOf(partner.copy(liveUntil = null)))
        for (locations in unavailable) {
            val rejected = initial.reduce(
                MapViewEvent.FollowRequested(Person.MELLI),
                context.copy(locations = locations),
            )
            assertEquals(initial, rejected.state)
            assertEquals(MapViewNotice.FOLLOW_NOT_AVAILABLE, rejected.notice)
            assertNull(rejected.move)
        }
    }

    @Test
    fun `follow ends on deadline or missing location even while paused`() {
        for (paused in listOf(false, true)) {
            val initial = MapViewState(follow = FollowState(Person.MELLI, paused))
            for (changed in listOf(context.copy(now = partner.liveUntil!!), context.copy(locations = listOf(own)))) {
                val update = initial.reduce(MapViewEvent.DataChanged, changed)
                assertNull(update.state.follow)
                assertNull(update.move)
                assertEquals(MapViewNotice.FOLLOW_ENDED, update.notice)
                assertNull(update.state.reduce(MapViewEvent.DataChanged, changed).notice)
            }
        }
    }

    @Test
    fun `pan pauses follow resume recenters and stop removes it`() {
        val initial = MapViewState(follow = FollowState(Person.MELLI))
        val paused = initial.reduce(MapViewEvent.UserPanned, context)
        assertEquals(FollowState(Person.MELLI, true), paused.state.follow)
        assertNull(paused.move)
        assertEquals(paused.state, paused.state.reduce(MapViewEvent.UserPanned, context).state)
        val resumed = paused.state.reduce(MapViewEvent.FollowResumed, context)
        assertEquals(initial.follow, resumed.state.follow)
        assertEquals(CameraMove.CenterOn(GeoPoint(1.0, 1.0), null), resumed.move)
        assertNull(initial.reduce(MapViewEvent.FollowResumed, context).move)
        assertNull(resumed.state.reduce(MapViewEvent.FollowStopped, context).state.follow)
        assertNull(MapViewState().reduce(MapViewEvent.FollowResumed, context).move)
        assertNull(MapViewState().reduce(MapViewEvent.UserPanned, context).state.follow)
        for (changed in listOf(context.copy(now = partner.liveUntil!!), context.copy(locations = emptyList()))) {
            val ended = paused.state.reduce(MapViewEvent.FollowResumed, changed)
            assertNull(ended.state.follow)
            assertEquals(MapViewNotice.FOLLOW_ENDED, ended.notice)
            assertNull(ended.move)
        }
    }

    @Test
    fun `centering own partner and both does not start following`() {
        val initial = MapViewState()
        assertEquals(
            CameraMove.CenterOn(GeoPoint(0.0, 0.0), null),
            initial.reduce(MapViewEvent.CenterRequested(CenterTarget.OWN), context).move,
        )
        assertEquals(
            CameraMove.CenterOn(GeoPoint(1.0, 1.0), null),
            initial.reduce(MapViewEvent.CenterRequested(CenterTarget.PARTNER), context).move,
        )
        val both = initial.reduce(MapViewEvent.CenterRequested(CenterTarget.BOTH), context)
        assertEquals(CameraMove.FitBoth(GeoPoint(0.0, 0.0), GeoPoint(1.0, 1.0), null), both.move)
        assertNull(both.state.follow)
        val reversed = context.copy(ownPerson = Person.MELLI)
        assertEquals(
            CameraMove.CenterOn(GeoPoint(0.0, 0.0), null),
            initial.reduce(MapViewEvent.CenterRequested(CenterTarget.PARTNER), reversed).move,
        )
    }

    @Test
    fun `centering missing positions reports notice and both uses the remaining point`() {
        val initial = MapViewState()
        val onlyOwn = context.copy(locations = listOf(own))
        val onlyPartner = context.copy(locations = listOf(partner))
        val missingPartner = initial.reduce(MapViewEvent.CenterRequested(CenterTarget.PARTNER), onlyOwn)
        assertNull(missingPartner.move)
        assertEquals(MapViewNotice.PARTNER_POSITION_UNKNOWN, missingPartner.notice)
        val missingOwn = initial.reduce(MapViewEvent.CenterRequested(CenterTarget.OWN), onlyPartner)
        assertNull(missingOwn.move)
        assertEquals(MapViewNotice.OWN_POSITION_UNKNOWN, missingOwn.notice)
        val bothOwn = initial.reduce(MapViewEvent.CenterRequested(CenterTarget.BOTH), onlyOwn)
        assertEquals(CameraMove.CenterOn(GeoPoint(0.0, 0.0), null), bothOwn.move)
        assertEquals(MapViewNotice.PARTNER_POSITION_UNKNOWN, bothOwn.notice)
        val bothPartner = initial.reduce(MapViewEvent.CenterRequested(CenterTarget.BOTH), onlyPartner)
        assertEquals(CameraMove.CenterOn(GeoPoint(1.0, 1.0), null), bothPartner.move)
        assertEquals(MapViewNotice.OWN_POSITION_UNKNOWN, bothPartner.notice)
        for (target in CenterTarget.entries) {
            val empty = initial.reduce(MapViewEvent.CenterRequested(target), context.copy(locations = emptyList()))
            assertNull(empty.move)
            assertEquals(
                if (target == CenterTarget.PARTNER) {
                    MapViewNotice.PARTNER_POSITION_UNKNOWN
                } else {
                    MapViewNotice.OWN_POSITION_UNKNOWN
                },
                empty.notice,
            )
        }
    }

    @Test
    fun `centering pauses only a conflicting active follow and keeps an existing pause`() {
        for (person in Person.entries) {
            for (paused in listOf(false, true)) {
                val initial = MapViewState(follow = FollowState(person, paused))
                for (target in CenterTarget.entries) {
                    val updated = initial.reduce(MapViewEvent.CenterRequested(target), context)
                    val conflicts = target == CenterTarget.BOTH ||
                        (target == CenterTarget.OWN && person != context.ownPerson) ||
                        (target == CenterTarget.PARTNER && person == context.ownPerson)
                    assertEquals(FollowState(person, paused || conflicts), updated.state.follow)
                }
            }
        }
        val following = MapViewState(follow = FollowState(Person.BASTI))
        val unknown = following.reduce(
            MapViewEvent.CenterRequested(CenterTarget.PARTNER),
            context.copy(locations = listOf(own)),
        )
        assertEquals(following, unknown.state)
    }

    @Test
    fun `orientation changes preserve saved free bearing and free selection does not jump`() {
        val initial = MapViewState(bearing = 42f, freeBearing = 42f)
        val north = initial.reduce(MapViewEvent.OrientationSelected(MapOrientationMode.NORTH_UP), context)
        assertEquals(0f, north.state.bearing)
        assertEquals(42f, north.state.freeBearing)
        assertEquals(CameraMove.Rotate(0f), north.move)
        assertNull(north.state.reduce(MapViewEvent.OrientationSelected(MapOrientationMode.NORTH_UP), context).move)
        val heading = north.state.copy(headings = mapOf(Person.BASTI to HeadingState(bearingDegrees = 90.0)))
            .reduce(MapViewEvent.OrientationSelected(MapOrientationMode.HEADING_UP), context)
        assertEquals(90f, heading.state.bearing)
        assertEquals(42f, heading.state.freeBearing)
        assertEquals(CameraMove.Rotate(90f), heading.move)
        val free = heading.state.reduce(MapViewEvent.OrientationSelected(MapOrientationMode.FREE), context)
        assertEquals(90f, free.state.bearing)
        assertEquals(90f, free.state.freeBearing)
        assertNull(free.move)
        val tiny = heading.state.copy(bearing = 89.5f)
            .reduce(MapViewEvent.OrientationSelected(MapOrientationMode.HEADING_UP), context)
        assertEquals(90f, tiny.state.bearing)
        assertNull(tiny.move)
    }

    @Test
    fun `rotation gesture normalizes and selects free without a camera command`() {
        val initial = MapViewState(MapOrientationMode.NORTH_UP, follow = FollowState(Person.MELLI))
        val update = initial.reduce(MapViewEvent.UserRotated(-10f), context)
        assertEquals(MapOrientationMode.FREE, update.state.orientation)
        assertEquals(350f, update.state.bearing)
        assertEquals(350f, update.state.freeBearing)
        assertEquals(initial.follow, update.state.follow)
        assertNull(update.move)
        assertEquals(10f, initial.reduce(MapViewEvent.UserRotated(730f), context).state.bearing)
    }

    @Test
    fun `heading mode uses followed person even paused and otherwise own person`() {
        val initial = MapViewState(
            orientation = MapOrientationMode.HEADING_UP,
            headings = mapOf(
                Person.BASTI to HeadingState(bearingDegrees = 90.0),
                Person.MELLI to HeadingState(bearingDegrees = 270.0),
            ),
        )
        assertEquals(CameraMove.Rotate(90f), initial.reduce(MapViewEvent.DataChanged, context).move)
        for (paused in listOf(false, true)) {
            val following = initial.copy(follow = FollowState(Person.MELLI, paused))
            assertEquals(CameraMove.Rotate(270f), following.reduce(MapViewEvent.DataChanged, context).move)
            assertEquals(
                CameraMove.CenterOn(GeoPoint(0.0, 0.0), 270f),
                following.reduce(MapViewEvent.CenterRequested(CenterTarget.OWN), context).move,
            )
        }
        val requested = initial.reduce(MapViewEvent.FollowRequested(Person.MELLI), context)
        assertEquals(270f, requested.state.bearing)
        assertEquals(CameraMove.CenterOn(GeoPoint(1.0, 1.0), 270f), requested.move)
        val ended = requested.state.reduce(MapViewEvent.DataChanged, context.copy(locations = listOf(own)))
        assertEquals(CameraMove.Rotate(90f), ended.move)
        assertEquals(MapViewNotice.FOLLOW_ENDED, ended.notice)
    }

    @Test
    fun `heading updates apply threshold shortest wrap and repeated data is quiet`() {
        val initial = MapViewState(orientation = MapOrientationMode.HEADING_UP, bearing = 350f)
        val cases = listOf(355.0 to null, 358.0 to CameraMove.Rotate(358f), 10.0 to CameraMove.Rotate(10f))
        for ((direction, expectedMove) in cases) {
            val state = initial.copy(headings = mapOf(Person.BASTI to HeadingState(own, direction)))
            val updated = state.reduce(MapViewEvent.DataChanged, context)
            assertEquals(expectedMove, updated.move)
            assertNull(updated.state.reduce(MapViewEvent.DataChanged, context).move)
        }
        assertEquals(20.0, bearingDelta(350.0, 10.0), 0.0)
        for (mode in listOf(MapOrientationMode.FREE, MapOrientationMode.NORTH_UP)) {
            val state = initial.copy(orientation = mode, headings = mapOf(Person.BASTI to HeadingState(own, 90.0)))
            assertNull(state.reduce(MapViewEvent.DataChanged, context).move)
        }
    }

    @Test
    fun `data changes accumulate headings without following camera centers`() {
        var state = MapViewState(orientation = MapOrientationMode.HEADING_UP, follow = FollowState(Person.BASTI))
        state = state.reduce(MapViewEvent.DataChanged, context).state
        assertNull(state.headings[Person.BASTI]?.bearingDegrees)
        val east = own.copy(longitude = 0.001, updatedAt = now.plusSeconds(10))
        val changed = context.copy(locations = listOf(east, partner), now = east.updatedAt)
        val update = state.reduce(MapViewEvent.DataChanged, changed)
        assertEquals(CameraMove.Rotate(90f), update.move)
        assertEquals(90f, update.state.bearing)
        assertNull(update.state.reduce(MapViewEvent.DataChanged, changed).move)
        for (fix in listOf(
            east.copy(longitude = 0.002, speedMetersPerSecond = 0.0, isMoving = false, updatedAt = now.plusSeconds(20)),
            east.copy(longitude = 0.002, accuracyMeters = 101.0, updatedAt = now.plusSeconds(20)),
            east.copy(longitude = 0.00101, updatedAt = now.plusSeconds(20)),
            east.copy(latitude = 0.001, updatedAt = now.plusSeconds(611)),
        )) {
            val quiet = update.state.reduce(MapViewEvent.DataChanged, changed.copy(locations = listOf(fix, partner)))
            assertNull(quiet.move)
            assertEquals(90f, quiet.state.bearing)
            assertEquals(90.0, quiet.state.headings[Person.BASTI]!!.bearingDegrees!!, 0.0)
        }
    }

    @Test
    fun `without heading selection faces north and data retains last orientation`() {
        val initial = MapViewState(bearing = 123f, freeBearing = 123f)
        val selected = initial.reduce(MapViewEvent.OrientationSelected(MapOrientationMode.HEADING_UP), context)
        assertEquals(CameraMove.Rotate(0f), selected.move)
        assertEquals(0f, selected.state.bearing)
        val held = selected.state.copy(bearing = 42f).reduce(MapViewEvent.DataChanged, context)
        assertEquals(42f, held.state.bearing)
        assertNull(held.move)
    }

    @Test
    fun `center commands carry mode bearing and update state without altering free bearing`() {
        for (mode in MapOrientationMode.entries) {
            val state = MapViewState(
                mode,
                23f,
                17f,
                headings = mapOf(Person.BASTI to HeadingState(bearingDegrees = 90.0)),
            )
            val expected = when (mode) {
                MapOrientationMode.FREE -> null
                MapOrientationMode.NORTH_UP -> 0f
                MapOrientationMode.HEADING_UP -> 90f
            }
            for (target in CenterTarget.entries) {
                val update = state.reduce(MapViewEvent.CenterRequested(target), context)
                assertEquals(expected ?: 23f, update.state.bearing)
                assertEquals(17f, update.state.freeBearing)
                val actualBearing = when (val move = update.move) {
                    is CameraMove.CenterOn -> move.bearing
                    is CameraMove.FitBoth -> move.bearing
                    else -> error("Zentrierbefehl fehlt")
                }
                assertEquals(expected, actualBearing)
            }
        }
        val northFollow = MapViewState(MapOrientationMode.NORTH_UP, 77f)
            .reduce(MapViewEvent.FollowRequested(Person.MELLI), context)
        assertEquals(0f, northFollow.state.bearing)
        assertEquals(CameraMove.CenterOn(GeoPoint(1.0, 1.0), 0f), northFollow.move)
        val resumed = MapViewState(
            MapOrientationMode.HEADING_UP,
            follow = FollowState(Person.MELLI, true),
            headings = mapOf(Person.MELLI to HeadingState(bearingDegrees = 270.0)),
        ).reduce(MapViewEvent.FollowResumed, context)
        assertEquals(270f, resumed.state.bearing)
        assertEquals(CameraMove.CenterOn(GeoPoint(1.0, 1.0), 270f), resumed.move)
    }

    @Test
    fun `restoring normalizes saved free bearing and fixed modes start north`() {
        for (mode in MapOrientationMode.entries) {
            val state = restoredMapViewState(mode, -10f)
            assertEquals(mode, state.orientation)
            assertEquals(350f, state.freeBearing)
            assertEquals(if (mode == MapOrientationMode.FREE) 350f else 0f, state.bearing)
            assertNull(state.follow)
            assertTrue(state.headings.isEmpty())
        }
    }

    @Test
    fun `follow signal is fresh strictly below two minutes regardless of live expiry`() {
        assertEquals(FollowSignal.LIVE, followSignal(own, now.plusSeconds(120).minusNanos(1)))
        assertEquals(FollowSignal.STALE, followSignal(own, now.plusSeconds(120)))
        assertEquals(FollowSignal.STALE, followSignal(own, now.plusSeconds(121)))
        assertEquals(FollowSignal.LIVE, followSignal(own.copy(liveUntil = null), now))
        assertEquals(FollowSignal.LIVE, followSignal(own, now.minusSeconds(1)))
    }

    private fun location(person: Person, latitude: Double, longitude: Double) = PersonLocation(
        person, latitude, longitude, 5.0, 1.0, true, now, now.plusSeconds(3600),
    )
}

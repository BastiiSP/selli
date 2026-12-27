package com.prehmus.selli.domain.location

import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.domain.model.PersonLocation
import java.time.Instant
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MovementHeadingTest {
    private val start = Instant.parse("2026-10-24T12:00:00Z")
    private val origin = fix()

    @Test
    fun `first precise fix anchors without heading and imprecise first fix is ignored`() {
        assertEquals(HeadingState(origin), HeadingState().withFix(origin))
        assertNull(HeadingState().withFix(origin).bearingDegrees)
        assertEquals(HeadingState(), HeadingState().withFix(origin.copy(accuracyMeters = 101.0)))
    }

    @Test
    fun `north east south and west movement produces geographic headings`() {
        for (direction in listOf(0.0, 90.0, 180.0, 270.0)) {
            val target = towards(direction)
            val state = HeadingState(origin).withFix(target)
            assertEquals(target, state.anchor)
            assertEquals(direction, state.bearingDegrees!!, 0.00001)
        }
    }

    @Test
    fun `duplicate and older fixes never change the state`() {
        val state = HeadingState(origin, 42.0)
        assertEquals(state, state.withFix(towards(90.0).copy(updatedAt = start)))
        assertEquals(state, state.withFix(towards(90.0).copy(updatedAt = start.minusSeconds(1))))
    }

    @Test
    fun `imprecision and measured standstill preserve both heading and anchor`() {
        val state = HeadingState(origin, 42.0)
        assertEquals(state, state.withFix(towards(90.0).copy(accuracyMeters = 100.1)))
        assertEquals(state, state.withFix(towards(90.0).copy(speedMetersPerSecond = 0.49, isMoving = false)))
        assertEquals(90.0, state.withFix(towards(90.0).copy(speedMetersPerSecond = 0.49)).bearingDegrees!!, 0.00001)
        assertEquals(
            90.0,
            state.withFix(towards(90.0).copy(speedMetersPerSecond = 0.5, isMoving = false)).bearingDegrees!!,
            0.00001,
        )
        assertEquals(90.0, state.withFix(towards(90.0).copy(speedMetersPerSecond = null)).bearingDegrees!!, 0.00001)
    }

    @Test
    fun `jitter stays anchored and small steps accumulate into reliable movement`() {
        val state = HeadingState(origin, 90.0)
        val small = state.withFix(fix(latitude = 0.0001, seconds = 10))
        assertEquals(state, small)
        val second = small.withFix(fix(latitude = 0.0002, seconds = 20))
        assertEquals(state, second)
        assertEquals(0.0, second.withFix(fix(latitude = 0.0003, seconds = 30)).bearingDegrees!!, 0.00001)
    }

    @Test
    fun `both accuracy radii and unknown accuracy are respected`() {
        val target = fix(latitude = 0.0004, seconds = 10)
        val accurate = HeadingState(origin)
        assertEquals(accurate, accurate.withFix(target.copy(accuracyMeters = 50.0)))
        val uncertainAnchor = HeadingState(origin.copy(accuracyMeters = 50.0))
        assertEquals(uncertainAnchor, uncertainAnchor.withFix(target))
        assertEquals(0.0, HeadingState(origin.copy(accuracyMeters = null)).withFix(target).bearingDegrees!!, 0.0)
        assertEquals(0.0, accurate.withFix(target.copy(accuracyMeters = null)).bearingDegrees!!, 0.0)
    }

    @Test
    fun `gap above ten minutes replaces anchor while holding the last direction`() {
        val state = HeadingState(origin, 90.0)
        val late = fix(latitude = 0.001, seconds = 601).copy(speedMetersPerSecond = 0.0, isMoving = false)
        assertEquals(HeadingState(late, 90.0), state.withFix(late))
        assertEquals(0.0, state.withFix(fix(latitude = 0.001, seconds = 600)).bearingDegrees!!, 0.0)
        val noDirection = HeadingState(origin).withFix(late)
        assertNull(noDirection.bearingDegrees)
    }

    @Test
    fun `new heading crosses north from 359 to 1 degrees`() {
        val first = HeadingState(origin).withFix(towards(359.0))
        val next = first.anchor!!
        val angle = Math.toRadians(1.0)
        val second = first.withFix(
            next.copy(
                latitude = next.latitude + 0.001 * cos(angle),
                longitude = next.longitude + 0.001 * sin(angle),
                updatedAt = next.updatedAt.plusSeconds(10),
            ),
        )
        assertEquals(359.0, first.bearingDegrees!!, 0.00001)
        assertEquals(1.0, second.bearingDegrees!!, 0.00001)
        assertEquals(2.0, bearingDelta(first.bearingDegrees, second.bearingDegrees), 0.00001)
    }

    private fun towards(degrees: Double): PersonLocation = fix(
        latitude = 0.001 * cos(Math.toRadians(degrees)),
        longitude = 0.001 * sin(Math.toRadians(degrees)),
        seconds = 10,
    )

    private fun fix(latitude: Double = 0.0, longitude: Double = 0.0, seconds: Long = 0) = PersonLocation(
        Person.BASTI, latitude, longitude, 5.0, 1.0, true, start.plusSeconds(seconds),
    )
}

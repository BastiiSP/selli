package com.prehmus.selli.domain.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoMathTest {
    @Test
    fun `haversine handles identical nearby and antipodal points`() {
        val origin = GeoPoint(0.0, 0.0)
        assertEquals(0.0, distanceMeters(origin, origin), 0.0)
        assertEquals(111_194.9266, distanceMeters(origin, GeoPoint(1.0, 0.0)), 0.001)
        assertEquals(Math.PI * 6_371_000.0, distanceMeters(origin, GeoPoint(0.0, 180.0)), 0.001)
        val other = GeoPoint(52.0, 13.0)
        assertEquals(distanceMeters(origin, other), distanceMeters(other, origin), 0.001)
    }

    @Test
    fun `bearings follow the four cardinal directions`() {
        val origin = GeoPoint(0.0, 0.0)
        listOf(GeoPoint(1.0, 0.0), GeoPoint(0.0, 1.0), GeoPoint(-1.0, 0.0), GeoPoint(0.0, -1.0))
            .forEachIndexed { index, target ->
                assertEquals(index * 90.0, initialBearingDegrees(origin, target), 0.000001)
            }
    }

    @Test
    fun `normalization and signed shortest rotation handle wrap and half turns`() {
        mapOf(-1.0 to 359.0, 721.0 to 1.0, -720.0 to 0.0, 360.0 to 0.0).forEach { (input, expected) ->
            assertEquals(expected, normalizeBearing(input), 0.0)
        }
        assertEquals(2.0, bearingDelta(359.0, 1.0), 0.0)
        assertEquals(-2.0, bearingDelta(1.0, 359.0), 0.0)
        assertEquals(20.0, bearingDelta(350.0, 10.0), 0.0)
        assertEquals(180.0, bearingDelta(180.0, 0.0), 0.0)
        assertEquals(180.0, bearingDelta(0.0, -180.0), 0.0)
        for (angle in -720..720) {
            val delta = bearingDelta(23.0, angle.toDouble())
            assertTrue(delta > -180.0 && delta <= 180.0)
        }
    }
}

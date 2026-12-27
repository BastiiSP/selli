package com.prehmus.selli.domain.location

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FitCameraTest {
    private val viewport = FitViewport(400.0, 700.0, 20.0, 40.0, 20.0, 40.0)
    private val points = listOf(GeoPoint(48.0, 8.0), GeoPoint(53.0, 14.0), GeoPoint(50.0, 7.0))

    @Test
    fun `all points fit with maximal zoom at each required rotation`() {
        for (bearing in listOf(0.0, 45.0, 90.0, 180.0, 270.0)) {
            assertMaximalFit(points, bearing, viewport)
        }
    }

    @Test
    fun `asymmetric insets offset camera and center rotated bounds in the inner rectangle`() {
        val asymmetric = FitViewport(460.0, 780.0, 80.0, 25.0, 15.0, 240.0)
        for (bearing in listOf(0.0, 45.0, 90.0, 180.0, 270.0)) {
            val fit = assertMaximalFit(points, bearing, asymmetric)
            val screen = project(points, fit, bearing, asymmetric)
            assertEquals(
                (asymmetric.insetLeftDp + asymmetric.widthDp - asymmetric.insetRightDp) / 2,
                (screen.minOf { it.first } + screen.maxOf { it.first }) / 2,
                0.000001,
            )
            assertEquals(
                (asymmetric.insetTopDp + asymmetric.heightDp - asymmetric.insetBottomDp) / 2,
                (screen.minOf { it.second } + screen.maxOf { it.second }) / 2,
                0.000001,
            )
        }
    }

    @Test
    fun `single identical and close points use maximum zoom with inset correction`() {
        val point = GeoPoint(50.0, 10.0)
        for (list in listOf(listOf(point), listOf(point, point), listOf(point, GeoPoint(50.000001, 10.000001)))) {
            for (bearing in listOf(0.0, 45.0, 90.0, 180.0, 270.0)) {
                val fit = assertMaximalFit(list, bearing, viewport)
                assertEquals(17.0, fit.zoom, 0.0)
            }
        }
        val centered = fitCamera(listOf(point), 45.0, viewport)
        assertEquals(point.latitude, centered.center.latitude, 0.000000001)
        assertEquals(point.longitude, centered.center.longitude, 0.000000001)
        val asymmetric = FitViewport(400.0, 700.0, 80.0, 20.0, 10.0, 200.0)
        for (bearing in listOf(0.0, 45.0, 90.0, 180.0, 270.0)) {
            val fit = fitCamera(listOf(point, point), bearing, asymmetric)
            val screen = project(listOf(point), fit, bearing, asymmetric).single()
            assertEquals(17.0, fit.zoom, 0.0)
            assertEquals(235.0, screen.first, 0.000001)
            assertEquals(260.0, screen.second, 0.000001)
        }
    }

    @Test
    fun `east appears above camera when bearing is ninety degrees`() {
        val fit = CameraFit(GeoPoint(0.0, 0.0), 10.0)
        val screen = project(listOf(GeoPoint(0.0, 0.01)), fit, 90.0, viewport).single()
        assertEquals(viewport.widthDp / 2, screen.first, 0.000001)
        assertTrue(screen.second < viewport.heightDp / 2)
    }

    @Test
    fun `very distant points clamp to minimum even when viewport cannot contain them`() {
        val distant = listOf(GeoPoint(-70.0, -160.0), GeoPoint(70.0, 160.0))
        val fit = fitCamera(distant, 45.0, viewport)
        assertEquals(2.0, fit.zoom, 0.0)
        assertFalse(inside(project(distant, fit, 45.0, viewport), viewport))
    }

    @Test
    fun `custom zoom limits and normalized bearings are respected`() {
        val point = GeoPoint(0.0, 0.0)
        assertEquals(12.0, fitCamera(listOf(point), 0.0, viewport, maxZoom = 12.0).zoom, 0.0)
        assertEquals(fitCamera(points, 45.0, viewport), fitCamera(points, 405.0, viewport))
        assertEquals(7.0, fitCamera(points, 45.0, viewport, minZoom = 7.0, maxZoom = 7.0).zoom, 0.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `empty list is rejected`() {
        fitCamera(emptyList(), 0.0, viewport)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `insets leaving no visible area are rejected`() {
        fitCamera(points, 0.0, viewport.copy(insetLeftDp = 400.0))
    }

    private fun assertMaximalFit(points: List<GeoPoint>, bearing: Double, viewport: FitViewport): CameraFit {
        val fit = fitCamera(points, bearing, viewport)
        assertTrue(fit.zoom in 2.0..17.0)
        assertTrue(inside(project(points, fit, bearing, viewport), viewport))
        if (fit.zoom + 0.05 <= 17.0) {
            assertFalse(inside(project(points, fit.copy(zoom = fit.zoom + 0.05), bearing, viewport), viewport))
        }
        return fit
    }

    // Unabhängige Vorwärtsprojektion mit südlich wachsender Mercator-Y-Achse.
    private fun project(
        points: List<GeoPoint>,
        fit: CameraFit,
        bearing: Double,
        viewport: FitViewport,
    ): List<Pair<Double, Double>> {
        fun world(point: GeoPoint): Pair<Double, Double> = Pair(
            (point.longitude + 180.0) / 360.0,
            (1.0 - ln(tan(PI / 4 + Math.toRadians(point.latitude) / 2)) / PI) / 2,
        )
        val center = world(fit.center)
        val scale = 256.0 * 2.0.pow(fit.zoom)
        val radians = Math.toRadians(bearing)
        return points.map { point ->
            val position = world(point)
            val dx = (position.first - center.first) * scale
            val dy = (position.second - center.second) * scale
            Pair(
                viewport.widthDp / 2 + cos(radians) * dx + sin(radians) * dy,
                viewport.heightDp / 2 - sin(radians) * dx + cos(radians) * dy,
            )
        }
    }

    private fun inside(screen: List<Pair<Double, Double>>, viewport: FitViewport): Boolean = screen.all { (x, y) ->
        val tolerance = 0.000001
        x >= viewport.insetLeftDp - tolerance && x <= viewport.widthDp - viewport.insetRightDp + tolerance &&
            y >= viewport.insetTopDp - tolerance && y <= viewport.heightDp - viewport.insetBottomDp + tolerance
    }
}

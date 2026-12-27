package com.prehmus.selli.ui.location

import com.prehmus.selli.domain.location.GeoPoint
import com.prehmus.selli.domain.location.fitCamera
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapViewportTest {
    @Test
    fun `camera target and fit share the gap between both overlays`() {
        // 320 × 500 dp, obere Leiste 132 dp und untere Karte 300 dp bei zweifacher Dichte.
        val viewport = mapViewport(640, 1000, 264, 600, 2f)
        assertEquals(264, viewport.topPx)
        assertEquals(600, viewport.bottomPx)
        assertEquals(320.0, viewport.fit.widthDp, 0.001)
        assertEquals(68.0, viewport.fit.heightDp, 0.001)
        val centerDp = viewport.topPx / 2.0 + viewport.fit.heightDp / 2.0
        assertEquals(166.0, centerDp, 0.001)
    }

    @Test
    fun `tiny windows and stale overlay measurements keep positive space for both pins`() {
        val points = listOf(GeoPoint(1.0, 2.0), GeoPoint(1.01, 2.01))
        for (size in listOf(0, 1, 2, 20, 90, 500)) {
            for (overlay in listOf(0, 16, 300)) {
                val viewport = mapViewport(size, size, overlay, overlay, 2.75f)
                assertTrue(viewport.topPx + viewport.bottomPx < maxOf(1, size))
                val fit = fitCamera(points, 32.0, viewport.fit)
                assertTrue(fit.zoom.isFinite())
            }
        }
    }
}

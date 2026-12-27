package com.prehmus.selli.ui.home

import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WirZeitWorldTest {
    private val world = JourneyWorld()
    private val camera = JourneyProjector()

    @Test
    fun `the island stays inside the drawing area even at the extremes of camera movement`() {
        val left = 16f
        val top = 72f
        val swayX = 0.3f
        val swayY = 0.12f
        for ((width, height) in listOf(288f to 240f, 600f to 112f, 328f to 380f)) {
            val right = left + width
            val bottom = top + height
            camera.configure(world, left, top, right, bottom, swayX, swayY)
            for (dx in listOf(-swayX, swayX)) {
                for (dy in listOf(-swayY, swayY)) {
                    camera.shiftX = dx
                    camera.shiftY = dy
                    world.forEachKeyPoint { x, y, z ->
                        assertTrue(camera.project(x, y, z))
                        assertTrue(camera.x in (left - 0.01f)..(right + 0.01f))
                        assertTrue(camera.y in (top - 0.01f)..(bottom + 0.01f))
                    }
                }
            }
        }
    }

    @Test
    fun `moving the camera shifts the foreground more than the background`() {
        camera.configure(world, 0f, 0f, 320f, 200f, 0.2f, 0f)
        fun displacement(z: Float): Float {
            camera.shiftX = 0f
            assertTrue(camera.project(0f, 0f, z))
            val initialX = camera.x
            camera.shiftX = 0.2f
            assertTrue(camera.project(0f, 0f, z))
            return abs(camera.x - initialX)
        }
        val background = displacement(16f)
        assertTrue(background > 0f)
        assertTrue(displacement(3f) > background)
        assertFalse(camera.project(0f, 0f, -100f))
    }

    @Test
    fun `lanterns stay visually separate and still light up at the quarter marks`() {
        val walkable = world.path.length - GATE_CLEARANCE
        for (i in world.lanternS.indices) {
            assertEquals(walkable * (i + 1) / 4f, world.lanternS[i], 0.001f)
            assertTrue(world.path.distanceTo(world.lanternX[i], world.lanternZ[i]) > 0.45f)
        }
        for ((width, height) in listOf(288f to 240f, 600f to 112f, 328f to 380f)) {
            camera.configure(world, 0f, 0f, width, height, 0.3f, 0.12f)
            for (dx in listOf(-0.3f, 0f, 0.3f)) {
                camera.shiftX = dx
                for (i in world.lanternS.indices) {
                    assertTrue(camera.project(world.lanternX[i], LANTERN_HEIGHT, world.lanternZ[i]))
                    val x = camera.x
                    val y = camera.y
                    val scale = camera.k
                    for (j in 0 until i) {
                        assertTrue(camera.project(world.lanternX[j], LANTERN_HEIGHT, world.lanternZ[j]))
                        val distance = hypot(x - camera.x, y - camera.y)
                        assertTrue(distance > 0.6f * maxOf(scale, camera.k))
                    }
                }
            }
        }
    }

    @Test
    fun `walking distance follows segment length and stops at both ends`() {
        val path = GroundCurve(floatArrayOf(0f, 3f, 3f), floatArrayOf(0f, 0f, 7f))
        path.locate(-1f)
        assertEquals(0f, path.px, 0.001f)
        assertEquals(0f, path.pz, 0.001f)
        path.locate(path.length / 2f)
        assertEquals(3f, path.px, 0.001f)
        assertEquals(2f, path.pz, 0.001f)
        path.locate(path.length + 1f)
        assertEquals(3f, path.px, 0.001f)
        assertEquals(7f, path.pz, 0.001f)
    }
}

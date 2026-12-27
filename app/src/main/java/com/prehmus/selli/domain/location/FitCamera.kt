package com.prehmus.selli.domain.location

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh

/** Viewport-Mitte entspricht dem Kameraziel; Insets begrenzen den sichtbaren Innenbereich. */
data class FitViewport(
    val widthDp: Double,
    val heightDp: Double,
    val insetLeftDp: Double,
    val insetTopDp: Double,
    val insetRightDp: Double,
    val insetBottomDp: Double,
)

data class CameraFit(val center: GeoPoint, val zoom: Double)

fun fitCamera(
    points: List<GeoPoint>,
    bearingDegrees: Double,
    viewport: FitViewport,
    minZoom: Double = 2.0,
    maxZoom: Double = 17.0,
): CameraFit {
    require(points.isNotEmpty()) { "Mindestens ein Punkt ist erforderlich." }
    require(minZoom.isFinite() && maxZoom.isFinite() && minZoom <= maxZoom)
    require(bearingDegrees.isFinite())
    require(listOf(viewport.widthDp, viewport.heightDp).all { it.isFinite() && it > 0 })
    require(
        listOf(viewport.insetLeftDp, viewport.insetTopDp, viewport.insetRightDp, viewport.insetBottomDp)
            .all { it.isFinite() && it >= 0 },
    )
    val width = viewport.widthDp - viewport.insetLeftDp - viewport.insetRightDp
    val height = viewport.heightDp - viewport.insetTopDp - viewport.insetBottomDp
    require(width > 0 && height > 0) { "Die Insets müssen einen sichtbaren Innenbereich übrig lassen." }
    val radians = Math.toRadians(normalizeBearing(bearingDegrees))
    val c = cos(radians)
    val s = sin(radians)
    val rotated = points.map { point ->
        require(point.latitude.isFinite() && point.longitude.isFinite())
        val x = (point.longitude + 180.0) / 360.0
        val latitude = Math.toRadians(point.latitude.coerceIn(-85.0511287798066, 85.0511287798066))
        val y = (1.0 - ln((1.0 + sin(latitude)) / (1.0 - sin(latitude))) / (2.0 * PI)) / 2.0
        ScreenPoint(c * x + s * y, -s * x + c * y)
    }
    val left = rotated.minOf { it.x }
    val right = rotated.maxOf { it.x }
    val top = rotated.minOf { it.y }
    val bottom = rotated.maxOf { it.y }
    val scaleX = if (right > left) width / (right - left) else Double.POSITIVE_INFINITY
    val scaleY = if (bottom > top) height / (bottom - top) else Double.POSITIVE_INFINITY
    // Wenn der Mindestzoom zu groß ist, hat die vorgegebene Zoomgrenze Vorrang vor dem Einpassen.
    val zoom = (ln(minOf(scaleX, scaleY) / 256.0) / ln(2.0)).coerceIn(minZoom, maxZoom)
    val worldSize = 256.0 * 2.0.pow(zoom)
    val centerX = (left + right) / 2.0 - (viewport.insetLeftDp - viewport.insetRightDp) / (2.0 * worldSize)
    val centerY = (top + bottom) / 2.0 - (viewport.insetTopDp - viewport.insetBottomDp) / (2.0 * worldSize)
    val worldX = c * centerX - s * centerY
    val worldY = s * centerX + c * centerY
    return CameraFit(
        center = GeoPoint(Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * worldY)))), worldX * 360.0 - 180.0),
        zoom = zoom,
    )
}

private data class ScreenPoint(val x: Double, val y: Double)

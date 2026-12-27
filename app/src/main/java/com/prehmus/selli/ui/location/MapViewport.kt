package com.prehmus.selli.ui.location

import com.prehmus.selli.domain.location.FitViewport

internal data class MapViewport(val topPx: Int, val bottomPx: Int, val fit: FitViewport)

/** Maps und „Beide“ nutzen denselben Ausschnitt. Bei einem Größenwechsel können die
 * Leisten noch die Maße des vorigen Frames haben. Mindestens ein Pixel bleibt frei.
 */
internal fun mapViewport(
    widthPx: Int,
    heightPx: Int,
    topOverlayPx: Int,
    bottomOverlayPx: Int,
    density: Float,
): MapViewport {
    val height = heightPx.coerceAtLeast(1)
    val bottom = bottomOverlayPx.coerceIn(0, height - 1)
    val top = topOverlayPx.coerceIn(0, height - bottom - 1)
    val widthDp = widthPx.coerceAtLeast(1) / density.toDouble()
    val heightDp = (height - top - bottom) / density.toDouble()
    // Nur Markerkopf, Beschriftung und Fuß benötigen hier noch einen Rand.
    val side = minOf(56.0, widthDp * 0.3)
    val fit = FitViewport(
        widthDp = widthDp,
        heightDp = heightDp,
        insetLeftDp = side,
        insetRightDp = side,
        insetTopDp = minOf(96.0, heightDp * 0.4),
        insetBottomDp = minOf(16.0, heightDp * 0.15),
    )
    return MapViewport(top, bottom, fit)
}

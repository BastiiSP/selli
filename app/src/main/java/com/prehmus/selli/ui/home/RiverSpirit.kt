package com.prehmus.selli.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.prehmus.selli.R
import com.prehmus.selli.ui.components.rememberReducedMotion
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Langsame Driftbewegung des Flussgeists, gemeinsam genutzt von der Wir-Zeit-Szene (dort in
 * drei Raumachsen) und der eigenständigen [RiverSpirit]-Figur. Teilerfremde Perioden
 * (11 s / 7 s / 13 s), damit die Bewegung nicht sichtbar taktet. Werte jeweils −1..1.
 */
internal object RiverSpiritMotion {
    fun sway(seconds: Float): Float = sin(TAU * seconds / 11f)

    fun drift(seconds: Float): Float = sin(TAU * seconds / 7f)

    fun depth(seconds: Float): Float = sin(TAU * seconds / 13f + 1f)
}

/**
 * Der Flussgeist als eigenständige Begleitfigur: driftet langsam und schwebend, ohne je
 * anzukommen. In der Wir-Zeit-Szene lebt er inzwischen räumlich über dem Teich; diese Fassung
 * bleibt für andere Flächen erhalten.
 *
 * Die Zeit wird im Layout-Block (`Modifier.offset { }`) gelesen statt in der Komposition — so
 * kostet jeder Frame nur ein Re-Layout. Bei systemweit ausgeschalteten Animationen steht er still.
 */
@Composable
fun RiverSpirit(
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
) {
    val clock = rememberSceneClock(running = !rememberReducedMotion())
    val density = LocalDensity.current
    val verticalRangePx = with(density) { 10.dp.toPx() }
    val horizontalRangePx = with(density) { 14.dp.toPx() }

    Image(
        painter = painterResource(R.drawable.spirit_river),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .size(size)
            .offset {
                val seconds = clock.floatValue
                IntOffset(
                    x = (RiverSpiritMotion.sway(seconds) * horizontalRangePx).roundToInt(),
                    y = (RiverSpiritMotion.drift(seconds) * verticalRangePx).roundToInt(),
                )
            },
    )
}

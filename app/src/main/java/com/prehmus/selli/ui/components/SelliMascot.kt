package com.prehmus.selli.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prehmus.selli.R

/**
 * Das Selli-Maskottchen — die illustrierten Posen (an Rußmännchen-Ästhetik
 * angelehnt) stammen aus der einmaligen Bildgenerierung und liegen als
 * statische WebP-Assets unter res/drawable-nodpi. Die Stimmung wählt die Pose;
 * mascot_traveling wird in der Wanderweg-Szene des Wir-Zeit-Countdowns verwendet.
 */
enum class MascotMood {
    /** Ruhiger Normalzustand (Header). */
    NEUTRAL,

    /** Beide sind frei — das Maskottchen freut sich sichtbar und hüpft. */
    HAPPY,

    /** Sync läuft — das Maskottchen "sammelt" Termine ein. */
    BUSY,

    PONDERING,

    /** Leerzustand: keine Termine am betrachteten Tag. */
    EMPTY,
}

@Composable
fun SelliMascot(
    mood: MascotMood,
    modifier: Modifier = Modifier,
    decorative: Boolean = false,
) {
    val painter = painterResource(
        when (mood) {
            MascotMood.NEUTRAL -> R.drawable.mascot_idle
            MascotMood.HAPPY -> R.drawable.mascot_celebrating
            MascotMood.BUSY -> R.drawable.mascot_loading
            MascotMood.EMPTY -> R.drawable.mascot_empty_state
            MascotMood.PONDERING -> R.drawable.mascot_pondering
        }
    )

    Image(
        painter = painter,
        contentDescription = if (decorative) null else when (mood) {
            MascotMood.NEUTRAL -> "Selli-Maskottchen"
            MascotMood.HAPPY -> "Selli-Maskottchen freut sich — ihr habt beide frei"
            MascotMood.BUSY -> "Selli-Maskottchen sammelt Termine ein"
            MascotMood.EMPTY -> "Selli-Maskottchen — keine Termine"
            MascotMood.PONDERING -> "Selli denkt nach"
        },
        modifier = modifier.size(64.dp).mascotMotion(mood),
    )
}

/** Nur die Zeichnung bewegt sich. Der Text und die Messung der Karte bleiben stabil. */
@Composable
private fun Modifier.mascotMotion(mood: MascotMood): Modifier {
    if (rememberReducedMotion()) return this
    val happy = mood == MascotMood.HAPPY
    val transition = rememberInfiniteTransition(label = "Selli")
    val phase = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (happy) 540 else 2400),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "Schweben",
    )
    return graphicsLayer {
        translationY = -(if (happy) 5.dp else 1.5.dp).toPx() * phase.value
        if (mood == MascotMood.BUSY) rotationZ = 4f * phase.value - 2f
    }
}

/** Das Fellknäul steht in der Wiese. Der begleitende Text beschreibt den Zustand. */
@Composable
internal fun MeadowPortrait(mood: MascotMood, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(width = size * 1.44f, height = size)) {
        SelliMascot(
            mood = mood,
            decorative = true,
            modifier = Modifier.align(Alignment.TopStart).size(size),
        )
        Image(
            painter = painterResource(R.drawable.story_flowers),
            contentDescription = null,
            modifier = Modifier.align(Alignment.BottomEnd).size(width = size * 1.3f, height = size * 0.63f),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SelliMascotPreview() {
    SelliMascot(mood = MascotMood.NEUTRAL)
}

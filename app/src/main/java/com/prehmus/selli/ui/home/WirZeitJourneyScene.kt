package com.prehmus.selli.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.prehmus.selli.R
import com.prehmus.selli.domain.countdown.WirZeitCountdown
import com.prehmus.selli.domain.countdown.WirZeitCountdownState
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.ui.components.rememberReducedMotion
import com.prehmus.selli.ui.theme.InkText
import com.prehmus.selli.ui.theme.MilkText
import com.prehmus.selli.ui.theme.NightBackground
import com.prehmus.selli.ui.theme.WarmSurface
import com.prehmus.selli.ui.theme.personColor

/**
 * Wir-Zeit-Countdown als räumliche Reise: Selli wandert über eine schwebende Insel zum Herztor,
 * der Flussgeist treibt über dem Teich, darunter zieht ein Wolkenmeer. Die Szene ist echte
 * Perspektivprojektion (siehe [JourneyProjector]) mit Tiefenstaffelung, Licht, Schatten und
 * langsamer Kameraparallaxe — gezeichnet nativ im Canvas, ohne Bildverformung.
 *
 * Die Überschrift erhält entsprechend ihrer tatsächlichen Höhe einen eigenen Farbverlauf.
 *
 * Die Szene füllt ihren Container vollständig und übernimmt Innenabstände, Text, Klickfläche und
 * Begleitfigur selbst; kompakte Höhen, schmale Displays und große Schrift sind berücksichtigt.
 */
internal const val SYNC_LABEL = "Selli sammelt eure Termine ein …"

@Composable
internal fun WirZeitCountdownScene(
    countdown: WirZeitCountdown,
    isSyncing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mood = countdown.state.toJourneyMood()
    val headline = journeyHeadline(countdown, isSyncing)
    val stateText = if (isSyncing) null else journeyStateDescription(countdown)
    val action = if (mood == JourneyMood.PONDERING) "Kalender öffnen" else "Wir-Zeit öffnen"
    BoxWithConstraints(
        modifier = modifier
            .semantics(mergeDescendants = true) {
                if (stateText != null) stateDescription = stateText
            }
            .clickable(role = Role.Button, onClickLabel = action, onClick = onClick),
    ) {
        Image(
            painter = painterResource(R.drawable.story_sky),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        val narrow = maxWidth < 300.dp
        val compact = maxHeight < 250.dp
        val roomy = !narrow && maxHeight >= 280.dp && LocalDensity.current.fontScale <= 1.3f
        Column(modifier = Modifier.fillMaxSize()) {
            JourneyHeadlineText(
                headline = headline,
                roomy = roomy,
                modifier = Modifier
                    .fillMaxWidth()
                    .headlineMist()
                    .padding(horizontal = if (narrow) 14.dp else 20.dp)
                    .padding(top = if (compact) 10.dp else 16.dp),
            )
            // Die volle Breite gehört dem Himmel. Nur der Text braucht seitliche Ränder.
            JourneyStage(
                mood = mood,
                walkingProgress = countdown.progress,
                isSyncing = isSyncing,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }
    }
}

@Immutable
private data class JourneyHeadline(val primary: String, val secondary: String?)

private fun journeyHeadline(countdown: WirZeitCountdown, isSyncing: Boolean): JourneyHeadline {
    val primary = when {
        isSyncing -> SYNC_LABEL
        countdown.state == WirZeitCountdownState.WALKING -> countdown.remainingText.replaceFirstChar { it.uppercase() }
        countdown.state == WirZeitCountdownState.ARRIVED_TODAY -> "Heute ist eure Wir-Zeit!"
        else -> "Noch keine Wir-Zeit geplant"
    }
    val secondary = when {
        isSyncing -> null
        countdown.state == WirZeitCountdownState.WALKING -> "bis zur nächsten Wir-Zeit"
        countdown.state == WirZeitCountdownState.ARRIVED_TODAY -> "Selli ist schon am Herztor"
        else -> "Im Kalender planen"
    }
    return JourneyHeadline(primary, secondary)
}

/** TalkBack-Zustand ergänzend zum vorgelesenen Text: wo Selli auf dem Weg steht. */
private fun journeyStateDescription(countdown: WirZeitCountdown): String = when (countdown.state) {
    WirZeitCountdownState.WALKING -> {
        val percent = (countdown.progress * 100f).toInt().coerceIn(0, 99)
        if (percent <= 0) "Selli steht noch am Anfang des Weges" else "Selli hat $percent Prozent des Weges geschafft"
    }
    WirZeitCountdownState.ARRIVED_TODAY -> "Selli ist am Herztor angekommen"
    WirZeitCountdownState.NONE_PLANNED -> "Selli wartet am Anfang des Weges"
}

private fun WirZeitCountdownState.toJourneyMood(): JourneyMood = when (this) {
    WirZeitCountdownState.WALKING -> JourneyMood.WALKING
    WirZeitCountdownState.ARRIVED_TODAY -> JourneyMood.ARRIVED
    WirZeitCountdownState.NONE_PLANNED -> JourneyMood.PONDERING
}

@Composable
private fun Modifier.headlineMist(): Modifier {
    val tint = if (isSystemInDarkTheme()) NightBackground else WarmSurface
    return drawWithCache {
        val fade = 32.dp.toPx().coerceAtMost(size.height * 0.6f)
        val height = size.height + fade
        val mist = Brush.verticalGradient(
            0f to tint.copy(alpha = 0.86f),
            (size.height / height) to tint.copy(alpha = 0.76f),
            1f to Color.Transparent,
            endY = height,
        )
        onDrawBehind { drawRect(mist, size = Size(size.width, height)) }
    }
}

@Composable
private fun JourneyHeadlineText(headline: JourneyHeadline, roomy: Boolean, modifier: Modifier) {
    val ink = if (isSystemInDarkTheme()) MilkText else InkText
    // Vollständiger Text auch bei großer Systemschrift. Nur das Bild teilt sich den Restplatz ein.
    Column(modifier = modifier) {
        Text(
            text = headline.primary,
            style = if (roomy) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
            color = ink,
        )
        headline.secondary?.let { secondary ->
            Text(
                text = secondary,
                style = MaterialTheme.typography.labelMedium,
                color = ink,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/**
 * Die eigentliche 3D-Bühne. Animierte Werte (Zeit, Übergänge) werden erst im
 * Draw-Block gelesen: ein Frame zeichnet neu, komponiert aber nicht neu. Die Zeitschleife läuft
 * gedrosselt auf ~30 fps und endet mit der Komposition bzw. bei ausgeschalteten Animationen.
 */
@Composable
private fun JourneyStage(
    mood: JourneyMood,
    walkingProgress: Float,
    isSyncing: Boolean,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = rememberReducedMotion()
    val dark = isSystemInDarkTheme()
    val purple = personColor(Person.MELLI)
    val green = personColor(Person.BASTI)
    val palette = remember(dark, purple, green) { JourneyPalette(dark, purple, green) }
    val terrain = ImageBitmap.imageResource(R.drawable.story_terrain)
    val renderer = remember(terrain) { JourneyRenderer(JourneyWorld(), terrain) }
    val frame = remember { JourneyFrame() }
    val clock = rememberSceneClock(running = !reduceMotion)

    val targetProgress = when (mood) {
        JourneyMood.WALKING -> walkingProgress.coerceIn(0f, 1f)
        JourneyMood.ARRIVED -> 1f
        JourneyMood.PONDERING -> 0f
    }
    // Ein Wechsel des Termins kann auch zwei nahe Werte liefern. Die Wegstrecke deshalb
    // immer direkt aus dem Kalender übernehmen und nur die Darstellung überblenden.
    val goalPresence = animateFloatAsState(
        targetValue = if (mood == JourneyMood.PONDERING) 0f else 1f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 600),
        label = "journeyGoalPresence",
    )
    val celebrate = animateFloatAsState(
        targetValue = if (mood == JourneyMood.ARRIVED) 1f else 0f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 700),
        label = "journeyCelebrate",
    )

    val poseRes = when {
        isSyncing -> R.drawable.mascot_loading
        mood == JourneyMood.WALKING -> R.drawable.mascot_traveling
        mood == JourneyMood.ARRIVED -> R.drawable.mascot_celebrating
        else -> R.drawable.mascot_pondering
    }
    val bitmap = ImageBitmap.imageResource(poseRes)
    val pose = remember(bitmap, poseRes) {
        // Fußpunkte im transparenten Rand der jeweiligen 512-px-Originale.
        when (poseRes) {
            R.drawable.mascot_traveling -> JourneyPose(bitmap, foot = 0.80f, traveling = true)
            R.drawable.mascot_pondering -> JourneyPose(bitmap, foot = 0.92f)
            else -> JourneyPose(bitmap, foot = 0.87f)
        }
    }
    val poseFade = remember(reduceMotion) { PoseCrossfade(pose) }
    LaunchedEffect(pose, reduceMotion) { poseFade.show(pose, instant = reduceMotion) }
    val spirit = ImageBitmap.imageResource(R.drawable.spirit_river)

    Canvas(modifier = modifier.clipToBounds()) {
        frame.time = clock.floatValue
        frame.mood = mood
        frame.syncing = isSyncing
        frame.progress = targetProgress
        frame.goalPresence = goalPresence.value
        frame.celebrate = celebrate.value
        frame.pose = if (reduceMotion) pose else poseFade.current
        frame.previousPose = poseFade.previous
        frame.poseBlend = poseFade.blend.value
        frame.spirit = spirit
        frame.animated = !reduceMotion
        renderer.draw(this, palette, frame)
    }
}

/** Sanfter Posenwechsel (z. B. Wandern → Laden) statt hartem Bildsprung. */
@Stable
private class PoseCrossfade(initial: JourneyPose) {
    var current by mutableStateOf(initial)
        private set
    var previous by mutableStateOf<JourneyPose?>(null)
        private set
    val blend = Animatable(1f)

    suspend fun show(next: JourneyPose, instant: Boolean) {
        if (next === current) return
        previous = current
        current = next
        if (instant) {
            blend.snapTo(1f)
            previous = null
            return
        }
        blend.snapTo(0f)
        try {
            blend.animateTo(1f, tween(durationMillis = POSE_FADE_MS))
        } finally {
            previous = null
        }
    }
}

/**
 * Szenenzeit in Sekunden, gedrosselt auf ~30 fps. Ohne Bewegung steht sie auf einer ruhigen
 * Ausgangspose. Der gemeinsame Zeitursprung vermeidet Sprünge bei langen Sitzungen.
 */
@Composable
internal fun rememberSceneClock(running: Boolean): FloatState {
    val clock = remember { mutableFloatStateOf(SCENE_REST_TIME) }
    LaunchedEffect(running) {
        if (!running) {
            clock.floatValue = SCENE_REST_TIME
            return@LaunchedEffect
        }
        var origin = -1L
        var lastTick = -1L
        while (true) {
            withInfiniteAnimationFrameNanos { now ->
                if (origin < 0L) origin = now
                // Feste Zeitfenster vermeiden, dass kleine Verzögerungen den nächsten
                // Frame auslassen. Auch nach einer Pause bleibt das Tempo gleich.
                val elapsed = now - origin
                val tick = elapsed / SCENE_FRAME_INTERVAL_NANOS
                if (tick != lastTick) {
                    lastTick = tick
                    clock.floatValue = SCENE_REST_TIME + elapsed / 1_000_000_000f
                }
            }
        }
    }
    return clock
}

private const val POSE_FADE_MS = 320
private const val SCENE_REST_TIME = 2.4f
private const val SCENE_FRAME_INTERVAL_NANOS = 1_000_000_000L / 30

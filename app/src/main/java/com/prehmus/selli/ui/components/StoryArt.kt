package com.prehmus.selli.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.prehmus.selli.R
import com.prehmus.selli.domain.model.Person
import com.prehmus.selli.ui.theme.personColor
import kotlin.math.roundToInt

/** Die sechs Aquarelle liegen in einem gemeinsamen Raster mit drei Spalten. */
internal enum class StoryMotif(val column: Int, val row: Int) {
    HOUSEHOLD(0, 0), IDEAS(1, 0), EXPENSES(2, 0),
    CALENDAR(0, 1), LOCATION(1, 1), MEADOW(2, 1),
}

private val LocalArt = staticCompositionLocalOf<ImageBitmap?> { null }
private val LocalMeadow = staticCompositionLocalOf<ImageBitmap?> { null }

/** Header, Karten und Dialoge teilen sich die dekodierten Bilder. */
@Composable
internal fun StoryIllustrations(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalArt provides ImageBitmap.imageResource(R.drawable.story_art),
        LocalMeadow provides ImageBitmap.imageResource(R.drawable.story_meadow),
        content = content,
    )
}

@Composable
internal fun StoryArt(motif: StoryMotif, modifier: Modifier = Modifier) {
    val atlas = LocalArt.current ?: ImageBitmap.imageResource(R.drawable.story_art)
    val painter = remember(atlas, motif) {
        val cell = IntSize(atlas.width / 3, atlas.height / 2)
        BitmapPainter(
            image = atlas,
            srcOffset = IntOffset(motif.column * cell.width, motif.row * cell.height),
            srcSize = cell,
            filterQuality = FilterQuality.Medium,
        )
    }
    Image(painter = painter, contentDescription = null, modifier = modifier)
}

/** Verblasst am unteren Blattrand, damit Konten, Summen und Kalenderdaten lesbar bleiben. */
@Composable
internal fun Modifier.storyPaper(): Modifier {
    val paper = MaterialTheme.colorScheme.background
    val landscape = LocalMeadow.current ?: ImageBitmap.imageResource(R.drawable.story_meadow)
    val strength = if (isSystemInDarkTheme()) 0.14f else 0.12f
    return clipToBounds().drawWithCache {
        val width = size.width.roundToInt()
        val height = (size.width * landscape.height / landscape.width).roundToInt()
            .coerceAtMost(184.dp.roundToPx()).coerceAtLeast(1)
        val top = size.height.roundToInt() - height
        val wash = Brush.verticalGradient(
            colors = listOf(paper, paper.copy(alpha = 0f)),
            startY = top.toFloat(),
            endY = size.height,
        )
        onDrawBehind {
            drawRect(paper)
            if (width > 0) {
                val sourceHeight = minOf(landscape.height, landscape.width * height / width)
                drawImage(
                    landscape,
                    srcOffset = IntOffset(0, landscape.height - sourceHeight),
                    srcSize = IntSize(landscape.width, sourceHeight),
                    dstOffset = IntOffset(0, top),
                    dstSize = IntSize(width, height),
                    alpha = strength,
                )
                drawRect(wash)
            }
        }
    }
}

/** Die Mühle liegt rechts vom Schriftzug. Der Verlauf schützt die Schrift auch bei 200 %. */
@Composable
internal fun Modifier.storyBanner(): Modifier {
    val landscape = LocalMeadow.current ?: ImageBitmap.imageResource(R.drawable.story_meadow)
    val start = personColor(Person.MELLI)
    val end = personColor(Person.BASTI)
    return drawWithCache {
        val scale = maxOf(size.width / landscape.width, size.height / landscape.height)
        val width = (landscape.width * scale).roundToInt().coerceAtLeast(1)
        val height = (landscape.height * scale).roundToInt().coerceAtLeast(1)
        val offset = IntOffset(
            ((size.width - width) * 0.62f).roundToInt(),
            ((size.height - height) * 0.32f).roundToInt(),
        )
        val veil = Brush.horizontalGradient(
            0f to start, 0.3f to start,
            0.6f to start.copy(alpha = 0.04f),
            0.85f to end.copy(alpha = 0.08f),
            1f to end.copy(alpha = 0.68f),
        )
        onDrawBehind {
            drawImage(landscape, dstOffset = offset, dstSize = IntSize(width, height))
            drawRect(veil)
        }
    }
}

/** Gemeinsame, unbeschriftete Bühne für die Begrüßung und das Profil. */
@Composable
internal fun StoryPanorama(modifier: Modifier = Modifier) {
    val landscape = LocalMeadow.current ?: ImageBitmap.imageResource(R.drawable.story_meadow)
    Image(
        bitmap = landscape,
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.Crop,
    )
}

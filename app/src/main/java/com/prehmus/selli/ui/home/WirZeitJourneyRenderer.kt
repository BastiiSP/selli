package com.prehmus.selli.ui.home

import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import android.graphics.Paint as AndroidPaint
import android.graphics.Rect as SourceRect

/** Anker relativ zur Bildhöhe, unabhängig von transparenten Rändern der einzelnen WebPs. */
internal class JourneyPose(val image: ImageBitmap, val foot: Float, val traveling: Boolean = false)

/**
 * Werte eines einzelnen Frames. Wird im Draw-Block befüllt (dort werden die animierten States
 * gelesen) — so löst jeder Frame nur ein Neuzeichnen aus, keine Recomposition.
 */
internal class JourneyFrame {
    var time = 0f
    var mood = JourneyMood.WALKING
    var syncing = false

    /** Weganteil 0..1 (Kalenderfortschritt, ohne künstlichen Vorlauf). */
    var progress = 0f

    /** 1 = Ziel steht fest (Tor mit Herz), 0 = noch keins (Tor nur angedeutet). */
    var goalPresence = 1f

    /** 1 = heute ist Wir-Zeit (Feiern), 0 = nicht. */
    var celebrate = 0f
    var pose: JourneyPose? = null
    var previousPose: JourneyPose? = null
    var poseBlend = 1f
    var spirit: ImageBitmap? = null
    var animated = true
}

/**
 * Zeichnet die schwebende Insel per Maleralgorithmus: Vögel → Felskörper →
 * Wasserfall → Dunst → Wiese → Teich, Bach, Weg, Gräser → Schatten →
 * tiefensortierte Objekte (Bäume, Laternen, Tor, Selli, Flussgeist) → Effekte.
 *
 * Alle Pfade, Pinsel und Strichstile werden wiederverwendet bzw. nur bei Größen- oder
 * Themenwechsel neu erzeugt.
 */
internal class JourneyRenderer(private val world: JourneyWorld, terrain: ImageBitmap) {
    private val terrainBitmap = terrain.asAndroidBitmap()
    private val terrainPaint = AndroidPaint(AndroidPaint.FILTER_BITMAP_FLAG)
    private val textureMatrix = Matrix()
    private val textureRect = RectF(0f, 0f, 1f, 1f)
    private val textureCorners = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
    private val projectedCorners = FloatArray(8)
    private val strips = Array(3) { row ->
        // Die äußeren Pinselränder nicht in den Nachbarstreifen hineinfiltern.
        SourceRect(4, terrain.height * row / 3 + 6, terrain.width - 4, terrain.height * (row + 1) / 3 - 6)
    }

    private val projector = JourneyProjector()

    private val underPath = Path()
    private val topPath = Path()
    private val ribbonPath = Path()
    private val waterfallPath = Path()
    private val pondPath = Path()
    private val gatePath = Path()
    private val scratchPath = Path()
    private val heartPath = unitHeart()
    private val foliagePaths = Array(3) { Path() }
    private lateinit var crowns: Array<ImageBitmap>
    private lateinit var moss: ImageBitmap
    private val heartStroke = Stroke(width = 0.075f, join = StrokeJoin.Round)

    private var configuredWidth = -1f
    private var configuredHeight = -1f
    private var configuredDensity = -1f
    private var configuredPalette: JourneyPalette? = null
    private var dp = 1f
    private var hairline = Stroke(width = 1f)
    private var rimStroke = Stroke(width = 1f)
    private var gateStroke = Stroke(width = 1f)
    private var ghostStroke = Stroke(width = 1f)
    private var sideBrush: Brush = SolidColor(Color.Transparent)
    private var topBrush: Brush = SolidColor(Color.Transparent)
    private var waterfallBrush: Brush = SolidColor(Color.Transparent)
    private var heartBrush: Brush = SolidColor(Color.Transparent)
    private var glow: Brush = SolidColor(Color.Transparent)
    private var mist: Brush = SolidColor(Color.Transparent)
    private var gateRim = Stroke(width = 1f)
    private var spiritShadow: Brush = SolidColor(Color.Transparent)

    // Pro Frame aktualisierte Lage der beweglichen Figuren.
    private var mascotX = 0f
    private var mascotZ = 0f
    private var facesRight = false
    private var mascotLift = 0f
    private var mascotTilt = 0f
    private var spiritX = 0f
    private var spiritY = 0f
    private var spiritZ = 0f
    private var spiritTilt = 0f
    private var mascotDone = false
    private var spiritDone = false

    fun draw(scope: DrawScope, palette: JourneyPalette, frame: JourneyFrame) {
        val width = scope.size.width
        val height = scope.size.height
        if (width < 8f || height < 8f) return
        if (width != configuredWidth || height != configuredHeight ||
            scope.density != configuredDensity || palette !== configuredPalette
        ) {
            configure(scope, palette)
        }
        val t = frame.time
        projector.shiftX = if (frame.animated) CAMERA_SWAY_X * sin(TAU * t / 17f) else 0f
        projector.shiftY = if (frame.animated) CAMERA_SWAY_Y * sin(TAU * t / 23f + 0.7f) else 0f
        val mascotS = mascotDistance(frame)
        updateMascot(frame, mascotS, t)
        updateSpirit(t)

        with(scope) {
            drawBirds(palette, t)
            drawIslandBody(palette)
            drawIvy(palette, t)
            drawWaterfall(palette, frame, t)
            drawMist(t)
            drawIslandTop(palette)
            drawPond(palette, frame, t)
            drawStream(palette, frame, t)
            drawTrail(palette, frame, mascotS)
            drawShadows(palette, frame)
            drawTufts(palette, frame, t)
            drawObjects(palette, frame, mascotS, t)
            drawEffects(palette, frame, t)
        }
    }

    // ---------------------------------------------------------------- Einrichtung

    private fun configure(scope: DrawScope, palette: JourneyPalette) {
        val w = scope.size.width
        val h = scope.size.height
        dp = scope.density
        projector.configure(
            world = world,
            left = w * 0.03f,
            top = h * 0.08f,
            right = w * 0.97f,
            bottom = h * 0.94f,
            swayX = CAMERA_SWAY_X,
            swayY = CAMERA_SWAY_Y,
        )
        projector.shiftX = 0f
        projector.shiftY = 0f

        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var topMinY = Float.MAX_VALUE
        var topMaxY = -Float.MAX_VALUE
        for (r in 0 until world.ringCount) {
            for (i in 0 until world.ringVertices) {
                if (!projector.project(world.ringX[r][i], world.ringY[r], world.ringZ[r][i])) continue
                minX = min(minX, projector.x)
                maxX = max(maxX, projector.x)
                if (r == 0) {
                    topMinY = min(topMinY, projector.y)
                    topMaxY = max(topMaxY, projector.y)
                }
            }
        }
        if (minX >= maxX) {
            minX = 0f
            maxX = w
        }
        if (topMinY >= topMaxY) {
            topMinY = 0f
            topMaxY = h
        }
        sideBrush = Brush.horizontalGradient(
            colors = listOf(palette.rockShade, palette.rock, palette.rockLight),
            startX = minX,
            endX = maxX,
        )
        topBrush = Brush.verticalGradient(
            colors = listOf(palette.grassEdge, palette.meadow, palette.leafLight, palette.grassEdge),
            startY = topMinY,
            endY = topMaxY,
        )
        projector.project(world.fallTopX, 0f, world.fallTopZ)
        val fallTop = projector.y
        projector.project(world.fallBottomX, FALL_DROP, world.fallBottomZ)
        val fallBottom = max(projector.y, fallTop + 1f)
        waterfallBrush = Brush.verticalGradient(
            colors = listOf(palette.shallows, palette.stream, palette.shallows.copy(alpha = 0f)),
            startY = fallTop,
            endY = fallBottom,
        )
        if (configuredPalette !== palette) {
            terrainPaint.colorFilter = if (palette.dark) {
                ColorMatrixColorFilter(
                    floatArrayOf(
                        0.62f, 0f, 0f, 0f, 3f,
                        0f, 0.66f, 0f, 0f, 5f,
                        0f, 0f, 0.79f, 0f, 14f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                )
            } else {
                null
            }
            spiritShadow = Brush.radialGradient(
                colors = listOf(palette.shade(0.61f), palette.shade(0.38f), palette.shade(0f)),
                center = Offset.Zero,
                radius = 1f,
            )
            // Blattwerk im Software-Canvas zwischenspeichern, im Bildlauf nur noch projizieren.
            crowns = Array(world.treeX.size) { i -> foliage(palette, i, blossom = i == 2 || i == 4) }
            moss = foliage(palette, 29, blossom = false)
            glow = Brush.radialGradient(
                colors = listOf(palette.firefly, palette.ember.copy(alpha = 0.45f), palette.ember.copy(alpha = 0f)),
                center = Offset.Zero,
                radius = 1f,
            )
            mist = Brush.radialGradient(
                colors = listOf(palette.mist.copy(alpha = 0.55f), palette.mist.copy(alpha = 0f)),
                center = Offset.Zero,
                radius = 1f,
            )
        }
        heartBrush = Brush.horizontalGradient(
            colors = listOf(palette.purple, palette.green),
            startX = -0.5f,
            endX = 0.5f,
        )
        hairline = Stroke(width = 1f * dp)
        rimStroke = Stroke(width = 1.6f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
        projector.project(world.goalX, 0f, world.goalZ)
        val gateWidth = max(0.95f * dp, 0.058f * projector.k)
        gateStroke = Stroke(width = gateWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        gateRim = Stroke(width = gateWidth * 2.65f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        ghostStroke = Stroke(
            width = gateWidth * 0.55f,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * dp, 5f * dp)),
        )

        configuredWidth = w
        configuredHeight = h
        configuredDensity = scope.density
        configuredPalette = palette
    }

    // ---------------------------------------------------------------- Figuren

    private fun mascotDistance(frame: JourneyFrame): Float {
        val length = world.path.length
        val walkable = if (frame.mood == JourneyMood.ARRIVED) length - ARRIVAL_OFFSET else length - GATE_CLEARANCE
        return frame.progress.coerceIn(0f, 1f) * walkable
    }

    private fun updateMascot(frame: JourneyFrame, distance: Float, t: Float) {
        world.path.locate(distance)
        mascotX = world.path.px
        mascotZ = world.path.pz
        // Ein Stück vorausblicken, damit die Figur schon in die nächste Kurve schaut.
        world.path.locate(distance + 0.65f)
        facesRight = world.path.px >= mascotX
        if (!frame.animated) {
            mascotLift = 0f
            mascotTilt = 0f
            return
        }
        when {
            frame.syncing -> {
                mascotLift = 0.025f * (0.5f + 0.5f * sin(TAU * t / 0.55f))
                mascotTilt = 5f * sin(TAU * t / 1.1f)
            }
            frame.mood == JourneyMood.ARRIVED -> {
                mascotLift = 0.2f * abs(sin(PI_F * t / 0.62f))
                mascotTilt = 4f * sin(TAU * t / 1.24f)
            }
            frame.mood == JourneyMood.WALKING -> {
                mascotLift = 0.035f * abs(sin(PI_F * t / 0.45f))
                mascotTilt = 2.5f * sin(TAU * t / 0.9f)
            }
            else -> {
                mascotLift = 0f
                mascotTilt = 3f * sin(TAU * t / 5f)
            }
        }
    }

    private fun updateSpirit(t: Float) {
        // Links über der Wasserfläche bleibt die Silhouette auch beim Schwenk vor der Kirschkrone frei.
        spiritX = world.spiritX - 0.5f + 0.22f * RiverSpiritMotion.sway(t)
        spiritY = world.spiritY + 0.22f * RiverSpiritMotion.drift(t)
        spiritZ = world.spiritZ + 0.25f * RiverSpiritMotion.depth(t)
        spiritTilt = 5f * RiverSpiritMotion.sway(t)
    }

    // ---------------------------------------------------------------- Luft und Licht

    private fun DrawScope.drawBirds(palette: JourneyPalette, t: Float) {
        val flight = frac(t / 44f + 0.08f)
        val spacing = size.minDimension * 0.038f
        for (i in 0..2) {
            val x = flight * size.width - i * spacing * 1.6f
            val y = size.height * 0.17f + spacing * (sin(t * 0.36f + i) + if (i == 1) 0.7f else -0.5f)
            val wing = spacing * (0.53f - 0.09f * i)
            val flap = wing * (0.22f + 0.4f * sin(t * 3.8f - i))
            val fade = (min(x, size.width - x) / (spacing * 2f)).coerceIn(0f, 1f)
            scratchPath.reset()
            scratchPath.moveTo(x - wing, y - flap)
            scratchPath.quadraticTo(x - wing * 0.33f, y - wing * 0.42f, x, y)
            scratchPath.quadraticTo(x + wing * 0.33f, y - wing * 0.42f, x + wing, y - flap)
            scratchPath.quadraticTo(x + wing * 0.45f, y - wing * 0.2f, x, y + wing * 0.22f)
            scratchPath.quadraticTo(x - wing * 0.45f, y - wing * 0.2f, x - wing, y - flap)
            drawPath(scratchPath, palette.distantInk, alpha = 0.68f * fade)
        }
    }

    private fun DrawScope.drawMist(t: Float) {
        for (i in 0..2) {
            projector.project((i - 1) * 2.3f + 0.74f * sin(t * 0.19f + i), -4.8f + 0.3f * i, 5f)
            halo(mist, Offset(projector.x, projector.y), 2.7f * projector.k, 0.78f, aspect = 0.24f)
        }
    }

    private fun DrawScope.halo(brush: Brush, at: Offset, radius: Float, opacity: Float, aspect: Float = 1f) {
        withTransform({
            translate(at.x, at.y)
            scale(radius, radius * aspect, pivot = Offset.Zero)
        }) {
            drawCircle(brush, radius = 1f, center = Offset.Zero, alpha = opacity)
        }
    }

    // ---------------------------------------------------------------- Insel

    /**
     * Die vier Bildecken liegen fest im Raum. Die projektive Abbildung folgt damit derselben
     * Kamerafahrt wie der Umriss. Weg und Gras liegen auf dem Boden, der Fels an der Stirnseite.
     */
    private fun DrawScope.drawTerrain(row: Int, alpha: Int) {
        val cliff = row == CLIFF
        val extent = if (cliff) 5.2f else 4.7f
        for (corner in 0..3) {
            val x = if (corner == 0 || corner == 3) -extent else extent
            val top = corner < 2
            if (cliff) {
                projector.project(x, if (top) 1.15f else -5.9f, if (top) 4.8f else 5f)
            } else {
                projector.project(x, 0f, world.centerZ + if (top) 3.6f else -3.6f)
            }
            projectedCorners[2 * corner] = projector.x
            projectedCorners[2 * corner + 1] = projector.y
        }
        if (!textureMatrix.setPolyToPoly(textureCorners, 0, projectedCorners, 0, 4)) return
        terrainPaint.alpha = alpha
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val saved = native.save()
            native.concat(textureMatrix)
            native.drawBitmap(terrainBitmap, strips[row], textureRect, terrainPaint)
            native.restoreToCount(saved)
        }
    }

    private fun DrawScope.drawIslandBody(palette: JourneyPalette) {
        buildRockSilhouette()
        drawPath(underPath, sideBrush)
        clipPath(underPath) {
            drawTerrain(CLIFF, 226)
            // Kurze Moospolster an einzelnen Felsvorsprüngen, ohne die gemalten Brüche zu verdecken.
            for (r in 4 downTo 2) {
                for (i in world.ringVertices / 2 until world.ringVertices step 3) {
                    val y = world.ringY[r] + 0.18f * sin(i * 5.2f + r)
                    projector.project(world.ringX[r][i], y, world.ringZ[r][i])
                    val w = projector.k * (0.53f + 0.16f * cos(i * 2.7f))
                    groundCover(projector.x, projector.y, w, w * 0.3f)
                }
            }
        }
        drawPath(underPath, palette.shade(0.07f))
    }

    private fun DrawScope.groundCover(x: Float, y: Float, width: Float, height: Float) {
        withTransform({
            translate(x, y)
            scale(width / moss.width, height / moss.height, pivot = Offset.Zero)
            translate(-0.5f * moss.width, -0.5f * moss.height)
        }) {
            drawImage(moss, topLeft = Offset.Zero)
        }
    }

    private fun DrawScope.drawIvy(palette: JourneyPalette, t: Float) {
        // Blätter pro Farbton bündeln. Die Wiese nutzt dieselben Pfade danach erneut.
        for (path in foliagePaths) path.reset()
        val n = world.ringVertices
        for (j in n / 2 until n) {
            val next = (j + 1) % n
            val x = world.ringX[0][j]
            val z = world.ringZ[0][j]
            if (abs(x - world.fallTopX) < 0.34f) continue
            projector.project(x, 0f, z)
            val rootX = projector.x
            val rootY = projector.y
            val k = projector.k
            val count = 3 + (j * 7) % 8
            val sway = sin(t * 1.1f + x) * 0.046f
            var previous = Offset(rootX, rootY)
            for (step in 1..count) {
                val fraction = step.toFloat() / count
                val dx = 0.065f * sin(step * 0.67f + j) + sway * fraction
                val at = Offset(rootX + dx * k, rootY + 0.103f * k * step)
                drawLine(palette.leafShade, previous, at, max(1f, 0.013f * k))
                val side = if ((step + j) % 2 == 0) -1f else 1f
                val length = k * (0.12f - fraction * 0.048f)
                val leaf = at + Offset(side * length * (0.73f + 0.21f * cos(j + step * 2f)), length * 0.72f)
                val path = foliagePaths[if (step % 3 == 0) 1 else 0]
                path.moveTo(at.x, at.y)
                path.quadraticTo(leaf.x, at.y, leaf.x, leaf.y)
                path.quadraticTo(at.x, leaf.y, at.x, at.y)
                path.close()
                previous = at
            }
            if (j % 4 == 1) {
                flower(palette.lilacLight, previous, 0.059f * k, palette.ember)
            }
            projector.project((x + world.ringX[0][next]) * 0.5f, 0f, (z + world.ringZ[0][next]) * 0.5f)
            groundCover(projector.x, projector.y + 0.065f * k, k * 0.96f, k * (0.54f + 0.15f * sin(j * 3.6f)))
            groundCover(rootX, rootY, k * 0.57f, k * 0.4f)
        }
        drawPath(foliagePaths[0], palette.leafShade)
        drawPath(foliagePaths[1], palette.leaf)
    }

    private fun buildRockSilhouette() {
        underPath.reset()
        for (r in 0 until world.ringCount) {
            var left = Float.MAX_VALUE
            var right = -Float.MAX_VALUE
            var yLeft = 0f
            var yRight = 0f
            for (i in 0 until world.ringVertices) {
                projector.project(world.ringX[r][i], world.ringY[r], world.ringZ[r][i])
                if (projector.x < left) {
                    left = projector.x
                    yLeft = projector.y
                }
                if (projector.x > right) {
                    right = projector.x
                    yRight = projector.y
                }
            }
            if (r == 0) underPath.moveTo(left, yLeft) else underPath.lineTo(left, yLeft)
            rightEdges[2 * r] = right
            rightEdges[2 * r + 1] = yRight
        }
        for (r in world.ringCount - 1 downTo 0) underPath.lineTo(rightEdges[2 * r], rightEdges[2 * r + 1])
        underPath.close()
    }

    private val rightEdges = FloatArray(world.ringCount * 2)

    private fun DrawScope.drawWaterfall(palette: JourneyPalette, frame: JourneyFrame, t: Float) {
        // Ungleich breite Wassersträhnen. Die Fallhöhe wächst quadratisch mit der Flugzeit.
        waterfallPath.reset()
        for (i in 0..10) {
            val age = i / 10f
            fallPoint(age, -1f - 0.06f * sin(age * 12f))
            if (i == 0) {
                waterfallPath.moveTo(projector.x, projector.y)
            } else {
                waterfallPath.lineTo(projector.x, projector.y)
            }
        }
        for (i in 10 downTo 0) {
            val age = i / 10f
            fallPoint(age, 1f + 0.08f * sin(age * 10f))
            waterfallPath.lineTo(projector.x, projector.y)
        }
        waterfallPath.close()
        drawPath(waterfallPath, waterfallBrush, alpha = 0.9f)
        for (i in 0..8) {
            val lateral = (i - 4) * 0.24f + 0.052f * sin(i * 4.3f)
            val end = 0.68f + 0.22f * cos(i * 1.7f)
            scratchPath.reset()
            fallPoint(0f, lateral)
            scratchPath.moveTo(projector.x, projector.y)
            val width = 0.05f + 0.14f * abs(sin(1.7f * i))
            for (j in 1..6) {
                val age = end * j / 6f
                fallPoint(age, lateral + width * sin(j * PI_F / 6f))
                scratchPath.lineTo(projector.x, projector.y)
            }
            for (j in 5 downTo 1) {
                fallPoint(end * j / 6f, lateral - 0.042f)
                scratchPath.lineTo(projector.x, projector.y)
            }
            scratchPath.close()
            drawPath(scratchPath, if (i % 3 == 0) palette.stream else palette.shallows, alpha = 0.66f)
            val phase = if (frame.animated) frac(t * 0.68f + i * 0.37f) else frac(i * 0.23f)
            fallPoint(phase, lateral)
            val at = Offset(projector.x, projector.y)
            val streak = max(0.65f * dp, 0.023f * projector.k)
            fallPoint(min(1f, phase + 0.12f), lateral)
            drawLine(palette.light(0.76f * (1f - phase)), at, Offset(projector.x, projector.y), streak, StrokeCap.Round)
            if (phase > 0.67f) {
                val drop = Offset(projector.x + 0.14f * projector.k * sin(i * 3.8f), projector.y)
                drawCircle(palette.shallows, streak * 0.9f, drop, alpha = 0.55f * sin(phase * PI_F))
            }
        }
        if (projector.project(world.fallBottomX, FALL_DROP + 0.1f, world.fallBottomZ)) {
            val k = projector.k
            val c = Offset(projector.x, projector.y)
            halo(mist, c, k * 0.84f, 0.86f, aspect = 0.52f)
        }
    }

    /** Flugzeit von der Kante (0) bis zum Sprühnebel (1), quer dazu der Abstand vom Kern. */
    private fun fallPoint(age: Float, lateral: Float) {
        val spread = FALL_TOP_HALF + (FALL_BOTTOM_HALF - FALL_TOP_HALF) * age * age
        val x = world.fallTopX + (world.fallBottomX - world.fallTopX) * age + world.fallSpanX * spread * lateral
        val z = world.fallTopZ + (world.fallBottomZ - world.fallTopZ) * age + world.fallSpanZ * spread * lateral
        projector.project(x, FALL_DROP * age * age, z)
    }

    private fun DrawScope.drawIslandTop(palette: JourneyPalette) {
        topPath.reset()
        for (i in 0 until world.ringVertices) {
            projector.project(world.ringX[0][i], 0f, world.ringZ[0][i])
            if (i == 0) topPath.moveTo(projector.x, projector.y) else topPath.lineTo(projector.x, projector.y)
        }
        topPath.close()
        drawPath(topPath, topBrush)
        clipPath(topPath) {
            drawTerrain(MEADOW, 197)
            for (i in 0 until world.tuftCount step 2) {
                val x = world.tuftX[i]
                val z = world.tuftZ[i]
                val tone = if (i % 4 == 0) palette.grassTip else palette.grassBlade
                flatOval(tone.copy(alpha = 0.075f), x, 0f, z, 0.47f + 0.17f * sin(i * 0.7f), 0.2f)
                flatOval(tone.copy(alpha = 0.105f), x + 0.12f, 0f, z + 0.08f, 0.19f, 0.07f)
            }
        }
    }

    private fun DrawScope.drawPond(palette: JourneyPalette, frame: JourneyFrame, t: Float) {
        pondPath.reset()
        for (j in 0 until POND_SEGMENTS) {
            val phi = TAU * j / POND_SEGMENTS
            projector.project(
                world.pondX + world.pondRadiusX * cos(phi),
                0f,
                world.pondZ + world.pondRadiusZ * sin(phi),
            )
            if (j == 0) pondPath.moveTo(projector.x, projector.y) else pondPath.lineTo(projector.x, projector.y)
        }
        pondPath.close()
        drawPath(pondPath, palette.shallows)
        drawPath(pondPath, palette.stream, style = rimStroke)

        // Spiegelung des Flussgeists im Teich.
        val spirit = frame.spirit
        if (spirit != null && projector.project(spiritX, 0f, spiritZ)) {
            val waterY = projector.y
            if (projector.project(spiritX, spiritY, spiritZ)) {
                val cx = projector.x
                val cy = projector.y
                val h = SPIRIT_HEIGHT * projector.k
                clipPath(pondPath) {
                    withTransform({ scale(1f, -1f, pivot = Offset(cx, waterY)) }) {
                        drawPoseImage(spirit, cx, cy + h / 2f, h, 0.2f, spiritTilt)
                    }
                }
            }
        }

        val rippleX = world.pondX + (spiritX - world.pondX) * 0.5f
        val rippleZ = world.pondZ + (spiritZ - world.pondZ) * 0.5f
        for (i in 0 until 2) {
            val life = if (frame.animated) frac(t / 3.4f + i * 0.5f) else 0.3f + i * 0.35f
            flatOval(
                color = palette.light(0.5f * (1f - life)),
                x = rippleX,
                y = 0f,
                z = rippleZ,
                rx = world.pondRadiusX * (0.2f + 0.6f * life),
                rz = world.pondRadiusZ * (0.2f + 0.6f * life),
                style = hairline,
            )
        }
    }

    private fun DrawScope.drawStream(palette: JourneyPalette, frame: JourneyFrame, t: Float) {
        val stream = world.stream
        if (buildRibbon(ribbonPath, stream, 0f, stream.length, 0.21f, 0.31f)) {
            drawPath(ribbonPath, palette.grassBlade)
        }
        if (buildRibbon(ribbonPath, stream, 0f, stream.length, 0.18f, 0.29f)) {
            drawPath(ribbonPath, palette.shallows)
        }
        if (buildRibbon(ribbonPath, stream, 0f, stream.length, 0.12f, 0.21f)) {
            drawPath(ribbonPath, palette.stream)
        }
        val dash = max(1f, 1.4f * dp)
        for (i in 0 until 7) {
            val phase = if (frame.animated) frac(t * 0.32f + i / 7f) else i / 7f
            val d = phase * stream.length
            stream.locate(d)
            if (!projector.project(stream.px, 0f, stream.pz)) continue
            val x0 = projector.x
            val y0 = projector.y
            val flash = max(0f, sin(phase * TAU * 3f + i))
            val glint = 0.11f * projector.k * flash
            drawLine(palette.stones, Offset(x0 - glint, y0), Offset(x0 + glint, y0), dash * 0.6f, alpha = flash)
            stream.locate(d + 0.18f)
            if (!projector.project(stream.px, 0f, stream.pz)) continue
            drawLine(
                color = palette.light(0.75f * sin(PI_F * phase)),
                start = Offset(x0, y0),
                end = Offset(projector.x, projector.y),
                strokeWidth = dash,
                cap = StrokeCap.Round,
            )
        }
    }

    private fun DrawScope.drawTrail(palette: JourneyPalette, frame: JourneyFrame, mascotS: Float) {
        val path = world.path
        val length = path.length
        val pondering = frame.mood == JourneyMood.PONDERING
        if (buildRibbon(ribbonPath, path, 0f, length, 0.365f, 0.3f)) {
            drawPath(ribbonPath, palette.bark, alpha = 0.4f)
        }
        if (buildRibbon(ribbonPath, path, 0f, length, 0.33f, 0.27f)) {
            drawPath(ribbonPath, palette.trail)
            clipPath(ribbonPath) { drawTerrain(EARTH, 227) }
        }
        // Trittsteine liegen fest auf dem Weg und rutschen nicht mit Selli mit.
        val firstIndex = floor((mascotS + 0.25f) / STONE_SPACING).toInt() + 1
        var index = firstIndex
        var d = index * STONE_SPACING
        val stoneAlpha = if (pondering) 0.65f else 1f
        while (d < length - 0.15f) {
            path.locate(d)
            val side = if (index % 2 == 0) 0.09f else -0.09f
            flatOval(
                color = palette.stones.copy(alpha = stoneAlpha),
                x = path.px + path.pnx * side,
                y = 0f,
                z = path.pz + path.pnz * side,
                rx = 0.075f,
                rz = 0.06f,
            )
            index++
            d = index * STONE_SPACING
        }
        if (buildRibbon(ribbonPath, path, 0f, mascotS, 0.3f, 0.26f)) {
            drawPath(ribbonPath, palette.litTrail, alpha = 0.49f)
            if (buildRibbon(ribbonPath, path, 0f, mascotS, 0.16f, 0.12f)) {
                drawPath(ribbonPath, palette.stones, alpha = 0.39f)
            }
            if (buildRibbon(ribbonPath, path, 0f, mascotS, 0.072f, 0.054f)) {
                drawPath(ribbonPath, palette.stones, alpha = 0.8f)
            }
        }
    }

    private fun DrawScope.drawTufts(palette: JourneyPalette, frame: JourneyFrame, t: Float) {
        for (path in foliagePaths) path.reset()
        for (i in 0 until world.tuftCount) {
            val x = world.tuftX[i]
            val z = world.tuftZ[i]
            if (!projector.project(x, 0f, z)) continue
            val bx = projector.x
            val by = projector.y
            val k = projector.k
            val phase = world.tuftPhase[i]
            val gust = if (frame.animated) 0.065f * sin(TAU * t / 4.7f - x + z * 0.5f + phase * 0.13f) else 0f
            val h = k * (0.155f + 0.07f * sin(phase))
            val spread = 0.04f + 0.013f * cos(phase)
            val blades = 2 + i % 4
            for (b in 0 until blades) {
                val path = foliagePaths[(i + b) % 3]
                val side = b - (blades - 1) * 0.5f
                val variation = sin(phase + b * 2.3f)
                val base = bx + side * spread * k
                val tip = base + (gust + side * 0.041f + 0.033f * variation) * k
                val height = h * (0.92f + 0.23f * variation - 0.1f * abs(side))
                val half = k * (0.018f + 0.006f * variation)
                path.moveTo(base - half, by)
                path.quadraticTo(base, by - height * 0.62f, tip, by - height)
                path.lineTo(base + half, by)
                path.close()
            }
            val kind = world.tuftKind[i]
            if (kind > 0) {
                val head = Offset(bx + gust * k, by - h - k * 0.044f)
                drawLine(palette.grassBlade, Offset(bx, by), head, max(1f, 0.021f * k))
                flower(palette.flowers[kind - 1], head, 0.065f * k, palette.ember)
                drawCircle(palette.stones, 0.033f * k, head + Offset(-0.15f * k, 0.08f * k))
            }
        }
        drawPath(foliagePaths[0], palette.grassBlade, alpha = 0.8f)
        drawPath(foliagePaths[1], palette.leaf)
        drawPath(foliagePaths[2], palette.grassTip, alpha = 0.73f)
    }

    private fun DrawScope.flower(color: Color, head: Offset, r: Float, pollen: Color, alpha: Float = 1f) {
        for (petal in 0..4) {
            val angle = petal * TAU / 5f
            val at = head + Offset(cos(angle), sin(angle)) * (0.59f * r)
            drawCircle(color, radius = r * 0.5f, center = at, alpha = alpha)
        }
        drawCircle(pollen, r * 0.42f, head, alpha = alpha)
    }

    private fun DrawScope.drawShadows(palette: JourneyPalette, frame: JourneyFrame) {
        for (i in world.treeX.indices) {
            val h = world.treeTrunk[i]
            val r = world.treeCrown[i]
            flatOval(
                color = palette.shade(0.2f),
                x = world.treeX[i] + SHADOW_DX * h * 0.55f,
                y = 0f,
                z = world.treeZ[i] + SHADOW_DZ * h * 0.55f,
                rx = r * 1.25f,
                rz = r * 0.85f,
            )
        }
        for (i in 0 until 3) {
            flatOval(
                palette.shade(0.16f),
                world.lanternX[i] + SHADOW_DX * 0.3f,
                0f,
                world.lanternZ[i] + SHADOW_DZ * 0.3f,
                0.16f,
                0.1f,
            )
        }
        flatOval(
            palette.shade(0.06f + 0.08f * frame.goalPresence),
            world.goalX + SHADOW_DX * 0.5f,
            0f,
            world.goalZ + SHADOW_DZ * 0.5f,
            0.7f,
            0.3f,
        )
        if (frame.pose != null) {
            val s = 1f - (mascotLift / 0.25f) * 0.35f
            flatOval(
                palette.shade(0.26f * s),
                mascotX + SHADOW_DX * 0.22f,
                0f,
                mascotZ + SHADOW_DZ * 0.22f,
                0.42f * s,
                0.24f * s,
            )
        }
        if (frame.spirit != null) {
            flatOval(
                palette.shade(0.08f),
                spiritX + SHADOW_DX * spiritY * 0.45f,
                0f,
                spiritZ + SHADOW_DZ * spiritY * 0.45f,
                0.34f,
                0.2f,
            )
        }
    }

    // ---------------------------------------------------------------- tiefensortierte Objekte

    private fun DrawScope.drawObjects(palette: JourneyPalette, frame: JourneyFrame, mascotS: Float, t: Float) {
        mascotDone = frame.pose == null
        spiritDone = frame.spirit == null
        for (code in world.objectOrder) {
            flushFigures(world.objectZ(code), frame)
            when {
                code < 10 -> drawTree(palette, frame, code, t)
                code < 20 -> drawLantern(palette, frame, code - 10, mascotS, t)
                else -> drawGate(palette, frame, t)
            }
        }
        flushFigures(-Float.MAX_VALUE, frame)
    }

    /** Zeichnet die beweglichen Figuren, die weiter hinten liegen als [threshold] (fernste zuerst). */
    private fun DrawScope.flushFigures(threshold: Float, frame: JourneyFrame) {
        while (true) {
            val spiritReady = !spiritDone && spiritZ >= threshold
            val mascotReady = !mascotDone && mascotZ >= threshold
            if (!spiritReady && !mascotReady) return
            if (spiritReady && (!mascotReady || spiritZ >= mascotZ)) {
                drawSpirit(frame)
                spiritDone = true
            } else {
                drawMascot(frame)
                mascotDone = true
            }
        }
    }

    private fun DrawScope.drawTree(palette: JourneyPalette, frame: JourneyFrame, i: Int, t: Float) {
        val x = world.treeX[i]
        val z = world.treeZ[i]
        val h = world.treeTrunk[i]
        val r = world.treeCrown[i]
        if (!projector.project(x, 0f, z)) return
        val bx = projector.x
        val by = projector.y
        val bk = projector.k
        val sway = if (frame.animated) 0.05f * sin(TAU * t / 5.5f + world.treePhase[i]) else 0f
        if (!projector.project(x + sway, h + r * 0.75f, z)) return
        val cx = projector.x
        val cy = projector.y
        val rs = r * projector.k
        val bend = sin(world.treePhase[i] + 1f) * rs * 0.38f
        val fork = Offset(bx + bend, by + (cy - by) * 0.38f)
        val rootY = by - 0.17f * bk
        scratchPath.reset()
        scratchPath.moveTo(bx - 0.2f * bk, by)
        scratchPath.cubicTo(bx + bend * 0.26f, rootY, fork.x - 0.18f * bk, fork.y, cx - 0.05f * bk, cy)
        scratchPath.lineTo(cx + 0.06f * bk, cy)
        scratchPath.cubicTo(fork.x + 0.19f * bk, fork.y, bx + bend * 0.26f, rootY, bx + 0.16f * bk, by - 0.045f * bk)
        scratchPath.lineTo(bx + 0.26f * bk, by)
        scratchPath.quadraticTo(bx, by - 0.06f * bk, bx - 0.2f * bk, by)
        drawPath(scratchPath, palette.bark)
        for (side in -1..1 step 2) {
            val end = Offset(cx + side * rs * 0.8f, cy + rs * 0.28f)
            drawLine(palette.bark, fork, end, 0.072f * bk, StrokeCap.Round)
        }
        scratchPath.reset()
        scratchPath.moveTo(bx + 0.11f * bk, by)
        scratchPath.quadraticTo(bx + bend * 0.26f, rootY, fork.x, fork.y)
        scratchPath.quadraticTo(bx + bend * 0.26f + 0.048f * bk, rootY, bx + 0.16f * bk, by)
        drawPath(scratchPath, palette.barkLight)
        drawPoseImage(crowns[i], cx, cy, 2.85f * rs, 1f, 0f, anchor = 0.5f)
        groundCover(bx + 0.14f * bk, by, 0.56f * bk, 0.28f * bk)
    }

    private fun DrawScope.drawLantern(
        palette: JourneyPalette,
        frame: JourneyFrame,
        i: Int,
        mascotS: Float,
        t: Float,
    ) {
        val x = world.lanternX[i]
        val z = world.lanternZ[i]
        if (!projector.project(x, 0f, z)) return
        val bx = projector.x
        val by = projector.y
        if (!projector.project(x, LANTERN_HEIGHT, z)) return
        val lamp = Offset(projector.x, projector.y)
        val k = projector.k
        drawLine(palette.bark, Offset(bx, by), lamp, max(1f, 0.064f * k), StrokeCap.Round)
        val lit = mascotS >= world.lanternS[i]
        val flicker = if (frame.animated) 0.89f + 0.11f * sin(t * 4.2f + i * 1.7f) else 1f
        if (lit) halo(glow, lamp, 0.56f * k, flicker)
        drawCircle(palette.bark, radius = 0.136f * k, center = lamp)
        drawCircle(if (lit) palette.ember else palette.person(i), radius = 0.103f * k, center = lamp)
        drawCircle(if (lit) palette.firefly else palette.light(0.52f), 0.058f * k, lamp)
        val roof = lamp.y - 0.085f * k
        scratchPath.reset()
        scratchPath.moveTo(lamp.x - 0.18f * k, roof)
        scratchPath.quadraticTo(lamp.x - 0.06f * k, roof - 0.05f * k, lamp.x, roof - 0.16f * k)
        scratchPath.quadraticTo(lamp.x + 0.06f * k, roof - 0.05f * k, lamp.x + 0.18f * k, roof)
        scratchPath.close()
        drawPath(scratchPath, palette.bark)
        drawCircle(palette.ember, radius = 0.028f * k, center = Offset(lamp.x, roof - 0.16f * k))
    }

    /** Punkt des Tores: 0 = linker Fuß, 1..ARCH_SEGMENTS+1 = Bogen, ARCH_SEGMENTS+2 = rechter Fuß. */
    private fun projectGatePoint(index: Int): Boolean {
        val nx = world.goalNx
        val nz = world.goalNz
        return when (index) {
            0 -> projector.project(world.goalX - nx * GATE_HALF_WIDTH, 0f, world.goalZ - nz * GATE_HALF_WIDTH)
            ARCH_SEGMENTS + 2 ->
                projector.project(world.goalX + nx * GATE_HALF_WIDTH, 0f, world.goalZ + nz * GATE_HALF_WIDTH)
            else -> {
                val theta = PI_F - PI_F * (index - 1) / ARCH_SEGMENTS
                val c = cos(theta) * GATE_HALF_WIDTH
                projector.project(
                    world.goalX + nx * c,
                    GATE_POST_HEIGHT + sin(theta) * GATE_HALF_WIDTH,
                    world.goalZ + nz * c,
                )
            }
        }
    }

    private fun DrawScope.drawGate(palette: JourneyPalette, frame: JourneyFrame, t: Float) {
        val presence = frame.goalPresence
        val ghost = 1f - presence
        gatePath.reset()
        for (index in 0..ARCH_SEGMENTS + 2) {
            projectGatePoint(index)
            if (index == 0) gatePath.moveTo(projector.x, projector.y) else gatePath.lineTo(projector.x, projector.y)
        }
        if (presence > 0.01f) {
            drawPath(gatePath, palette.bark, alpha = 0.9f * presence, style = gateRim)
            drawPath(gatePath, palette.barkLight, alpha = presence, style = gateStroke)
            drawGateIvy(palette, presence)
        }
        if (ghost > 0.01f) {
            drawPath(gatePath, palette.shade(0.22f * ghost), style = gateRim)
            drawPath(gatePath, palette.stones, alpha = 0.82f * ghost, style = ghostStroke)
        }

        if (presence > 0.01f) {
            val nx = world.goalNx
            val nz = world.goalNz
            for (j in 0 until GARLAND_DOTS) {
                val theta = PI_F - PI_F * (j + 0.5f) / GARLAND_DOTS
                val c = cos(theta) * GATE_HALF_WIDTH
                if (!projector.project(
                        world.goalX + nx * c,
                        GATE_POST_HEIGHT + sin(theta) * GATE_HALF_WIDTH,
                        world.goalZ + nz * c,
                    )
                ) {
                    continue
                }
                val k = projector.k
                val at = Offset(projector.x, projector.y)
                val leaf = Offset(cos(theta) * k * 0.21f, -sin(theta) * k * 0.21f)
                drawLine(palette.leafShade, at - leaf * 0.45f, at + leaf, k * 0.12f, StrokeCap.Round, alpha = presence)
                drawCircle(palette.leafLight, 0.068f * k, at + leaf, alpha = presence)
                flower(if (j % 2 == 0) palette.lilacLight else palette.stones, at, k * 0.104f, palette.ember, presence)
            }
        }

        val bob = if (frame.animated) 0.06f * sin(TAU * t / 3.2f) else 0f
        if (!projector.project(world.goalX, GOAL_HEART_Y + bob, world.goalZ)) return
        val hx = projector.x
        val hy = projector.y
        val celebrate = frame.celebrate
        val pulse = 1f + if (frame.animated) celebrate * 0.09f * sin(TAU * t / 1.3f) else 0f
        val size = 0.77f * projector.k * pulse
        val center = Offset(hx, hy)
        halo(glow, center, size * 1.36f, 0.15f + 0.45f * presence + 0.38f * celebrate)
        drawHeart(hx, hy, size * 1.1f, 0f, palette.shade(0.44f + 0.16f * presence))
        if (presence > 0.01f) drawHeart(hx, hy, size, presence, palette.light(0.9f * presence))
        if (ghost > 0.01f) drawHeart(hx, hy, size, 0f, palette.stones.copy(alpha = 0.72f * ghost))
    }

    private fun DrawScope.drawGateIvy(palette: JourneyPalette, presence: Float) {
        for (side in -1..1 step 2) {
            val x = world.goalX + side * world.goalNx * GATE_HALF_WIDTH
            val z = world.goalZ + side * world.goalNz * GATE_HALF_WIDTH
            var previous = Offset.Zero
            for (i in 0..12) {
                val curl = sin(i * 0.95f + side)
                projector.project(x + 0.075f * curl, GATE_POST_HEIGHT * i / 12f, z)
                val k = projector.k
                val at = Offset(projector.x, projector.y)
                if (i > 0) {
                    drawLine(palette.leafShade, previous, at, k * 0.028f, StrokeCap.Round, alpha = presence)
                    val reach = if (curl > 0f) k * 0.13f else -k * 0.11f
                    val tip = at + Offset(reach, k * 0.106f)
                    scratchPath.reset()
                    scratchPath.moveTo(at.x, at.y)
                    scratchPath.quadraticTo(tip.x, at.y, tip.x, tip.y)
                    scratchPath.quadraticTo(at.x, tip.y, at.x, at.y)
                    drawPath(scratchPath, if (i % 3 == 0) palette.leafLight else palette.leaf, alpha = presence)
                    if ((i + side) % 6 == 0) flower(palette.lilacLight, tip, k * 0.066f, palette.ember, presence)
                }
                previous = at
            }
        }
    }

    private fun DrawScope.drawHeart(cx: Float, cy: Float, size: Float, fillAlpha: Float, outline: Color) {
        if (size < 1f) return
        withTransform({
            translate(cx, cy)
            scale(size, size, pivot = Offset.Zero)
        }) {
            if (fillAlpha > 0.01f) drawPath(heartPath, heartBrush, alpha = fillAlpha.coerceIn(0f, 1f))
            drawPath(heartPath, outline, style = heartStroke)
        }
    }

    private fun DrawScope.drawMascot(frame: JourneyFrame) {
        if (!projector.project(mascotX, 0f, mascotZ)) return
        val fx = projector.x
        val k = projector.k
        val height = MASCOT_HEIGHT * k
        val footY = projector.y - mascotLift * k
        val previous = frame.previousPose
        val blend = frame.poseBlend.coerceIn(0f, 1f)
        if (previous != null && blend < 1f) drawPose(previous, fx, footY, height, 1f - blend)
        val pose = frame.pose ?: return
        drawPose(pose, fx, footY, height, if (previous != null) blend else 1f)
    }

    private fun DrawScope.drawPose(pose: JourneyPose, x: Float, y: Float, height: Float, alpha: Float) {
        drawPoseImage(
            image = pose.image,
            centerX = x,
            anchorY = y,
            height = height,
            alpha = alpha,
            rotation = mascotTilt,
            anchor = pose.foot,
            mirror = pose.traveling && facesRight,
        )
    }

    private fun DrawScope.drawSpirit(frame: JourneyFrame) {
        val image = frame.spirit ?: return
        if (!projector.project(spiritX, spiritY, spiritZ)) return
        val center = Offset(projector.x, projector.y)
        val height = SPIRIT_HEIGHT * projector.k
        val compact = height < 46f * dp
        halo(spiritShadow, center, height * 0.70f, if (compact) 0.62f else 0.42f)
        drawPoseImage(image, center.x, center.y + height / 2f, height, 1f, spiritTilt)
    }

    // ---------------------------------------------------------------- Effekte

    private fun DrawScope.drawEffects(palette: JourneyPalette, frame: JourneyFrame, t: Float) {
        drawMotes(palette, t)
        if (frame.celebrate > 0.01f) drawRisingHearts(palette, frame, t)
        if (frame.mood == JourneyMood.PONDERING && !frame.syncing) drawThoughts(palette, frame, t)
        if (frame.syncing) drawSyncSparkles(palette, frame, t)
    }

    private fun faceClearance(at: Offset, face: Offset, scale: Float): Float =
        (((at - face).getDistance() / scale - 0.78f) * 4f).coerceIn(0f, 1f)

    private fun DrawScope.drawMotes(palette: JourneyPalette, t: Float) {
        // Bewegte Lichter und Blüten weich ausblenden, bevor sie Sellis Gesicht kreuzen.
        projector.project(mascotX, 0f, mascotZ)
        val face = Offset(projector.x, projector.y - (mascotLift + 0.88f) * projector.k)
        val faceScale = projector.k
        val minRadius = 0.8f * dp
        for (i in 0 until JourneyWorld.MOTE_COUNT) {
            val phase = t * world.moteSpeed[i] + world.motePhase[i]
            val radius = world.moteRadius[i]
            if (!projector.project(
                    world.moteX[i] + cos(phase) * radius,
                    world.moteY[i] + sin(phase * 0.7f) * 0.22f,
                    world.moteZ[i] + sin(phase) * radius * 0.6f,
                )
            ) {
                continue
            }
            val c = Offset(projector.x, projector.y)
            val fade = faceClearance(c, face, faceScale)
            if (fade <= 0f) continue
            val twinkle = (0.58f + 0.4f * sin(t * 1.7f + phase)) * fade
            halo(glow, c, max(minRadius * 4f, 0.18f * projector.k), twinkle)
            drawCircle(palette.firefly, max(minRadius, 0.033f * projector.k), c, alpha = twinkle)
        }
        // Fallende Blüten von beiden Kirschbäumen. Ausblenden, bevor die nächste Blüte fällt.
        for (i in 0 until 8) {
            val tree = if (i % 2 == 0) 2 else 4
            val life = frac(t / (6.2f + i * 0.22f) + i * 0.37f)
            val x = world.treeX[tree] + life * 0.84f + 0.32f * sin(life * TAU + i * 2.4f)
            val y = (world.treeTrunk[tree] + world.treeCrown[tree]) * (1f - life)
            val z = world.treeZ[tree] - life * 0.84f
            projector.project(x, y, z)
            val at = Offset(projector.x, projector.y)
            val fade = faceClearance(at, face, faceScale) * sin(life * PI_F)
            val tip = Offset(0.074f * projector.k * cos(13f * life + i), 0.041f * projector.k)
            drawLine(palette.lilacLight, at, at + tip, 0.052f * projector.k, StrokeCap.Round, alpha = fade)
        }
    }

    private fun DrawScope.drawRisingHearts(palette: JourneyPalette, frame: JourneyFrame, t: Float) {
        for (i in 0 until RISING_HEARTS) {
            val life = if (frame.animated) frac(t / 3.6f + i / RISING_HEARTS.toFloat()) else (i + 0.5f) / RISING_HEARTS
            val x = world.goalX + 0.38f * sin(life * 5f + i * 1.9f)
            val y = GOAL_HEART_Y - 0.4f + life * 2.2f
            val z = world.goalZ + 0.2f * cos(i * 2.3f)
            if (!projector.project(x, y, z)) continue
            val edge = (projector.y / projector.k - 0.15f).coerceIn(0f, 1f)
            val fade = sin(PI_F * life) * frame.celebrate * edge
            if (fade <= 0.01f) continue
            val size = 0.24f * projector.k * (0.6f + 0.4f * sin(PI_F * life))
            drawHeart(projector.x, projector.y, size, fade, palette.light(0.85f * fade))
        }
    }

    private fun DrawScope.drawThoughts(palette: JourneyPalette, frame: JourneyFrame, t: Float) {
        val fade = (1f - frame.goalPresence).coerceIn(0f, 1f)
        if (fade < 0.01f) return
        if (!projector.project(mascotX, MASCOT_HEIGHT * 0.95f, mascotZ)) return
        val hx = projector.x
        val hy = projector.y
        val k = projector.k
        for (i in 0 until 3) {
            val pulse = if (frame.animated) {
                0.45f + 0.4f * max(0f, sin(TAU * t / 2.4f - i * 0.8f))
            } else {
                0.75f
            }
            val c = Offset(hx + THOUGHT_DX[i] * k, hy + THOUGHT_DY[i] * k)
            val radius = THOUGHT_R[i] * k * (0.95f + 0.1f * pulse)
            drawCircle(palette.shade(0.55f * fade), radius = radius + dp, center = c)
            drawCircle(palette.light(fade), radius = radius, center = c)
            if (i == 2) {
                val dot = 0.03f * k
                for (d in -1..1) {
                    drawCircle(
                        palette.shade(0.84f * fade),
                        radius = dot,
                        center = Offset(c.x + d * 0.075f * k, c.y),
                    )
                }
            }
        }
    }

    private fun DrawScope.drawSyncSparkles(palette: JourneyPalette, frame: JourneyFrame, t: Float) {
        for (i in 0 until SYNC_SPARKLES) {
            val life = if (frame.animated) frac(t / 1.6f + i / SYNC_SPARKLES.toFloat()) else (i + 0.5f) / SYNC_SPARKLES
            val radius = (1f - life) * 0.85f
            val angle = life * 4.5f + i * TAU / SYNC_SPARKLES
            if (!projector.project(
                    mascotX + cos(angle) * radius,
                    0.6f + (1f - life) * 0.4f + sin(angle * 1.3f) * 0.25f * (1f - life),
                    mascotZ + sin(angle) * radius * 0.6f,
                )
            ) {
                continue
            }
            val a = sin(PI_F * life)
            val c = Offset(projector.x, projector.y)
            drawCircle(palette.light(0.25f * a), radius = 0.12f * projector.k, center = c)
            drawCircle(palette.light(0.85f * a), radius = max(dp, 0.05f * projector.k), center = c)
        }
    }

    // ---------------------------------------------------------------- Hilfen

    /** Bodenband entlang einer Kurve zwischen [from] und [to]; false, wenn zu kurz. */
    private fun buildRibbon(
        path: Path,
        curve: GroundCurve,
        from: Float,
        to: Float,
        halfStart: Float,
        halfEnd: Float,
    ): Boolean {
        path.reset()
        val span = to - from
        if (span < 0.02f || curve.length <= 0f) return false
        val steps = max(2, (span / curve.length * RIBBON_STEPS).toInt() + 1)
        // Die Unebenheiten sind an die Bogenlänge gebunden und wandern nicht mit Selli.
        val roughness = min(0.026f, halfEnd * 0.12f)
        for (j in 0..steps) {
            val d = from + span * j / steps
            curve.locate(d)
            val hw = halfStart + (halfEnd - halfStart) * (d / curve.length) + roughness * sin(13f * d)
            projector.project(curve.px - curve.pnx * hw, 0f, curve.pz - curve.pnz * hw)
            if (j == 0) path.moveTo(projector.x, projector.y) else path.lineTo(projector.x, projector.y)
        }
        for (j in steps downTo 0) {
            val d = from + span * j / steps
            curve.locate(d)
            val hw = halfStart + (halfEnd - halfStart) * (d / curve.length) + roughness * sin(9.5f * d)
            projector.project(curve.px + curve.pnx * hw, 0f, curve.pz + curve.pnz * hw)
            path.lineTo(projector.x, projector.y)
        }
        if (curve === world.path && from == 0f) {
            // Der Weg beginnt mit einer abgerundeten Lichtung am Fuß der ersten Kurve.
            for (step in 1 until 10) {
                val angle = step * PI_F / 10f
                val dx = curve.pnx * cos(angle) + curve.pnz * sin(angle)
                val dz = curve.pnz * cos(angle) - curve.pnx * sin(angle)
                projector.project(curve.px + dx * halfStart, 0f, curve.pz + dz * halfStart)
                path.lineTo(projector.x, projector.y)
            }
        }
        path.close()
        return true
    }

    /** Projizierte, liegende Ellipse (Schatten, Trittsteine, Wellen) in Höhe [y]. */
    private fun DrawScope.flatOval(
        color: Color,
        x: Float,
        y: Float,
        z: Float,
        rx: Float,
        rz: Float,
        style: DrawStyle = Fill,
    ) {
        if (color.alpha <= 0.005f || !projector.project(x, y, z)) return
        val cx = projector.x
        val cy = projector.y
        val sx = rx * projector.k
        if (sx < 0.4f || !projector.project(x, y, z + rz)) return
        val ry = abs(cy - projector.y).coerceAtLeast(0.5f)
        drawOval(color = color, topLeft = Offset(cx - sx, cy - ry), size = Size(2f * sx, 2f * ry), style = style)
    }

    /** Starrer Bildträger mit subpixelgenauer Position und gleichmäßiger perspektivischer Skalierung. */
    private fun DrawScope.drawPoseImage(
        image: ImageBitmap,
        centerX: Float,
        anchorY: Float,
        height: Float,
        alpha: Float,
        rotation: Float,
        anchor: Float = 1f,
        mirror: Boolean = false,
    ) {
        if (height < 2f || alpha <= 0.01f || image.height <= 0 || image.width <= 0) return
        val factor = height / image.height
        withTransform({
            translate(centerX, anchorY)
            rotate(rotation, pivot = Offset.Zero)
            scale(if (mirror) -factor else factor, factor, pivot = Offset.Zero)
            translate(-image.width * 0.5f, -image.height * anchor)
        }) {
            drawImage(
                image = image,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(image.width, image.height),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(image.width, image.height),
                alpha = alpha.coerceIn(0f, 1f),
                filterQuality = FilterQuality.Medium,
            )
        }
    }

    private companion object {
        const val MEADOW = 0
        const val EARTH = 1
        const val CLIFF = 2
        const val CAMERA_SWAY_X = 0.3f
        const val CAMERA_SWAY_Y = 0.12f
        const val SHADOW_DX = -0.42f
        const val SHADOW_DZ = -0.3f
        const val RIBBON_STEPS = 68
        const val POND_SEGMENTS = 18
        const val ARCH_SEGMENTS = 12
        const val GARLAND_DOTS = 9
        const val RISING_HEARTS = 7
        const val SYNC_SPARKLES = 6
        const val STONE_SPACING = 0.42f
        const val FALL_TOP_HALF = 0.24f
        const val FALL_BOTTOM_HALF = 0.4f
        val THOUGHT_DX = floatArrayOf(0.36f, 0.58f, 0.9f)
        val THOUGHT_DY = floatArrayOf(-0.1f, -0.38f, -0.78f)
        val THOUGHT_R = floatArrayOf(0.07f, 0.11f, 0.2f)
    }
}

private fun frac(value: Float): Float = value - floor(value)

private fun unitHeart(): Path = Path().apply {
    moveTo(0f, 0.4f)
    cubicTo(-0.56f, 0.04f, -0.54f, -0.42f, -0.25f, -0.42f)
    cubicTo(-0.1f, -0.42f, 0f, -0.32f, 0f, -0.2f)
    cubicTo(0f, -0.32f, 0.1f, -0.42f, 0.25f, -0.42f)
    cubicTo(0.54f, -0.42f, 0.56f, 0.04f, 0f, 0.4f)
    close()
}

/**
 * Malvorlage einer Krone. Jeder Ast trägt eine eigene kleine Gruppe aus Schatten, mittleren
 * Lasuren und einzelnen hellen Blattspitzen. Licht fällt wie bei den Bodenschatten von rechts.
 * Einmal pro Baum und Farbschema gerastert, unabhängig von Kamerafahrt und Zeichenfläche.
 */
private fun foliage(palette: JourneyPalette, seed: Int, blossom: Boolean): ImageBitmap {
    val bitmap = ImageBitmap(160, 160)
    val canvas = Canvas(bitmap)
    val paint = Paint()
    val random = Random(501 + seed)
    val shade = if (blossom) palette.lilacShade else palette.leafShade
    val mid = if (blossom) palette.lilac else palette.leaf
    val light = if (blossom) palette.lilacLight else palette.leafLight
    val tip = if (blossom) palette.stones else palette.grassTip
    val tones = listOf(shade, lerp(shade, mid, 0.52f), mid, lerp(mid, light, 0.55f), light, tip)
    fun dab(x: Float, y: Float, r: Float, tone: Int, alpha: Float) {
        paint.color = tones[tone.coerceIn(0, tones.lastIndex)].copy(alpha = alpha)
        canvas.drawOval(Rect(x - r, y - r * 0.72f, x + r, y + r * 0.72f), paint)
    }
    dab(80f, 86f, 53f, 0, 1f)
    // Überlappende Zweige, von unten nach oben. Am Rand brechen kleine Blattbüschel die Kontur.
    for (row in 0..3) {
        val count = if (row == 3) 2 else 4
        for (j in 0 until count) {
            val cx = 80f + (j - (count - 1) / 2f) * 26f + random.nextFloat() * 12f - 6f
            val cy = 115f - row * 25f + random.nextFloat() * 15f - 7f
            val r = 19f + 7f * random.nextFloat()
            val tone = (if (row > 1) 1 else 0) + if (cx > 78f) 1 else 0
            dab(cx, cy, r, tone, 1f)
            repeat(45) { n ->
                val angle = random.nextFloat() * TAU
                val dx = cos(angle) * random.nextFloat()
                val dy = sin(angle) * random.nextFloat()
                val value = tone + when {
                    dy < -0.4f && dx > -0.2f -> 2
                    dy < 0f || dx > 0.35f -> 1
                    else -> 0
                }
                val x = cx + dx * r
                val y = cy + dy * r * 0.85f
                val radius = if (n < 20) 5f + random.nextFloat() * 5f else 1.5f + random.nextFloat() * 3f
                dab(x, y, radius, value, 0.88f)
                if (n > 19 && dy < -0.2f) dab(x + 2f, y - 3f, 1.9f, value + 1, 0.88f)
            }
        }
    }
    return bitmap
}

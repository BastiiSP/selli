package com.prehmus.selli.ui.home

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.prehmus.selli.ui.theme.NightBackground
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Rein zeichnerische 3D-Welt der Wir-Zeit-Reise: eine schwebende Insel über einem Wolkenmeer.
 * Weltkoordinaten: X nach rechts, Y nach oben, Z vom Betrachter weg; die Inseloberfläche liegt
 * auf Y = 0. Alles hier ist statisch und wird einmal pro Szene erzeugt; die Projektion
 * ([JourneyProjector]) und der Renderer ([JourneyRenderer]) verwenden dieselbe Geometrie erneut.
 */

internal const val TAU = 6.2831855f
internal const val PI_F = 3.1415927f

/** Höhe der Maskottchen-Pose in Welteinheiten (Inselbreite ≈ 8,4). */
internal const val MASCOT_HEIGHT = 1.82f

/** Höhe des Flussgeists in Welteinheiten. */
internal const val SPIRIT_HEIGHT = 1.42f

/** Abstand, den Selli beim Wandern vor dem Tor hält. */
internal const val GATE_CLEARANCE = 0.75f

/** Angekommen steht Selli knapp vor dem Tor, das sie dann von hinten einrahmt. */
internal const val ARRIVAL_OFFSET = 0.18f

internal const val LANTERN_HEIGHT = 0.62f
internal const val GATE_POST_HEIGHT = 1.45f
internal const val GATE_HALF_WIDTH = 0.71f
internal const val GOAL_HEART_Y = 2.64f
internal const val FALL_DROP = -3.1f

/** Sichtbarer Zustand der Szene, abgeleitet aus dem Countdown-Zustand. */
internal enum class JourneyMood { WALKING, ARRIVED, PONDERING }

/** Deckende Materialien trennen die Tiefenebenen. Nur Licht, Dunst und Schatten sind lasierend. */
internal class JourneyPalette(
    val dark: Boolean,
    val purple: Color,
    val green: Color,
) {
    private val lightGain = if (dark) 0.92f else 1f
    private val shadeGain = if (dark) 1.2f else 1f
    private val shadeColor = if (dark) NightBackground else Color(0xFF271C39)
    private val cream = Color(0xFFFFF3CE)
    private fun material(color: Color) = if (dark) lerp(color, NightBackground, 0.25f) else color

    val meadow = material(Color(0xFFB2D76A))
    val grassEdge = material(Color(0xFF559660))
    val grassTip = material(Color(0xFFF3F69C))
    val grassBlade = material(Color(0xFF285D47))
    val rockShade = material(Color(0xFF283844))
    val rock = material(Color(0xFF695E60))
    val rockLight = material(Color(0xFFB49271))
    val stream = material(Color(0xFF339DB8))
    val shallows = material(Color(0xFF90E8DE))
    val trail = material(Color(0xFFE0AE79))
    val litTrail = if (dark) Color(0xFFF1B767) else Color(0xFFFFD693)
    val stones = cream
    val bark = material(Color(0xFF513739))
    val barkLight = material(Color(0xFFB37A51))
    val leafShade = material(Color(0xFF164942))
    val leaf = material(Color(0xFF4F9249))
    val leafLight = material(Color(0xFFA2CD56))
    val lilacShade = material(Color(0xFF704369))
    val lilac = material(Color(0xFFE0829E))
    val lilacLight = material(Color(0xFFFFC5BD))
    val flowers = listOf(cream, Color(0xFFFFD647), Color(0xFFFF806E), Color(0xFFCAB2FF))
    val ember = Color(0xFFFFCE5E)
    val firefly = Color(0xFFFFFFB3)
    val mist = if (dark) Color(0xFF8895BA) else Color(0xFFFFF3DC)
    val distantInk = if (dark) mist else Color(0xFF354454)

    fun light(alpha: Float): Color = Color.White.copy(alpha = (alpha * lightGain).coerceIn(0f, 1f))

    fun shade(alpha: Float): Color = shadeColor.copy(alpha = (alpha * shadeGain).coerceIn(0f, 1f))

    fun person(index: Int, alpha: Float = 1f): Color =
        (if (index % 2 == 0) purple else green).copy(alpha = alpha.coerceIn(0f, 1f))
}

/** Abgetastete Bodenkurve (Weg, Bach) mit Bogenlänge und rechter Normale in Gehrichtung. */
internal class GroundCurve(val x: FloatArray, val z: FloatArray) {
    val count = x.size
    val s = FloatArray(count)
    private val nx = FloatArray(count)
    private val nz = FloatArray(count)
    val length: Float

    // Ergebnis von [locate]; bewusst veränderliche Felder statt Rückgabeobjekt (pro Frame aufgerufen).
    var px = 0f
        private set
    var pz = 0f
        private set
    var pnx = 0f
        private set
    var pnz = 0f
        private set

    init {
        for (i in 1 until count) s[i] = s[i - 1] + hypot(x[i] - x[i - 1], z[i] - z[i - 1])
        length = s[count - 1]
        for (i in 0 until count) {
            val a = max(i - 1, 0)
            val b = min(i + 1, count - 1)
            val tx = x[b] - x[a]
            val tz = z[b] - z[a]
            val len = hypot(tx, tz).coerceAtLeast(1e-4f)
            nx[i] = tz / len
            nz[i] = -tx / len
        }
    }

    fun locate(distance: Float) {
        val d = distance.coerceIn(0f, length)
        var lo = 0
        var hi = count - 1
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (s[mid] <= d) lo = mid else hi = mid
        }
        val span = (s[hi] - s[lo]).coerceAtLeast(1e-5f)
        val f = ((d - s[lo]) / span).coerceIn(0f, 1f)
        px = x[lo] + (x[hi] - x[lo]) * f
        pz = z[lo] + (z[hi] - z[lo]) * f
        pnx = nx[lo] + (nx[hi] - nx[lo]) * f
        pnz = nz[lo] + (nz[hi] - nz[lo]) * f
    }

    fun distanceTo(qx: Float, qz: Float): Float {
        var best = Float.MAX_VALUE
        for (i in 0 until count) best = min(best, hypot(qx - x[i], qz - z[i]))
        return best
    }

    companion object {
        /** Catmull-Rom durch die Kontrollpunkte (x,z-Paare), [perSegment] Stützstellen je Abschnitt. */
        fun catmullRom(points: FloatArray, perSegment: Int): GroundCurve {
            val n = points.size / 2
            val total = (n - 1) * perSegment + 1
            val xs = FloatArray(total)
            val zs = FloatArray(total)
            var k = 0
            for (seg in 0 until n - 1) {
                val i0 = max(seg - 1, 0)
                val i1 = seg
                val i2 = seg + 1
                val i3 = min(seg + 2, n - 1)
                for (j in 0 until perSegment) {
                    val t = j / perSegment.toFloat()
                    xs[k] = catmull(points[2 * i0], points[2 * i1], points[2 * i2], points[2 * i3], t)
                    zs[k] = catmull(points[2 * i0 + 1], points[2 * i1 + 1], points[2 * i2 + 1], points[2 * i3 + 1], t)
                    k++
                }
            }
            xs[k] = points[2 * (n - 1)]
            zs[k] = points[2 * (n - 1) + 1]
            return GroundCurve(xs, zs)
        }

        private fun catmull(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
            val t2 = t * t
            val t3 = t2 * t
            return 0.5f * (
                2f * p1 + (-p0 + p2) * t + (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2 +
                    (-p0 + 3f * p1 - 3f * p2 + p3) * t3
                )
        }
    }
}

/** Die statische Welt. Feste Saat für Gräser und Glühpunkte: jede Sitzung sieht gleich aus. */
internal class JourneyWorld {
    val centerZ = 6f
    private val radiusX = 4.2f
    private val radiusZ = 3.2f

    // --- Insel: Ring 0 ist die Grasoberkante, darunter verjüngen sich Felsschichten zur Spitze. ---
    val ringVertices = 40
    val ringY = floatArrayOf(0f, -0.36f, -1.22f, -2.65f, -4.18f, -5.3f)
    private val ringScale = floatArrayOf(1f, 0.99f, 0.92f, 0.84f, 0.55f, 0.14f)
    private val ringShift = floatArrayOf(0f, 0f, 0.12f, -0.06f, 0.18f, 0.1f)
    val ringCount = ringY.size
    val ringX = Array(ringCount) { FloatArray(ringVertices) }
    val ringZ = Array(ringCount) { FloatArray(ringVertices) }

    // --- Weg vom Vordergrund bis zum Herztor hinten rechts ---
    val path = GroundCurve.catmullRom(
        floatArrayOf(-0.7f, 3.3f, 0.8f, 4.4f, -0.3f, 5.8f, 1.1f, 7.0f, 2.1f, 8.1f),
        perSegment = 16,
    )
    val goalX = path.x[path.count - 1]
    val goalZ = path.z[path.count - 1]
    val goalNx: Float
    val goalNz: Float

    // --- Bach vom Teich zur Inselkante, dort Wasserfall ins Wolkenmeer ---
    val pondX = -2.35f
    val pondZ = 7.75f
    val pondRadiusX = 0.72f
    val pondRadiusZ = 0.5f
    val stream: GroundCurve
    val fallTopX: Float
    val fallTopZ: Float
    val fallBottomX: Float
    val fallBottomZ: Float
    val fallSpanX: Float
    val fallSpanZ: Float

    // --- Bäume ---
    val treeX = floatArrayOf(-2.04f, 3.23f, -0.91f, 0.52f, 2.55f, 3.31f)
    val treeZ = floatArrayOf(5.15f, 5.85f, 8.6f, 8.7f, 4.15f, 7.65f)
    val treeTrunk = floatArrayOf(0.65f, 0.95f, 1.12f, 0.86f, 0.51f, 1.1f)
    val treeCrown = floatArrayOf(0.51f, 0.62f, 0.71f, 0.43f, 0.44f, 0.47f)
    val treePhase = floatArrayOf(0f, 1.7f, 3.1f, 4.4f, 2.2f, 5.3f)

    // --- Laternen schalten bei 25 / 50 / 75 %, stehen jeweils außen an der Kurve. ---
    val lanternFraction = floatArrayOf(0.25f, 0.5f, 0.75f)
    val lanternS = FloatArray(3)
    val lanternX = FloatArray(3)
    val lanternZ = FloatArray(3)

    // --- Flussgeist schwebt über dem Teich ---
    val spiritX = pondX
    val spiritY = 1.86f
    val spiritZ = pondZ

    // --- Gräser und Blumen ---
    val tuftX = FloatArray(MAX_TUFTS)
    val tuftZ = FloatArray(MAX_TUFTS)
    val tuftKind = IntArray(MAX_TUFTS)
    val tuftPhase = FloatArray(MAX_TUFTS)
    var tuftCount = 0
        private set

    // --- Schwebende Glühpunkte über der Insel ---
    val moteX = FloatArray(MOTE_COUNT)
    val moteY = FloatArray(MOTE_COUNT)
    val moteZ = FloatArray(MOTE_COUNT)
    val moteRadius = FloatArray(MOTE_COUNT)
    val moteSpeed = FloatArray(MOTE_COUNT)
    val motePhase = FloatArray(MOTE_COUNT)

    /** Tiefensortierte statische Objekte (fern → nah): 0..5 Bäume, 10..12 Laternen, 20 Tor. */
    val objectOrder: IntArray

    init {
        for (r in 0 until ringCount) {
            for (i in 0 until ringVertices) {
                val phi = TAU * i / ringVertices
                var wobble = topWobble(phi)
                if (r > 0) wobble += 0.034f * sin(7f * phi + r * 1.7f) + 0.02f * sin(11f * phi + r)
                ringX[r][i] = ringShift[r] + radiusX * ringScale[r] * wobble * cos(phi)
                ringZ[r][i] = centerZ + radiusZ * ringScale[r] * wobble * sin(phi)
            }
        }

        path.locate(path.length)
        goalNx = path.pnx
        goalNz = path.pnz

        // Wasserfallkante vorne links auf der Grasoberkante.
        val edgePhi = 3.752f
        val edgeWobble = topWobble(edgePhi)
        val edgeX = radiusX * edgeWobble * cos(edgePhi)
        val edgeZ = centerZ + radiusZ * edgeWobble * sin(edgePhi)
        stream = GroundCurve.catmullRom(
            floatArrayOf(pondX, pondZ, -2.95f, 6.7f, -2.55f, 5.5f, edgeX, edgeZ),
            perSegment = 12,
        )
        val outX = edgeX / radiusX
        val outZ = (edgeZ - centerZ) / radiusZ
        val outLen = hypot(outX, outZ).coerceAtLeast(1e-4f)
        fallTopX = edgeX - outX / outLen * 0.04f
        fallTopZ = edgeZ - outZ / outLen * 0.04f
        fallBottomX = edgeX + outX / outLen * 0.32f
        fallBottomZ = edgeZ + outZ / outLen * 0.32f
        // Breiterer Wasservorhang, damit der Fall in der schrägen Ansicht sichtbar bleibt.
        fallSpanX = -outZ / outLen + 0.42f
        fallSpanZ = outX / outLen

        val walkable = path.length - GATE_CLEARANCE
        val bends = floatArrayOf(0.25f, 0.58f, 0.81f)
        val offsets = floatArrayOf(0.78f, -0.92f, 1.03f)
        for (i in lanternS.indices) {
            lanternS[i] = lanternFraction[i] * walkable
            path.locate(bends[i] * walkable)
            lanternX[i] = path.px + path.pnx * offsets[i]
            lanternZ[i] = path.pz + path.pnz * offsets[i]
        }

        val random = Random(42)
        var attempts = 0
        while (tuftCount < MAX_TUFTS && attempts < 1200) {
            attempts++
            val x = (random.nextFloat() * 2f - 1f) * radiusX
            val z = centerZ + (random.nextFloat() * 2f - 1f) * radiusZ
            if (!isInsideIsland(x, z, 0.98f)) continue
            if (path.distanceTo(x, z) < 0.44f) continue
            if (stream.distanceTo(x, z) < 0.32f) continue
            if (hypot(x - pondX, (z - pondZ) * 1.3f) < 1.0f) continue
            if (hypot(x - goalX, z - goalZ) < 0.85f) continue
            var nearTree = false
            for (t in treeX.indices) if (hypot(x - treeX[t], z - treeZ[t]) < 0.27f) nearTree = true
            for (l in 0 until 3) if (hypot(x - lanternX[l], z - lanternZ[l]) < 0.35f) nearTree = true
            if (nearTree) continue
            tuftX[tuftCount] = x
            tuftZ[tuftCount] = z
            tuftKind[tuftCount] = if (tuftCount % 3 == 2) 1 + (tuftCount / 3) % 4 else 0
            tuftPhase[tuftCount] = random.nextFloat() * TAU
            tuftCount++
        }

        var m = 0
        while (m < MOTE_COUNT) {
            val x = (random.nextFloat() * 2f - 1f) * radiusX
            val z = centerZ + (random.nextFloat() * 2f - 1f) * radiusZ
            if (!isInsideIsland(x, z, 0.78f)) continue
            moteX[m] = x
            moteZ[m] = z
            moteY[m] = 0.35f + random.nextFloat() * 1.6f
            moteRadius[m] = 0.18f + random.nextFloat() * 0.32f
            moteSpeed[m] = 0.25f + random.nextFloat() * 0.35f
            motePhase[m] = random.nextFloat() * TAU
            m++
        }

        objectOrder = (treeX.indices.map { it } + listOf(10, 11, 12, 20))
            .sortedByDescending { objectZ(it) }
            .toIntArray()
    }

    fun objectZ(code: Int): Float = when {
        code < 10 -> treeZ[code]
        code < 20 -> lanternZ[code - 10]
        else -> goalZ
    }

    private fun topWobble(phi: Float): Float = 1f + 0.06f * sin(3f * phi) + 0.04f * sin(5f * phi + 1.3f)

    private fun isInsideIsland(x: Float, z: Float, margin: Float): Boolean {
        val nx = x / radiusX
        val nz = (z - centerZ) / radiusZ
        return sqrt(nx * nx + nz * nz) < topWobble(atan2(nz, nx)) * margin
    }

    /** Punkte, die vollständig sichtbar bleiben müssen; Grundlage für Kamerawahl und Einpassung. */
    fun forEachKeyPoint(action: (Float, Float, Float) -> Unit) {
        for (r in 0 until ringCount) {
            for (i in 0 until ringVertices) action(ringX[r][i], ringY[r], ringZ[r][i])
        }
        for (i in treeX.indices) {
            // Einschließlich äußerer Zweige und der Auslenkung durch Wind.
            val top = treeTrunk[i] + treeCrown[i] * 2.15f
            action(treeX[i], top, treeZ[i])
            action(treeX[i] - treeCrown[i] * 1.5f, top, treeZ[i])
            action(treeX[i] + treeCrown[i] * 1.5f, top, treeZ[i])
        }
        action(goalX, GOAL_HEART_Y + 0.55f, goalZ)
        // Maskottchen am Wegesanfang samt Denkblasen.
        action(path.x[0] - 0.5f, MASCOT_HEIGHT + 0.25f, path.z[0])
        action(path.x[0] + 1.3f, MASCOT_HEIGHT + 1.0f, path.z[0])
        action(spiritX - 0.95f, spiritY + 0.95f, spiritZ - 0.3f)
        action(spiritX + 0.95f, spiritY + 0.95f, spiritZ + 0.3f)
        action(fallBottomX, FALL_DROP, fallBottomZ)
    }

    companion object {
        const val MAX_TUFTS = 112
        const val MOTE_COUNT = 12
    }
}

/**
 * Perspektivische Kamera mit leichter Neigung. Die Kamerahöhe wird je Containerseitenverhältnis
 * so gewählt, dass die Insel den Platz bestmöglich füllt (flach bei breiten, steiler bei hohen
 * Flächen); danach wird gleichmäßig eingepasst. [shiftX]/[shiftY] verschieben die Kamera in
 * ihrem eigenen Bezugssystem — das ergibt echte, tiefenabhängige Parallaxe.
 *
 * [project] schreibt in [x], [y], [k] (Pixel je Welteinheit in dieser Tiefe) statt ein Objekt
 * zurückzugeben, damit das Zeichnen pro Frame ohne Allokationen auskommt.
 */
internal class JourneyProjector {
    private companion object {
        const val CAMERA_DISTANCE = 3.6f
    }

    private var cameraHeight = 4f
    private var cosPitch = 1f
    private var sinPitch = 0f
    private var fitScale = 1f
    private var offsetX = 0f
    private var offsetY = 0f
    var shiftX = 0f
    var shiftY = 0f

    var x = 0f
        private set
    var y = 0f
        private set
    var k = 0f
        private set

    private var minX = 0f
    private var maxX = 0f
    private var minY = 0f
    private var maxY = 0f
    private var maxInv = 0f

    fun project(wx: Float, wy: Float, wz: Float): Boolean {
        val yp = wy - cameraHeight
        val depth = wz + CAMERA_DISTANCE
        val zc = -yp * sinPitch + depth * cosPitch
        if (zc < 0.05f) {
            k = 0f
            return false
        }
        val yc = yp * cosPitch + depth * sinPitch
        val inv = 1f / zc
        x = (wx - shiftX) * inv * fitScale + offsetX
        y = -(yc - shiftY) * inv * fitScale + offsetY
        k = inv * fitScale
        return true
    }

    fun configure(
        world: JourneyWorld,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        swayX: Float,
        swayY: Float,
    ) {
        val width = (right - left).coerceAtLeast(1f)
        val height = (bottom - top).coerceAtLeast(1f)
        // Eine zu steile Draufsicht versteckt Fels und Wasserfall hinter der Wiese.
        // Kontinuierliche Neigung vermeidet Sprünge, wenn die Überschrift umbricht.
        val tilt = ((height / width - 0.35f) / 0.65f).coerceIn(0f, 1f)
        setCamera(4.5f + 1.7f * tilt, world.centerZ + CAMERA_DISTANCE)
        measure(world)
        val padX = swayX * maxInv
        val padY = swayY * maxInv
        val boxWidth = (maxX - minX + 2f * padX).coerceAtLeast(1e-4f)
        val boxHeight = (maxY - minY + 2f * padY).coerceAtLeast(1e-4f)
        fitScale = min(width / boxWidth, height / boxHeight)
        offsetX = (left + right) / 2f - (minX + maxX) / 2f * fitScale
        offsetY = (top + bottom) / 2f - (minY + maxY) / 2f * fitScale
    }

    private fun setCamera(height: Float, targetZ: Float) {
        cameraHeight = height
        val distance = sqrt(height * height + targetZ * targetZ)
        sinPitch = height / distance
        cosPitch = targetZ / distance
        fitScale = 1f
        offsetX = 0f
        offsetY = 0f
        shiftX = 0f
        shiftY = 0f
    }

    private fun measure(world: JourneyWorld) {
        minX = Float.MAX_VALUE
        maxX = -Float.MAX_VALUE
        minY = Float.MAX_VALUE
        maxY = -Float.MAX_VALUE
        maxInv = 0f
        world.forEachKeyPoint { wx, wy, wz ->
            if (project(wx, wy, wz)) {
                minX = min(minX, x)
                maxX = max(maxX, x)
                minY = min(minY, y)
                maxY = max(maxY, y)
                maxInv = max(maxInv, k)
            }
        }
    }
}

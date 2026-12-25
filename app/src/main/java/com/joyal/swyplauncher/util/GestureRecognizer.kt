package com.joyal.swyplauncher.util

import com.joyal.swyplauncher.domain.model.CustomGesture
import com.joyal.swyplauncher.domain.model.InkStroke
import com.joyal.swyplauncher.domain.model.LaunchTarget
import com.joyal.swyplauncher.domain.model.NormalizedPoint
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

object GestureRecognizer {

    const val N = 32

    // On the scale of [shapeDistance]: a redrawn shape is usually below 0.13, and an unrelated one
    // above 0.25. In between are mostly lookalikes such as "Z" and "2".
    private const val MATCH_THRESHOLD = 0.16f
    // Reject if best is not clearly better than the runner-up (prevents accidental letter matches).
    private const val MARGIN_RATIO = 0.85f

    // How much the line's direction counts next to its position
    private const val DIRECTION_WEIGHT = 0.3f
    // How many points one part of a shape may run ahead of the other, for uneven proportions
    private const val MAX_LEAD = 3
    // Ends closer than this (of the shape's size) make it a closed shape, which can start anywhere
    private const val CLOSED_GAP = 0.4f
    // Nobody draws a shape twice at the same angle or in the same proportions
    private val TILTS = floatArrayOf(0f, -8f, 8f)
    private const val MAX_STRETCH = 1.32f
    // Stretching something this thin (a line) would only blow up how unsteady it is
    private const val MIN_STRETCH_SIDE = 0.15f

    // How much corners count when telling common shapes apart, and over how many points to either
    // side one is measured. Not for matching: two drawings of a star have theirs in different places.
    private const val CORNER_WEIGHT = 2f
    private const val CORNER_REACH = 3
    // How much closer to one common shape than to another a drawing must be to count as that one
    private const val COMMON_SHAPE_RATIO = 0.8f
    // Only this close to a common shape can two drawings pass for the same one
    private const val COMMON_SHAPE_LIMIT = 0.3f
    // What two drawings of the same common shape have their distance reduced to
    private const val SAME_SHAPE_FACTOR = 0.65f

    fun normalize(strokes: List<InkStroke>): List<NormalizedPoint> {
        val points = strokes.flatMap { it.points.map { p -> NormalizedPoint(p.x, p.y) } }
        if (points.size < 2) return emptyList()
        return normalizePoints(points)
    }

    private fun normalizePoints(points: List<NormalizedPoint>) =
        translateToOrigin(scaleToUnitSquare(resample(points, N)))

    fun normalizeStrokesForPreview(strokes: List<InkStroke>): List<List<NormalizedPoint>> {
        val all = strokes.flatMap { it.points }
        if (all.isEmpty()) return emptyList()
        var minX = Float.POSITIVE_INFINITY; var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY
        all.forEach { p ->
            if (p.x < minX) minX = p.x; if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x; if (p.y > maxY) maxY = p.y
        }
        val w = (maxX - minX).coerceAtLeast(1e-3f)
        val h = (maxY - minY).coerceAtLeast(1e-3f)
        val s = max(w, h)
        val ox = (s - w) / 2f; val oy = (s - h) / 2f
        return strokes.map { stroke ->
            stroke.points.map { p ->
                NormalizedPoint((p.x - minX + ox) / s, (p.y - minY + oy) / s)
            }
        }
    }

    /** A drawn [stroke] as a gesture that opens nothing yet, or null if it is too short to use. */
    fun toShape(stroke: InkStroke): CustomGesture? = normalize(listOf(stroke)).takeIf { it.size == N }
        ?.let { CustomGesture("", it, normalizeStrokesForPreview(listOf(stroke)), emptyList()) }

    fun findBestMatch(strokes: List<InkStroke>, gestures: List<CustomGesture>): CustomGesture? {
        if (gestures.isEmpty()) return null
        val ranked = rank(normalize(strokes), gestures)
        val (best, distance) = ranked.firstOrNull() ?: return null
        if (distance >= MATCH_THRESHOLD) return null
        // If multiple templates compete, require best to be clearly ahead.
        val second = ranked.getOrNull(1)?.second ?: return best
        return best.takeIf { distance <= second * MARGIN_RATIO }
    }

    /**
     * The saved gesture whose shape is too close to the normalized [candidate] to coexist with it, or null.
     *
     * That is one [candidate] itself would open. Not [findBestMatch]: its margin rule gives up when
     * two templates are both close, which is exactly the conflict to catch here (with both saved,
     * neither would match any more).
     */
    fun findConflicting(candidate: List<NormalizedPoint>, gestures: List<CustomGesture>): CustomGesture? =
        rank(candidate, gestures).firstOrNull()?.takeIf { it.second < MATCH_THRESHOLD }?.first

    /**
     * The [gestures] with how far their shape is from the normalized [candidate], closest first and
     * without those that are clearly another shape.
     *
     * How much a redrawn shape differs depends on the shape: a circle hardly does, a star a lot. No
     * single threshold fits both, and one that lets stars match takes a square for a circle. So where
     * both are clearly a common shape, whether it is the same one counts too.
     */
    private fun rank(candidate: List<NormalizedPoint>, gestures: List<CustomGesture>): List<Pair<CustomGesture, Float>> {
        if (candidate.size != N) return emptyList()
        val drawn = outlineOf(candidate)
        val drawnToCommon by lazy { distancesToCommonShapes(drawn) }
        return gestures.filter { it.template.size == N }
            .mapNotNull { gesture ->
                val template = outlineOf(gesture.template)
                val distance = shapeDistance(drawn, template)
                // Too far apart whatever they are
                if (distance * SAME_SHAPE_FACTOR >= MATCH_THRESHOLD) return@mapNotNull gesture to distance
                val templateToCommon = distancesToCommonShapes(template)
                when {
                    areDifferentCommonShapes(drawnToCommon, templateToCommon) -> null
                    areSameCommonShape(drawnToCommon, templateToCommon) -> gesture to distance * SAME_SHAPE_FACTOR
                    else -> gesture to distance
                }
            }
            .sortedBy { it.second }
    }

    private val commonShapes by lazy { CommonShapes.all.map { outlineOf(normalizePoints(it)) } }

    private fun distancesToCommonShapes(outline: Outline) =
        commonShapes.map { shapeDistance(outline, it, CORNER_WEIGHT) }

    /** Whether two shapes, given how far each is from every common one, are clearly not the same one. */
    private fun areDifferentCommonShapes(a: List<Float>, b: List<Float>): Boolean {
        val closestToA = a.indices.minBy { a[it] }
        val closestToB = b.indices.minBy { b[it] }
        return closestToA != closestToB &&
            a[closestToA] < a[closestToB] * COMMON_SHAPE_RATIO &&
            b[closestToB] < b[closestToA] * COMMON_SHAPE_RATIO
    }

    /** Whether two shapes, given how far each is from every common one, are clearly the same one. */
    private fun areSameCommonShape(a: List<Float>, b: List<Float>): Boolean {
        val shape = a.indices.minBy { a[it] }
        return listOf(a, b).all { distances ->
            distances[shape] < COMMON_SHAPE_LIMIT && distances.indices.all {
                it == shape || distances[shape] < distances[it] * COMMON_SHAPE_RATIO
            }
        }
    }

    private fun resample(points: List<NormalizedPoint>, n: Int): List<NormalizedPoint> {
        if (points.size < 2) return List(n) { points.firstOrNull() ?: NormalizedPoint(0f, 0f) }
        val total = pathLength(points)
        if (total <= 0f) return List(n) { points.first() }
        val interval = total / (n - 1)
        val out = ArrayList<NormalizedPoint>(n).apply { add(points[0]) }
        val pts = ArrayList(points)
        var d = 0f
        var i = 1
        while (i < pts.size && out.size < n) {
            val d1 = distance(pts[i - 1], pts[i])
            if (d + d1 >= interval) {
                val t = ((interval - d) / d1).coerceIn(0f, 1f)
                val q = NormalizedPoint(
                    pts[i - 1].x + t * (pts[i].x - pts[i - 1].x),
                    pts[i - 1].y + t * (pts[i].y - pts[i - 1].y)
                )
                out.add(q); pts.add(i, q); d = 0f
            } else d += d1
            i++
        }
        while (out.size < n) out.add(points.last())
        return out.take(n)
    }

    private fun pathLength(points: List<NormalizedPoint>): Float {
        var len = 0f
        for (i in 1 until points.size) len += distance(points[i - 1], points[i])
        return len
    }

    private fun distance(a: NormalizedPoint, b: NormalizedPoint): Float {
        val dx = a.x - b.x; val dy = a.y - b.y
        return sqrt(dx * dx + dy * dy)
    }

    private fun scaleToUnitSquare(points: List<NormalizedPoint>): List<NormalizedPoint> {
        if (points.isEmpty()) return points
        var minX = Float.POSITIVE_INFINITY; var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY
        points.forEach { p ->
            if (p.x < minX) minX = p.x; if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x; if (p.y > maxY) maxY = p.y
        }
        val s = max((maxX - minX).coerceAtLeast(1e-3f), (maxY - minY).coerceAtLeast(1e-3f))
        return points.map { NormalizedPoint((it.x - minX) / s, (it.y - minY) / s) }
    }

    private fun translateToOrigin(points: List<NormalizedPoint>): List<NormalizedPoint> {
        if (points.isEmpty()) return points
        var cx = 0f; var cy = 0f
        points.forEach { cx += it.x; cy += it.y }
        cx /= points.size; cy /= points.size
        return points.map { NormalizedPoint(it.x - cx, it.y - cy) }
    }

    /** A shape's points, with the direction the line runs in at each of them (a unit vector). */
    private class Outline(val x: FloatArray, val y: FloatArray) {
        val dirX = FloatArray(N)
        val dirY = FloatArray(N)
        val width = x.max() - x.min()
        val height = y.max() - y.min()
        val isClosed = hypot(x[0] - x[N - 1], y[0] - y[N - 1]) < CLOSED_GAP

        init {
            for (i in 0 until N) {
                val dx = x[min(i + 1, N - 1)] - x[max(i - 1, 0)]
                val dy = y[min(i + 1, N - 1)] - y[max(i - 1, 0)]
                val length = hypot(dx, dy).coerceAtLeast(1e-6f)
                dirX[i] = dx / length
                dirY[i] = dy / length
            }
        }

        /** How sharply the line turns around each point: 1 for back where it came from, below 0 for left. */
        val turn by lazy { FloatArray(N) { turnAt(it) } }

        private fun turnAt(i: Int): Float {
            val before = if (isClosed) (i - CORNER_REACH).mod(N) else max(i - CORNER_REACH, 0)
            val after = if (isClosed) (i + CORNER_REACH).mod(N) else min(i + CORNER_REACH, N - 1)
            if (before == i || after == i) return 0f
            val inX = x[i] - x[before]
            val inY = y[i] - y[before]
            val outX = x[after] - x[i]
            val outY = y[after] - y[i]
            return atan2(inX * outY - inY * outX, inX * outX + inY * outY) / PI.toFloat()
        }
    }

    private fun outlineOf(points: List<NormalizedPoint>) =
        Outline(FloatArray(N) { points[it].x }, FloatArray(N) { points[it].y })

    /**
     * How different two shapes are, from 0 for the same one.
     *
     * Follows both lines from start to end and compares them step by step. Comparing them as loose
     * points, in any order, doesn't work for telling whether a shape is a saved one: any two that
     * fill the same area are then alike. A shape may still be drawn from its other end, and a closed
     * one from any point.
     */
    private fun shapeDistance(drawn: Outline, template: Outline, cornerWeight: Float = 0f): Float {
        val anyStart = drawn.isClosed && template.isClosed
        return TILTS.minOf { tilt ->
            val fitted = fit(drawn, tilt, template)
            intArrayOf(1, -1).minOf { step ->
                val start = when {
                    anyStart -> closestStart(fitted, template, step, cornerWeight)
                    step == 1 -> 0
                    else -> N - 1
                }
                pathDistance(fitted, template, start, step, cornerWeight)
            }
        }
    }

    /** [outline] turned by [tilt] degrees, and stretched a little towards the proportions of [target]. */
    private fun fit(outline: Outline, tilt: Float, target: Outline): Outline {
        val angle = Math.toRadians(tilt.toDouble())
        val cos = cos(angle).toFloat()
        val sin = sin(angle).toFloat()
        val turned = Outline(
            FloatArray(N) { outline.x[it] * cos - outline.y[it] * sin },
            FloatArray(N) { outline.x[it] * sin + outline.y[it] * cos }
        )
        if (minOf(turned.width, turned.height, target.width, target.height) < MIN_STRETCH_SIDE) return turned
        val stretch = sqrt(
            (target.width / target.height * turned.height / turned.width).coerceIn(1f / MAX_STRETCH, MAX_STRETCH)
        )
        return Outline(FloatArray(N) { turned.x[it] * stretch }, FloatArray(N) { turned.y[it] / stretch })
    }

    /** The point of the closed shape [b] that [a] seems to have been started from, going round in [step]s of 1 or -1. */
    private fun closestStart(a: Outline, b: Outline, step: Int, cornerWeight: Float): Int = (0 until N).minBy { start ->
        var sum = 0f
        for (i in 0 until N) sum += pointDistance(a, i, b, (start + step * i).mod(N), step, cornerWeight)
        sum
    }

    /**
     * Dynamic time warping: the cheapest way to walk both lines together, [b] from its point [start]
     * in [step]s of 1 or -1, with neither getting ahead by more than [MAX_LEAD].
     */
    private fun pathDistance(a: Outline, b: Outline, start: Int, step: Int, cornerWeight: Float): Float {
        var previous = FloatArray(N + 1) { Float.POSITIVE_INFINITY }.also { it[0] = 0f }
        var current = FloatArray(N + 1)
        for (i in 1..N) {
            current.fill(Float.POSITIVE_INFINITY)
            for (j in max(1, i - MAX_LEAD)..min(N, i + MAX_LEAD)) {
                val d = pointDistance(a, i - 1, b, (start + step * (j - 1)).mod(N), step, cornerWeight)
                // Moving on in both counts twice, so that all ways add up the same number of distances
                current[j] = min(previous[j - 1] + 2 * d, min(previous[j], current[j - 1]) + d)
            }
            previous = current.also { current = previous }
        }
        return sqrt(previous[N] / (2 * N))
    }

    private fun pointDistance(a: Outline, i: Int, b: Outline, j: Int, step: Int, cornerWeight: Float): Float {
        val dx = a.x[i] - b.x[j]
        val dy = a.y[i] - b.y[j]
        // 0 for the same direction, 1 for the opposite
        val direction = (1f - step * (a.dirX[i] * b.dirX[j] + a.dirY[i] * b.dirY[j])) / 2f
        val distance = dx * dx + dy * dy + DIRECTION_WEIGHT * direction
        if (cornerWeight == 0f) return distance
        val corner = a.turn[i] - step * b.turn[j]
        return distance + cornerWeight * corner * corner
    }

    fun serialize(gestures: List<CustomGesture>): String {
        val arr = JSONArray()
        gestures.forEach { g ->
            val obj = JSONObject()
            obj.put("id", g.id)
            obj.put("template", pointsToJson(g.template))
            val preview = JSONArray()
            g.previewStrokes.forEach { preview.put(pointsToJson(it)) }
            obj.put("preview", preview)
            obj.put("targets", LaunchTargetCodec.encodeTargets(g.targets))
            // What older versions read; without "apps" they would drop the gesture
            obj.put("apps", JSONArray(g.targets.filterIsInstance<LaunchTarget.App>().map { it.id }))
            obj.put("shortcuts", JSONArray(g.targets.filterIsInstance<LaunchTarget.Shortcut>().map { it.id }))
            arr.put(obj)
        }
        return arr.toString()
    }

    fun deserialize(json: String?): List<CustomGesture> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { i ->
                try {
                    val obj = arr.getJSONObject(i)
                    val preview = obj.optJSONArray("preview")?.let { p ->
                        (0 until p.length()).map { jsonToPoints(p.getJSONArray(it)) }
                    } ?: emptyList()
                    CustomGesture(
                        id = obj.getString("id"),
                        template = jsonToPoints(obj.getJSONArray("template")),
                        previewStrokes = preview,
                        // Gestures from before they could open more than apps and app shortcuts
                        // have no "targets"
                        targets = obj.optJSONArray("targets")?.let(LaunchTargetCodec::decodeTargets)
                            ?: (stringsOf(obj, "apps").map { LaunchTarget.App(it) } +
                                stringsOf(obj, "shortcuts").map { LaunchTarget.Shortcut(it) })
                                .distinctBy { it.key }
                    )
                } catch (e: Exception) { null }
            }
        } catch (e: Exception) { emptyList() }
    }

    private fun stringsOf(obj: JSONObject, name: String): List<String> =
        obj.optJSONArray(name)?.let { arr -> (0 until arr.length()).map { arr.getString(it) } }.orEmpty()

    private fun pointsToJson(points: List<NormalizedPoint>): JSONArray {
        val arr = JSONArray()
        points.forEach { p ->
            arr.put(JSONArray().apply { put(p.x.toDouble()); put(p.y.toDouble()) })
        }
        return arr
    }

    private fun jsonToPoints(arr: JSONArray): List<NormalizedPoint> =
        (0 until arr.length()).map {
            val pair = arr.getJSONArray(it)
            NormalizedPoint(pair.getDouble(0).toFloat(), pair.getDouble(1).toFloat())
        }
}

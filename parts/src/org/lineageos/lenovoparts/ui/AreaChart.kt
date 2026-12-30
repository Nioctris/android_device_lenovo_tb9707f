/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.ceil
import org.lineageos.lenovoparts.Monitor
import org.lineageos.lenovoparts.R

/**
 * A time series drawn as a smoothed line with a gradient fill towards
 * [base]; a pale band behind it reaches from the lowest to the highest
 * sample, so that short peaks stay visible. The right edge is [now] and
 * the full width spans [window] ms.
 * Samples are averaged into buckets fixed in time, so a new sample only
 * changes the newest point and the rest of the line just moves left. The
 * newest point is the last sample itself, as in the number beside the chart.
 * Gaps in the samples (the device was asleep) break the line. Values
 * below [base] use [negativeColor] when given. Dragging across the chart
 * shows the value at that moment, dragging up or down scrolls the page;
 * [markPeak] rings the highest sample.
 *
 * A new reading glides in: the line moves left and its end up or down to the
 * new value. Texts and buckets are worked out once per reading; a frame of the
 * glide only draws the line anew.
 */
@Composable
fun AreaChart(
    samples: Samples,
    now: Long,
    min: Float,
    max: Float,
    color: Color,
    gridLines: List<Pair<Float, String>>,
    format: (Float) -> String,
    modifier: Modifier = Modifier,
    window: Long = Monitor.WINDOW_MS,
    /** Time between two samples. */
    period: Long = Monitor.PERIOD_MS,
    height: Dp = 160.dp,
    base: Float = min,
    negativeColor: Color? = null,
    markPeak: Boolean = false,
) {
    // The scale glides to a new range instead of jumping.
    val top by animateFloatAsState(max, label = "max")
    val low by animateFloatAsState(min, label = "min")
    val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = labelColor)
    val bubbleColor = MaterialTheme.colorScheme.inverseSurface
    val bubbleText = MaterialTheme.typography.labelMedium.copy(
        color = MaterialTheme.colorScheme.inverseOnSurface)
    val cardColor = MaterialTheme.colorScheme.surfaceBright
    val measurer = rememberTextMeasurer()
    val nowLabel = stringResource(R.string.chart_now)
    val minutes = stringResource(R.string.chart_minutes)
    val hours = stringResource(R.string.chart_hours)
    val seconds = stringResource(R.string.chart_seconds)
    val ago = stringResource(R.string.chart_ago)
    var touchX by remember { mutableStateOf<Float?>(null) }
    // A new state for each reading, so that it is never drawn before its glide starts.
    val arrival = remember(now) { mutableFloatStateOf(0f) }
    LaunchedEffect(arrival) { glide { arrival.floatValue = it } }
    val tail = remember { Tail() }

    Spacer(
        modifier.fillMaxWidth().height(height)
            // Kept as a picture, so that an animation beside it does not draw the paths anew.
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    touchX = down.position.x
                    // A sideways drag or a held finger is ours, the rest scrolls the page.
                    var ours = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) break
                        if (!ours) {
                            val moved = change.position - down.position
                            val held = change.uptimeMillis - down.uptimeMillis
                            if (held > viewConfiguration.longPressTimeoutMillis ||
                                    abs(moved.x) > viewConfiguration.touchSlop) {
                                ours = true
                            } else if (abs(moved.y) > viewConfiguration.touchSlop) {
                                break
                            }
                        }
                        touchX = change.position.x
                        if (ours) change.consume()
                    }
                    touchX = null
                }
            }
            .drawWithCache {
                val labelWidth = gridLines.maxOfOrNull {
                    measurer.measure(it.second, labelStyle).size.width
                } ?: 0
                val axisHeight = measurer.measure(nowLabel, labelStyle).size.height
                val right = size.width - labelWidth - 10.dp.toPx()
                val topY = 10.dp.toPx()
                val bottom = size.height - axisHeight - 10.dp.toPx()
                fun y(v: Float) =
                    (bottom - (v - low) / (top - low) * (bottom - topY)).coerceIn(topY, bottom)
                val baseY = y(base)
                val pxPerMs = right / window
                fun x(t: Long) = right - (now - t) * pxPerMs

                // Texts are laid out here, once.
                val scale = gridLines.map { (value, label) ->
                    Triple(value, y(value), measurer.measure(label, labelStyle))
                }
                val axisY = size.height - axisHeight
                val windowMin = (window / 60000).toInt()
                fun mark(min: Int) =
                    if (min >= 120) "−${min / 60} $hours" else "−$min $minutes"
                val marks = listOf(0f to mark(windowMin),
                    0.5f to mark(windowMin / 2), 1f to nowLabel).map { (f, label) ->
                    val text = measurer.measure(label, labelStyle)
                    text to (f * right - f * text.size.width).coerceIn(0f, right - text.size.width)
                }

                // Average into buckets about 2 px wide, aligned to whole multiples
                // of the bucket length so they stay the same between frames.
                val bucketMs = (ceil(2.dp.toPx() / pxPerMs / period).toLong()
                    .coerceAtLeast(1)) * period
                val gapMs = 3 * period + bucketMs
                val from = now - window - bucketMs
                val ts = ArrayList<Long>()
                val vs = ArrayList<Float>()
                val lows = ArrayList<Float>()
                val highs = ArrayList<Float>()
                val keys = ArrayList<Long>()
                val segStart = ArrayList<Int>()
                var i = 0
                val times = samples.times
                val values = samples.values
                while (i < samples.size && times[i] < from) i++
                var lastTime = Long.MIN_VALUE
                while (i < samples.size) {
                    val k = times[i] / bucketMs
                    var sumT = 0.0
                    var sumV = 0.0
                    var n = 0
                    var lo = Float.MAX_VALUE
                    var hi = -Float.MAX_VALUE
                    val firstTime = times[i]
                    while (i < samples.size && times[i] / bucketMs == k) {
                        sumT += times[i]
                        sumV += values[i]
                        lo = minOf(lo, values[i])
                        hi = maxOf(hi, values[i])
                        n++
                        lastTime = times[i]
                        i++
                    }
                    if (ts.isEmpty() || firstTime - prevTime(times, i - n) > gapMs) {
                        segStart += ts.size
                    }
                    val newest = i == samples.size
                    ts += if (newest) lastTime else (sumT / n).toLong()
                    vs += if (newest) values[i - 1] else (sumV / n).toFloat()
                    lows += lo
                    highs += hi
                    keys += k
                }
                val xs = FloatArray(ts.size) { x(ts[it]) }
                val ys = FloatArray(ts.size) { y(vs[it]) }

                // The end of the line as it looked until now, to glide on from there.
                val live = (ts.size - TAIL).coerceAtLeast(0)
                tail.update(now, arrival, keys.drop(live), List(ts.size - live) {
                    floatArrayOf(vs[live + it], lows[live + it], highs[live + it])
                })
                val shift = tail.moved * pxPerMs
                val shownYs = ys.copyOf()
                val lowYs = FloatArray(ts.size) { y(lows[it]) }
                val highYs = FloatArray(ts.size) { y(highs[it]) }

                val line = Path()
                val area = Path()
                val band = Path()
                val seg = Path()
                fun shape(progress: Float) {
                    for (k in live until ts.size) {
                        shownYs[k] = y(tail.shown(k - live, 0, progress))
                        lowYs[k] = y(tail.shown(k - live, 1, progress))
                        highYs[k] = y(tail.shown(k - live, 2, progress))
                    }
                    line.rewind()
                    area.rewind()
                    band.rewind()
                    for (s in segStart.indices) {
                        val a = segStart[s]
                        val b = if (s + 1 < segStart.size) segStart[s + 1] else ts.size
                        seg.rewind()
                        monotone(seg, xs, shownYs, a, b)
                        line.addPath(seg)
                        area.addPath(seg)
                        area.lineTo(xs[b - 1], baseY)
                        area.lineTo(xs[a], baseY)
                        area.close()
                        band.moveTo(xs[a], highYs[a])
                        for (k in a + 1 until b) band.lineTo(xs[k], highYs[k])
                        for (k in b - 1 downTo a) band.lineTo(xs[k], lowYs[k])
                        band.close()
                    }
                }
                var shaped = -1f
                val stroke = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

                val below = negativeColor ?: color
                fun fill(c: Color, edge: Float) = Brush.verticalGradient(
                    listOf(c.copy(alpha = 0.34f), c.copy(alpha = 0.03f)),
                    startY = edge, endY = baseY)
                val fillAbove = fill(color, topY)
                val fillBelow = fill(below, bottom)
                // Not on a flat line, where the highest sample means nothing.
                val peak = if (!markPeak) null else highs.indices.maxByOrNull { highs[it] }
                    ?.takeIf { highs[it] - lows.min() > (max - min) / 10 }

                onDrawBehind {
                    for ((value, gy, text) in scale) {
                        drawLine(if (value == base) labelColor.copy(alpha = 0.5f) else grid,
                            Offset(0f, gy), Offset(right, gy), strokeWidth = 1.dp.toPx())
                        drawText(text, topLeft = Offset(right + 10.dp.toPx(),
                            gy - text.size.height / 2f))
                    }
                    for ((text, tx) in marks) drawText(text, topLeft = Offset(tx, axisY))
                    if (ts.isEmpty()) return@onDrawBehind
                    val progress = arrival.floatValue
                    // A finger on the chart draws it without a new reading.
                    if (progress != shaped) {
                        shape(progress)
                        shaped = progress
                    }

                    // Above the base line in [color], below it in [negativeColor].
                    fun drawSide(c: Color, fill: Brush, clipTop: Float, clipBottom: Float) {
                        clipRect(0f, clipTop, right + stroke.width, clipBottom) {
                            drawPath(area, fill)
                            drawPath(band, c.copy(alpha = 0.3f))
                            drawPath(line, c, style = stroke)
                        }
                    }
                    val ahead = shift * (1 - progress)
                    translate(left = ahead) {
                        drawSide(color, fillAbove, 0f, baseY)
                        if (baseY < bottom) drawSide(below, fillBelow, baseY, size.height)
                    }

                    fun colorAt(v: Float) = if (v < base) below else color
                    fun dot(x: Float, y: Float, c: Color) {
                        drawCircle(cardColor, 5.dp.toPx(), Offset(x, y))
                        drawCircle(c, 3.5.dp.toPx(), Offset(x, y))
                    }

                    // Newest value: a dot with a soft halo, only while the line is live.
                    val n = ts.size - 1
                    if (peak != null && peak != n) {
                        val at = Offset(xs[peak] + ahead, highYs[peak])
                        drawCircle(cardColor, 4.dp.toPx(), at)
                        drawCircle(color, 3.dp.toPx(), at, style = Stroke(1.5.dp.toPx()))
                    }
                    if (now - lastTime <= gapMs) {
                        val c = colorAt(vs[n])
                        drawCircle(c.copy(alpha = 0.3f), 7.dp.toPx(), Offset(xs[n], shownYs[n]))
                        dot(xs[n], shownYs[n], c)
                    }

                    // Scrubbing: the point under the finger.
                    val px = (touchX ?: return@onDrawBehind).coerceIn(0f, right)
                    var nearest = xs.binarySearch(px).let { if (it < 0) -it - 1 else it }
                    if (nearest >= xs.size ||
                            (nearest > 0 && px - xs[nearest - 1] < xs[nearest] - px)) {
                        nearest--
                    }
                    if (nearest < 0 || abs(xs[nearest] - px) > gapMs * pxPerMs) {
                        return@onDrawBehind
                    }
                    val qx = xs[nearest]
                    drawLine(labelColor.copy(alpha = 0.6f), Offset(qx, topY), Offset(qx, bottom),
                        strokeWidth = 1.dp.toPx())
                    dot(qx, shownYs[nearest], colorAt(vs[nearest]))
                    val secondsAgo = ((now - ts[nearest]) / 1000).toInt()
                    val whenText = when {
                        nearest == n -> nowLabel
                        secondsAgo < 60 -> "$secondsAgo $seconds $ago"
                        secondsAgo < 3600 -> "${secondsAgo / 60} $minutes $ago"
                        else -> "${secondsAgo / 3600} $hours ${secondsAgo / 60 % 60} $minutes $ago"
                    }
                    val lowText = format(lows[nearest])
                    val highText = format(highs[nearest])
                    val range = if (lowText == highText) lowText else "$lowText … $highText"
                    val text = measurer.measure("$range · $whenText", bubbleText)
                    val pad = 8.dp.toPx()
                    val w = text.size.width + 2 * pad
                    val h = text.size.height + pad
                    val bx = (qx - w / 2).coerceIn(0f, (right - w).coerceAtLeast(0f))
                    drawRoundRect(bubbleColor, Offset(bx, topY), Size(w, h), CornerRadius(h / 2))
                    drawText(text, topLeft = Offset(bx + pad, topY + pad / 2))
                }
            }
    )
}

/** This many points at the end of a chart still change with new samples. */
private const val TAIL = 2

/** The last points of a chart on their way from what was shown to the new reading. */
private class Tail {
    private var now = Long.MIN_VALUE
    private var progress: FloatState? = null
    /** The buckets of the points. */
    private var keys = emptyList<Long>()
    /** Average, lowest and highest value of each point. */
    private var from = emptyList<FloatArray>()
    private var to = emptyList<FloatArray>()
    /** How far the line has to move, in ms. */
    var moved = 0L
        private set

    fun shown(point: Int, value: Int, progress: Float) =
        between(from[point][value], to[point][value], progress)

    fun update(now: Long, progress: FloatState, keys: List<Long>, points: List<FloatArray>) {
        if (now == this.now && keys == this.keys) return
        // Not after a pause: the old end has nothing to do with the new one then.
        val gap = now - this.now
        val follows = this.keys.isNotEmpty() && this.now != Long.MIN_VALUE &&
            gap in 1..3 * Monitor.PERIOD_MS
        from = if (!follows) points else {
            val done = Snapshot.withoutReadObservation { this.progress?.floatValue ?: 1f }
            val old = to.indices.map { i -> FloatArray(3) { shown(i, it, done) } }
            points.mapIndexed { i, point ->
                old.getOrNull(this.keys.indexOf(keys[i]))
                    // A new bucket grows out of the end of the line.
                    ?: if (i == points.lastIndex) FloatArray(3) { old.last()[0] } else point
            }
        }
        to = points
        moved = if (follows) gap else 0
        this.now = now
        this.progress = progress
        this.keys = keys
    }
}

/** Time of the sample before index [i], or a very old time if there is none. */
private fun prevTime(times: LongArray, i: Int): Long =
    if (i > 0) times[i - 1] else Long.MIN_VALUE / 2

/**
 * Monotone cubic (Fritsch-Carlson) through points [a] until [b]: it never
 * overshoots past its neighbours, so peaks and flat runs stay as measured.
 */
private fun monotone(path: Path, xs: FloatArray, ys: FloatArray, a: Int, b: Int) {
    path.moveTo(xs[a], ys[a])
    val n = b - a
    if (n == 1) {
        path.lineTo(xs[a] + 1f, ys[a])
        return
    }
    val d = FloatArray(n - 1) { (ys[a + it + 1] - ys[a + it]) / (xs[a + it + 1] - xs[a + it]) }
    val m = FloatArray(n)
    m[0] = d[0]
    m[n - 1] = d[n - 2]
    for (k in 1 until n - 1) {
        m[k] = if (d[k - 1] * d[k] <= 0f) 0f else (d[k - 1] + d[k]) / 2f
    }
    for (k in 0 until n - 1) {
        if (d[k] == 0f) {
            m[k] = 0f
            m[k + 1] = 0f
            continue
        }
        val p = m[k] / d[k]
        val q = m[k + 1] / d[k]
        val s = p * p + q * q
        if (s > 9f) {
            val t = 3f / kotlin.math.sqrt(s)
            m[k] = t * p * d[k]
            m[k + 1] = t * q * d[k]
        }
    }
    for (k in 0 until n - 1) {
        val x0 = xs[a + k]
        val x1 = xs[a + k + 1]
        val h = (x1 - x0) / 3f
        path.cubicTo(x0 + h, ys[a + k] + m[k] * h, x1 - h, ys[a + k + 1] - m[k + 1] * h,
            x1, ys[a + k + 1])
    }
}

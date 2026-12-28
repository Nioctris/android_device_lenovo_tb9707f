/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.ui

import android.animation.ValueAnimator
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.LocalDate
import java.time.MonthDay
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Snow for the winter holidays: flakes that fall behind the cells, drifts on
 * the groups and a hat for the app icon. It comes and goes by the date, and a
 * tap on the app icon turns it off.
 */

private val FIRST_DAY = MonthDay.of(12, 15)
private val LAST_DAY = MonthDay.of(1, 14)
private const val PREFS = "snow"
private const val PREF_ON = "on"

/** How far a drift rises over its group. */
val SNOW_HEIGHT = 8.dp

object Snow {
    private var on by mutableStateOf<Boolean?>(null)

    @Composable
    fun inSeason(): Boolean = remember {
        val today = MonthDay.from(LocalDate.now())
        today >= FIRST_DAY || today <= LAST_DAY
    }

    /** Whether there is snow now: in the season, unless turned off. */
    @Composable
    fun isOn(): Boolean {
        val context = LocalContext.current
        return inSeason() && (on ?: remember { prefs(context).getBoolean(PREF_ON, true) })
    }

    fun set(context: Context, value: Boolean) {
        on = value
        prefs(context).edit().putBoolean(PREF_ON, value).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

private enum class Kind { DOT, BLUR, CRYSTAL }

/** One flake; [x] and [y] are its place at the start as a fraction of the area. */
private class Flake(
    val kind: Kind,
    val variant: Int,
    val x: Float,
    val y: Float,
    val radius: Float,
    val alpha: Float,
    /** In dp per second. */
    val speed: Float,
    /** The sway to the sides in dp, and its period in seconds. */
    val sway: Float,
    val period: Float,
    val phase: Float,
    /** Turns per second. */
    val spin: Float,
)

private fun Random.range(from: Float, to: Float) = from + (to - from) * nextFloat()

/** From far to near: dots, soft spots out of focus, crystals. */
private fun flakes(): List<Flake> {
    val r = Random(11)
    fun layer(count: Int, make: (Int, Float) -> Flake) =
        // Spread evenly over the height, so that the snow has no gaps.
        List(count) { make(it, (it + r.nextFloat()) / count) }
    fun dots(count: Int, small: Float, large: Float, faint: Float, bright: Float) =
        layer(count) { _, y ->
            Flake(Kind.DOT, 0, r.nextFloat(), y, r.range(small, large), r.range(faint, bright),
                r.range(54f, 66f), r.range(5f, 16f), r.range(8f, 16f), r.nextFloat(), 0f)
        }
    return dots(55, 1.8f, 3.2f, 0.3f, 0.55f) + dots(26, 3.6f, 5.8f, 0.6f, 0.9f) +
        layer(5) { _, y ->
            Flake(Kind.BLUR, 0, r.nextFloat(), y, r.range(21f, 37f), r.range(0.1f, 0.17f),
                r.range(100f, 120f), r.range(14f, 30f), r.range(10f, 16f), r.nextFloat(), 0f)
        } +
        layer(26) { i, y ->
            // Every third one falls along the start side, where the cells do not cover it.
            Flake(Kind.CRYSTAL, i % CRYSTALS, if (i % 3 == 0) r.range(0f, 0.14f) else r.nextFloat(),
                y, r.range(10f, 18.5f), r.range(0.75f, 1f),
                if (i % 5 == 0) r.range(100f, 120f) else r.range(56f, 70f),
                if (i % 3 == 0) 8f else r.range(16f, 26f), r.range(8f, 16f), r.nextFloat(),
                r.range(0.04f, 0.07f) * if (r.nextBoolean()) 1 else -1)
        }
}

private const val CRYSTALS = 3
private val MARGIN = 54.dp
private val FADE = 70.dp
/** 60 frames per second at most, also on a faster panel. */
private const val MIN_FRAME_NANOS = 15_000_000L
/** The section list: flakes are fainter there, the labels have no cells behind them. */
private val LIST_HEIGHT = 680.dp

private val ICE = Color(0xFFB4D2FF)
private val SHADE = Color(0xFFA9C4EC)

/** Draws the falling snow behind the content; [list] is the width of a section list. */
@Composable
fun Modifier.snowfall(falling: Boolean = true, list: Dp = 0.dp): Modifier {
    if (!Snow.isOn()) return this
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    // Read only while drawing: a frame composes nothing anew.
    val time = remember { mutableFloatStateOf(0f) }
    val moving = falling && ValueAnimator.areAnimatorsEnabled()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    if (moving) LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = withFrameNanos { it }
            while (true) withFrameNanos { now ->
                if (now - last >= MIN_FRAME_NANOS) {
                    // A pause of the frames does not make the snow jump.
                    time.floatValue += min(now - last, 100_000_000L) / 1e9f
                    last = now
                }
            }
        }
    }
    val flakes = remember { flakes() }
    return drawWithCache {
        val glow = Brush.verticalGradient(
            listOf(Color(0xFF78A0EB).copy(alpha = 0.13f), Color.Transparent),
            endY = size.height / 2)
        if (!moving) return@drawWithCache onDrawBehind { drawRect(glow) }
        val dot = sprite(12.dp) { softSpot(1f, 0.35f) }
        val blur = sprite(74.dp) { softSpot(0.5f, 0.72f) }
        val crystals = List(CRYSTALS) { sprite(38.dp) { crystal(it) } }
        // White does not show on the light page.
        val tint = if (light) ColorFilter.tint(Color(0xFF8FB2E6), BlendMode.SrcIn) else null
        val margin = MARGIN.toPx()
        val width = size.width + 2 * margin
        val height = size.height + 2 * margin
        onDrawBehind {
            drawRect(glow)
            val t = time.floatValue
            val gust = (20 * turn(t / 12) + 8 * turn(t / 6 + 0.16f)).dp.toPx()
            for (f in flakes) {
                val y = (f.y * height + f.speed.dp.toPx() * t) % height - margin
                val x = (f.x * size.width + margin + f.sway.dp.toPx() * turn(t / f.period + f.phase)
                    + gust * (0.3f + f.radius / 12)).mod(width) - margin
                var alpha = f.alpha * ((size.height - y) / FADE.toPx()).coerceIn(0f, 1f)
                if (f.kind == Kind.CRYSTAL && x < list.toPx()) {
                    alpha *= 0.5f +
                        0.5f * ((y - LIST_HEIGHT.toPx()) / FADE.toPx()).coerceIn(0f, 1f)
                }
                if (alpha <= 0f) continue
                val image = when (f.kind) {
                    Kind.DOT -> dot
                    Kind.BLUR -> blur
                    Kind.CRYSTAL -> crystals[f.variant]
                }
                val half = image.width / 2f
                val scale = f.radius.dp.toPx() / half
                withTransform({
                    translate(x, y)
                    if (f.spin != 0f) rotate(360 * (f.spin * t + f.phase), Offset.Zero)
                    scale(scale, scale, Offset.Zero)
                }) {
                    drawImage(image, Offset(-half, -half), alpha, colorFilter = tint)
                }
            }
        }
    }
}

/** The sine of a number of turns. */
private fun turn(turns: Float) = sin(2 * PI * turns).toFloat()

/** Draws once what every frame then only places. */
private fun CacheDrawScope.sprite(side: Dp, draw: DrawScope.() -> Unit): ImageBitmap {
    val px = side.roundToPx().coerceAtLeast(1)
    val image = ImageBitmap(px, px)
    CanvasDrawScope().draw(this, layoutDirection, Canvas(image),
        Size(px.toFloat(), px.toFloat()), draw)
    return image
}

private fun DrawScope.softSpot(alpha: Float, core: Float) {
    drawCircle(Brush.radialGradient(
        0f to Color.White.copy(alpha = alpha),
        core to Color(0xFFE1EEFF).copy(alpha = alpha * 0.75f),
        1f to Color(0x00C8DEFF)))
}

/** The branches of an arm: how far out they start and how long they are, for a radius of 64. */
private val BRANCHES = listOf(
    listOf(18f to 10f, 30f to 17f, 42f to 11f),
    listOf(24f to 20f, 40f to 13f),
    listOf(34f to 16f, 46f to 9f),
)

/** A snow crystal: one arm, six times. */
private fun DrawScope.crystal(variant: Int) {
    val unit = size.width / 128
    drawCircle(Brush.radialGradient(listOf(Color(0x4DBED7FF), Color(0x00BED7FF))))
    val brush = Brush.radialGradient(
        0f to Color.White, 0.6f to Color(0xFFE6F1FF), 1f to ICE, radius = 60 * unit)
    fun at(x: Float, y: Float) = center + Offset(x * unit, y * unit)
    fun line(from: Offset, to: Offset, width: Float) =
        drawLine(brush, from, to, width * unit, StrokeCap.Round)
    for (arm in 0 until 6) rotate(60f * arm) {
        line(at(0f, 0f), at(54f, 0f), 4.6f)
        for ((from, length) in BRANCHES[variant]) for (side in listOf(1, -1)) {
            line(at(from, 0f), at(from + length * 0.52f, side * length * 0.86f), 3.6f)
        }
        when (variant) {
            1 -> line(at(15f, 0f), at(7.5f, 13f), 3f)
            2 -> {
                val leaf = listOf(at(8f, 0f), at(17f, 6.5f), at(27f, 0f), at(17f, -6.5f))
                leaf.forEachIndexed { i, p -> line(p, leaf[(i + 1) % leaf.size], 2.6f) }
                drawCircle(brush, 4 * unit, at(56f, 0f))
            }
        }
    }
}

/** A drift of snow on the top edge of a group with rounded corners. */
@Composable
fun Modifier.snowDrift(corner: Dp = 20.dp): Modifier {
    if (!Snow.isOn()) return this
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    return drawWithCache {
        val radius = min(corner.toPx(), size.height / 2)
        val high = SNOW_HEIGHT.toPx()
        val from = radius * 0.55f
        val to = size.width - from
        // The width makes neighbours of different size differ; the same group stays the same.
        val random = Random((size.width + size.height).roundToInt())
        val count = ((to - from) / 36.dp.toPx()).roundToInt().coerceAtLeast(2)
        val hills = List(count + 1) { random.range(0.35f, 1f) }
        val start = random.nextFloat()
        // The rounded corner: how far the edge is below the top at x.
        fun edge(x: Float): Float {
            val d = radius - min(x, size.width - x)
            return if (d <= 0) 0f else radius - sqrt((radius * radius - d * d).coerceAtLeast(0f))
        }
        // The ends taper off.
        fun taper(x: Float, over: Dp) = (min(x - from, to - x) / over.toPx()).coerceIn(0f, 1f)
        fun top(x: Float): Float {
            val place = (x - from) / (to - from) * count
            val i = place.toInt().coerceIn(0, count - 1)
            val f = (place - i).coerceIn(0f, 1f)
            val hill = hills[i] + (hills[i + 1] - hills[i]) * f * f * (3 - 2 * f)
            return edge(x) - high * hill * sqrt(taper(x, 30.dp))
        }
        fun bottom(x: Float) = edge(x) + taper(x, 18.dp) *
            (2 + 1.3f * turn(x / 50.dp.toPx() + start) + turn(x / 118.dp.toPx())).dp.toPx()
        val step = 2.dp.toPx()
        val steps = ((to - from) / step).toInt().coerceAtLeast(1)
        val path = Path()
        path.moveTo(from, edge(from))
        for (i in 0..steps) (from + (to - from) * i / steps).let { path.lineTo(it, top(it)) }
        for (i in steps downTo 0) (from + (to - from) * i / steps).let { path.lineTo(it, bottom(it)) }
        path.close()
        val fill = Brush.verticalGradient(
            0f to Color.White, 0.6f to Color(0xFFE3EEFF), 1f to SHADE,
            startY = -high, endY = 4.dp.toPx())
        onDrawWithContent {
            drawContent()
            // Lifts the snow off the cells, and off the page in the light theme.
            translate(top = 1.dp.toPx()) {
                drawPath(path, Color.Black.copy(alpha = 0.22f))
            }
            drawPath(path, fill)
            if (light) drawPath(path, SHADE, style = Stroke(1.dp.toPx()))
        }
    }
}

/** Santa's hat on the app icon. */
fun ContentDrawScope.drawHat() {
    // Drawn for an icon of 55 units.
    val unit = size.width / 55
    withTransform({
        translate(size.width * 0.45f, size.height * 0.16f)
        rotate(-9f, Offset.Zero)
        scale(unit, unit, Offset.Zero)
    }) {
        val cap = Path().apply {
            moveTo(-17f, 0f)
            quadraticTo(-10f, -19f, 8f, -17f)
            quadraticTo(22f, -15f, 25f, -1f)
            quadraticTo(17f, -8f, 13f, -6f)
            lineTo(16f, 0f)
            close()
        }
        drawPath(cap, Brush.verticalGradient(listOf(Color(0xFFFF5A52), Color(0xFFC81E2B)),
            startY = -18f, endY = 2f))
        val fur = Color(0xFFF3F8FF)
        drawRoundRect(fur, Offset(-20f, -4f), Size(39f, 8.5f), CornerRadius(4.2f))
        drawCircle(fur, 4.8f, Offset(25f, 1f))
    }
}

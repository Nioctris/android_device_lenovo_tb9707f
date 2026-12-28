/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.dolby.geq.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import org.lineageos.lenovoparts.dolby.DolbyConstants.Companion.UNITS_PER_DB
import org.lineageos.lenovoparts.dolby.geq.data.BandGain
import org.lineageos.lenovoparts.ui.accentText
import org.lineageos.lenovoparts.ui.partsText

/** Gains are in units of the effect, see UNITS_PER_DB; this is 6.25 dB. */
private const val MAX_GAIN = 100
/** So close to 0 dB a slider rests on it. */
private const val SNAP = 3
/** Room above and below the thumb at the ends of a track. */
private val INSET = 14.dp

/**
 * A vertical slider for each band over the whole width, joined by a curve and
 * filled from 0 dB. [onGain] runs when a slider is let go.
 */
@Composable
fun EqualizerBands(bands: List<BandGain>, onGain: (Int, Int) -> Unit) {
    // The band under the finger and its gain; new gains from outside end it.
    var held by remember(bands) { mutableStateOf<Pair<Int, Int>?>(null) }
    val gains = bands.mapIndexed { i, b -> held?.takeIf { it.first == i }?.second ?: b.gain }
    val shown = gains.mapIndexed { i, gain ->
        animateFloatAsState(gain.toFloat(),
            if (held?.first == i) snap() else spring(), label = "gain")
    }
    val color = accentText()
    val colors = MaterialTheme.colorScheme

    Row {
        for (gain in gains) {
            Text(gainText(gain), Modifier.weight(1f), textAlign = TextAlign.Center,
                style = partsText(14, 600), maxLines = 1, softWrap = false,
                color = if (gain == 0) colors.onSurfaceVariant else color)
        }
    }
    val height = if (LocalConfiguration.current.screenHeightDp >= 900) 380.dp else 240.dp
    Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(height)) {
        Canvas(Modifier.fillMaxSize().pointerInput(bands) {
            val inset = INSET.toPx()
            val half = size.height / 2f
            awaitEachGesture {
                val down = awaitFirstDown()
                val band = (down.position.x / size.width * bands.size).toInt()
                    .coerceIn(bands.indices)
                val thumb = half - (half - inset) * bands[band].gain / MAX_GAIN
                // Taken by the thumb, a slider does not jump to the finger.
                val offset = (thumb - down.position.y).takeIf { abs(it) < 24.dp.toPx() } ?: 0f
                fun gainAt(y: Float): Int {
                    val gain = ((half - y - offset) / (half - inset) * MAX_GAIN).roundToInt()
                    return if (abs(gain) <= SNAP) 0 else gain.coerceIn(-MAX_GAIN, MAX_GAIN)
                }
                var dragging = false
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                    if (change == null || (!dragging && change.isConsumed)) {
                        held = null
                        break
                    }
                    if (!change.pressed) {
                        // A tap sets the band too, except on the thumb itself.
                        val gain = if (dragging || offset == 0f) gainAt(change.position.y)
                            else bands[band].gain
                        if (gain == bands[band].gain) held = null else {
                            held = band to gain
                            onGain(band, gain)
                        }
                        change.consume()
                        break
                    }
                    val moved = change.position - down.position
                    if (!dragging) {
                        if (abs(moved.y) > viewConfiguration.touchSlop) dragging = true
                        else if (abs(moved.x) > viewConfiguration.touchSlop) break
                    }
                    if (dragging) {
                        held = band to gainAt(change.position.y)
                        change.consume()
                    }
                }
            }
        }) {
            val inset = INSET.toPx()
            val half = size.height / 2
            val step = size.width / bands.size
            fun y(gain: Float) = half - (half - inset) * gain / MAX_GAIN
            val track = 12.dp.toPx()
            val points = shown.mapIndexed { i, gain -> Offset(step * (i + 0.5f), y(gain.value)) }
            for (p in points) {
                drawRoundRect(colors.surfaceContainerHigh, Offset(p.x - track / 2, 0f),
                    Size(track, size.height), CornerRadius(track / 2))
            }
            for (gain in listOf(-3f * UNITS_PER_DB, 3f * UNITS_PER_DB)) {
                drawLine(colors.outlineVariant.copy(alpha = 0.5f), Offset(0f, y(gain)),
                    Offset(size.width, y(gain)), 1.dp.toPx())
            }
            drawLine(colors.outlineVariant, Offset(0f, half), Offset(size.width, half), 2.dp.toPx())
            for (p in points) drawLine(color.copy(alpha = 0.55f), Offset(p.x, half), p, track)
            drawPath(smoothCurve(points), color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            for (p in points) {
                drawCircle(colors.surfaceBright, 14.dp.toPx(), p)
                drawCircle(color, 11.dp.toPx(), p)
            }
        }
        // The sliders as a screen reader sees them.
        Row(Modifier.fillMaxSize()) {
            bands.forEachIndexed { i, band ->
                Box(Modifier.weight(1f).fillMaxHeight().semantics {
                    contentDescription = "${band.band} Hz"
                    stateDescription = "${gainText(gains[i])} dB"
                    progressBarRangeInfo = ProgressBarRangeInfo(gains[i].toFloat(),
                        -MAX_GAIN.toFloat()..MAX_GAIN.toFloat())
                    setProgress {
                        onGain(i, it.roundToInt().coerceIn(-MAX_GAIN, MAX_GAIN))
                        true
                    }
                })
            }
        }
    }
    Row {
        for (band in bands) {
            Text(bandText(band.band),
                Modifier.weight(1f), textAlign = TextAlign.Center, style = partsText(14),
                maxLines = 1, softWrap = false, color = colors.onSurfaceVariant)
        }
    }
}

/** 844, 2.3k, 14k: as exact as fits over a slider. */
private fun bandText(freq: Int) = when {
    freq >= 9950 -> "${(freq / 1000f).roundToInt()}k"
    freq >= 1000 -> "%.1fk".format(freq / 1000f).replace(Regex("[.,]0k"), "k")
    else -> "$freq"
}

private fun gainText(gain: Int) =
    if (gain == 0) "0" else "%+.1f".format(gain / UNITS_PER_DB.toFloat()).replace('-', '\u2212')

/** A curve through [points] that is level at each of them. */
internal fun smoothCurve(points: List<Offset>) = Path().apply {
    moveTo(points[0].x, points[0].y)
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        cubicTo((a.x + b.x) / 2, a.y, (a.x + b.x) / 2, b.y, b.x, b.y)
    }
}

/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.display

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext
import lineageos.hardware.LiveDisplayManager
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.ui.Cell
import org.lineageos.lenovoparts.ui.DetailText
import org.lineageos.lenovoparts.ui.Group
import org.lineageos.lenovoparts.ui.Item
import org.lineageos.lenovoparts.ui.TitleText
import org.lineageos.lenovoparts.ui.partsText

/** Strongest tint: the channels away from the chosen hue go down to 1 - this. */
private const val MAX_CUT = 0.4f

/** From this width on the wheel and the test image share a row. */
private val SIDE_BY_SIDE = 400.dp

private val NEUTRAL = floatArrayOf(1f, 1f, 1f)

/** A point on the wheel: hue in degrees and strength 0..1 from the center. */
private data class Tint(val hue: Float, val strength: Float)

/** The fully saturated color of [hue] as RGB 0..1. */
private fun hueRgb(hue: Float): FloatArray {
    val c = android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f))
    return floatArrayOf(
        android.graphics.Color.red(c) / 255f,
        android.graphics.Color.green(c) / 255f,
        android.graphics.Color.blue(c) / 255f,
    )
}

/** Channel gains that pull white towards the hue; the largest stays at 1. */
private fun Tint.gains(): FloatArray {
    val t = hueRgb(hue)
    return FloatArray(3) { 1f - strength * MAX_CUT * (1f - t[it]) }
}

/** The point that gives [gains], for gains set by this page or elsewhere. */
private fun tintOf(gains: FloatArray): Tint {
    val top = gains.max()
    val cut = FloatArray(3) { 1f - gains[it] / top }
    val m = cut.max()
    if (m < 0.004f) return Tint(0f, 0f)
    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV(
        ((1f - cut[0] / m) * 255).roundToInt(),
        ((1f - cut[1] / m) * 255).roundToInt(),
        ((1f - cut[2] / m) * 255).roundToInt(),
        hsv,
    )
    return Tint(hsv[0], (m / MAX_CUT).coerceAtMost(1f))
}

private fun liveDisplay(context: Context): LiveDisplayManager? =
    LiveDisplayManager.getInstance(context)?.takeIf {
        it.config?.hasFeature(LiveDisplayManager.FEATURE_COLOR_ADJUSTMENT) == true
    }

private fun pct(v: Float) = "${(v * 100).roundToInt()} %"

/** Color wheel and test images with the saturation slider below. */
@Composable
fun ColorSettings() {
    val context = LocalContext.current
    val manager = remember { liveDisplay(context) }
    if (manager == null) {
        Group(stringResource(R.string.color_title)) {
            Item(stringResource(R.string.color_unsupported))
        }
        return
    }
    // The stored gains are written back exactly until the user edits them:
    // the wheel cannot represent every RGB triple, so a round trip through
    // it would change the calibration just by opening the page.
    val saved = remember { manager.colorAdjustment?.copyOf() ?: NEUTRAL }
    var tint by remember { mutableStateOf(tintOf(saved)) }
    var edited by remember { mutableStateOf(false) }
    val edit: (Tint) -> Unit = {
        tint = it
        edited = true
    }
    var locked by remember { mutableStateOf(isLocked(context)) }
    var askUnlock by remember { mutableStateOf(false) }
    val compare = remember { MutableInteractionSource() }
    val comparing by compare.collectIsPressedAsState()
    LaunchedEffect(manager) {
        snapshotFlow {
            when {
                comparing -> NEUTRAL
                edited -> tint.gains()
                else -> saved
            }
        }.drop(1).collectLatest {
            withContext(Dispatchers.IO) { manager.setColorAdjustment(it) }
        }
    }

    Group(stringResource(R.string.color_title)) {
        Cell(vertical = 16.dp) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val wheel: @Composable (Modifier) -> Unit = {
                    Box(it.alpha(if (locked) 0.6f else 1f)) {
                        ColorWheel(tint, locked, onLockedTap = { askUnlock = true },
                            onChange = edit)
                    }
                }
                if (maxWidth >= SIDE_BY_SIDE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        wheel(Modifier.weight(0.8f))
                        TestImages(compare, Modifier.weight(1f))
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        wheel(Modifier.widthIn(max = 280.dp))
                        TestImages(compare)
                    }
                }
            }
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    TitleText(stringResource(R.string.color_saturation))
                    val g = tint.gains()
                    DetailText("R ${pct(g[0])} · G ${pct(g[1])} · B ${pct(g[2])}")
                }
                Text(pct(tint.strength), style = partsText(20, 600),
                    color = MaterialTheme.colorScheme.primary)
            }
            // Moves the point along its ray only; the hue stays.
            Slider(
                enabled = !locked,
                value = tint.strength,
                onValueChange = { edit(tint.copy(strength = (it * 100).roundToInt() / 100f)) },
            )
        }
        Row(
            Modifier.height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // Locked keeps the calibration from being changed by a stray
            // touch while scrolling the page.
            ColorButton(
                painterResource(if (locked) R.drawable.ic_lock else R.drawable.ic_lock_open),
                stringResource(if (locked) R.string.color_unlock else R.string.color_lock),
                enabled = true,
                Modifier.weight(1f),
            ) {
                locked = !locked
                setLocked(context, locked)
            }
            ColorButton(
                rememberVectorPainter(Icons.Filled.Refresh),
                stringResource(R.string.color_reset),
                enabled = !locked && tint.strength > 0f,
                Modifier.weight(1f),
            ) { edit(tint.copy(strength = 0f)) }
        }
    }

    if (askUnlock) {
        AlertDialog(
            onDismissRequest = { askUnlock = false },
            title = { Text(stringResource(R.string.color_unlock_title)) },
            text = { Text(stringResource(R.string.color_unlock_text)) },
            confirmButton = {
                TextButton(onClick = {
                    locked = false
                    setLocked(context, false)
                    askUnlock = false
                }) { Text(stringResource(R.string.color_unlock)) }
            },
            dismissButton = {
                TextButton(onClick = { askUnlock = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

private const val LOCK_SETTING = "lenovo_color_locked"

private fun isLocked(context: Context) =
    Settings.System.getInt(context.contentResolver, LOCK_SETTING, 0) == 1

private fun setLocked(context: Context, locked: Boolean) =
    Settings.System.putInt(context.contentResolver, LOCK_SETTING, if (locked) 1 else 0)

@Composable
private fun ColorButton(
    icon: Painter,
    label: String,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val color = if (enabled) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    Cell(modifier.fillMaxHeight(),
        Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        vertical = 0.dp) {
        Row(
            Modifier.fillMaxWidth().weight(1f).heightIn(min = 54.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = color)
            Text(label, style = partsText(15, 500), color = color)
        }
    }
}

/**
 * Hue around the circle, strength from the center outwards. A tap moves the
 * point there; dragging only works from the point itself, so a swipe that
 * starts elsewhere scrolls the page instead of changing the color. Outside
 * the circle the point stays on the edge. When [locked], a tap asks to unlock.
 */
@Composable
private fun ColorWheel(
    tint: Tint,
    locked: Boolean,
    onLockedTap: () -> Unit,
    onChange: (Tint) -> Unit,
) {
    val outline = MaterialTheme.colorScheme.outline
    val knobBorder = MaterialTheme.colorScheme.surface
    val currentTint by rememberUpdatedState(tint)
    val currentLocked by rememberUpdatedState(locked)
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(1f).pointerInput(Unit) {
            val r = size.width / 2f
            fun at(p: Offset) {
                val dx = p.x - r
                val dy = p.y - r
                val hue = ((Math.toDegrees(atan2(dy, dx).toDouble()) + 360.0) % 360.0).toFloat()
                onChange(Tint(hue, ((hypot(dx, dy) / r).coerceIn(0f, 1f) * 100)
                    .roundToInt() / 100f))
            }
            fun knob(): Offset {
                val a = Math.toRadians(currentTint.hue.toDouble())
                return Offset(r + (cos(a) * currentTint.strength * r).toFloat(),
                    r + (sin(a) * currentTint.strength * r).toFloat())
            }
            val grab = 36.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val onKnob = !currentLocked && (down.position - knob()).getDistance() <= grab
                if (onKnob) {
                    val slop = awaitTouchSlopOrCancellation(down.id) { change, _ ->
                        change.consume()
                    } ?: return@awaitEachGesture
                    at(slop.position)
                    drag(slop.id) { change ->
                        at(change.position)
                        change.consume()
                    }
                    return@awaitEachGesture
                }
                // Elsewhere only a tap counts. Nothing is consumed, so the
                // page takes a swipe as a scroll and the wait is cancelled.
                val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                if ((up.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    return@awaitEachGesture
                }
                if (currentLocked) onLockedTap() else at(up.position)
            }
        }
    ) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        // Sweep gradients start at 3 o'clock and run clockwise, like the hue angle.
        val hues = List(13) {
            Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 30f, 1f, 1f)))
        }
        drawCircle(Brush.sweepGradient(hues, c), r, c)
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), c, r),
            r, c)
        drawCircle(outline.copy(alpha = 0.4f), r, c, style = Stroke(1.dp.toPx()))

        val a = Math.toRadians(tint.hue.toDouble())
        val p = Offset(c.x + (cos(a) * tint.strength * r).toFloat(),
            c.y + (sin(a) * tint.strength * r).toFloat())
        val t = hueRgb(tint.hue)
        val fill = Color(
            1f - tint.strength * (1f - t[0]),
            1f - tint.strength * (1f - t[1]),
            1f - tint.strength * (1f - t[2]),
        )
        drawCircle(Color.Black.copy(alpha = 0.25f), 17.dp.toPx(), p + Offset(0f, 1.dp.toPx()))
        drawCircle(knobBorder, 16.dp.toPx(), p)
        drawCircle(fill, 12.dp.toPx(), p)
    }
}

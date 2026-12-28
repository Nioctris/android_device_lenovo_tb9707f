/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.lineageos.lenovoparts.R

/**
 * A whole-number slider whose range above [limit] is hatched and locked
 * while [locked]. The value label follows the thumb; [onCommit] runs on
 * release. A tap on the locked part calls [onUnlockRequest].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockedSlider(
    title: String,
    value: Int,
    range: IntRange,
    limit: Int,
    locked: Boolean,
    enabled: Boolean,
    format: (Int) -> String,
    onCommit: (Int) -> Unit,
    onUnlockRequest: () -> Unit,
    onLock: () -> Unit,
    note: String,
) {
    var drag by remember(value, locked) { mutableFloatStateOf(value.toFloat()) }
    val haptic = LocalHapticFeedback.current
    // A warning red that no section color of a slider comes close to.
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val hatch = if (light) Color(0xFFC62828) else Color(0xFFFF5A4F)
    val span = (range.last - range.first).toFloat()
    Cell {
        Row(
            Modifier.alpha(if (enabled) 1f else 0.38f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TitleText(title, Modifier.weight(1f))
            Text(format(drag.toInt()), Modifier.padding(start = 12.dp),
                style = partsText(20, 600), color = MaterialTheme.colorScheme.primary)
        }
        Box {
            Slider(
                value = drag,
                onValueChange = {
                    // Whole watts; no step ticks, they clutter a 35-step track.
                    val v = Math.round(it).toFloat()
                        .coerceAtMost(if (locked) limit.toFloat() else range.last.toFloat())
                    if (locked && it > limit && drag < limit) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    drag = v
                },
                onValueChangeFinished = { onCommit(drag.toInt()) },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                enabled = enabled,
                track = { state ->
                    Track(
                        value = (state.value - range.first) / span,
                        limit = if (locked) (limit - range.first) / span else 1f,
                        hatch = hatch,
                        enabled = enabled,
                    )
                },
            )
            if (locked) {
                // The locked part of the track: hatched, with a lock; a tap asks to unlock.
                val fraction = (limit - range.first) / span
                Row(Modifier.matchParentSize()) {
                    Spacer(Modifier.weight(fraction.coerceAtLeast(0.01f)))
                    Box(
                        Modifier.weight((1f - fraction).coerceAtLeast(0.01f)).height(48.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                enabled = enabled,
                                onClick = onUnlockRequest,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        // On a plate of its own: the hatching would swallow the lock.
                        Box(
                            Modifier.size(28.dp).alpha(if (enabled) 1f else 0.38f)
                                .clip(CircleShape).background(hatch),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.Lock, contentDescription = null,
                                modifier = Modifier.size(17.dp),
                                tint = if (light) Color.White
                                    else colorResource(R.color.section_ink))
                        }
                    }
                }
            }
        }
        Row {
            DetailText(format(range.first), Modifier.weight(1f))
            DetailText(format(range.last))
        }
        Row(Modifier.padding(top = 4.dp).alpha(if (enabled) 1f else 0.38f),
            verticalAlignment = Alignment.CenterVertically) {
            DetailText(note, Modifier.weight(1f))
            if (!locked) {
                TextButton(onClick = onLock, enabled = enabled) {
                    Icon(Icons.Outlined.Lock, contentDescription = null,
                        modifier = Modifier.padding(end = 6.dp).size(18.dp))
                    Text(stringResource(R.string.charging_power_lock), style = partsText(15, 500))
                }
            }
        }
    }
}

/**
 * The track in three parts: up to the handle, on to the [limit] and the
 * hatched part above it. The space around the handle is cut out of all of
 * them alike, also where the handle touches the hatching.
 */
@Composable
private fun Track(value: Float, limit: Float, hatch: Color, enabled: Boolean) {
    val colors = MaterialTheme.colorScheme
    val active = if (enabled) colors.primary else colors.onSurface.copy(alpha = 0.38f)
    val inactive = if (enabled) colors.secondaryContainer else colors.onSurface.copy(alpha = 0.12f)
    val red = if (enabled) hatch else hatch.copy(alpha = 0.38f)
    Canvas(Modifier.fillMaxWidth().height(16.dp)) {
        val outer = size.height / 2
        val inner = 2.dp.toPx()
        val handle = value * size.width
        val space = HANDLE_SPACE.toPx()
        val locked = limit * size.width
        // Square ends inside the track, round ones at its ends.
        fun part(from: Float, to: Float): Path? {
            if (to - from < 2 * inner) return null
            val start = CornerRadius(if (from <= 0f) outer else inner)
            val end = CornerRadius(if (to >= size.width) outer else inner)
            return Path().apply {
                addRoundRect(RoundRect(Rect(from, 0f, to, size.height), start, end, end, start))
            }
        }
        part(0f, handle - space)?.let { drawPath(it, active) }
        val after = handle + space
        part(after, if (limit < 1f) locked - GAP.toPx() / 2 else size.width)
            ?.let { drawPath(it, inactive) }
        if (limit < 1f) part(maxOf(after, locked + GAP.toPx() / 2), size.width)?.let {
            clipPath(it) {
                drawRect(red.copy(alpha = red.alpha * 0.22f))
                val step = 8.dp.toPx()
                var x = locked - size.height
                while (x < size.width) {
                    drawLine(red, Offset(x, size.height), Offset(x + size.height, 0f),
                        strokeWidth = 1.5.dp.toPx())
                    x += step
                }
            }
        }
    }
}

/** From the middle of the handle to the track on either side. */
private val HANDLE_SPACE = 8.dp
private val GAP = 2.dp

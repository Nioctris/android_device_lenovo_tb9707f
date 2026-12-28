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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
                        Canvas(
                            Modifier.fillMaxWidth().padding(end = 2.dp).height(16.dp)
                                .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                        ) {
                            val step = 8.dp.toPx()
                            var x = -size.height
                            while (x < size.width) {
                                drawLine(hatch, Offset(x, size.height), Offset(x + size.height, 0f),
                                    strokeWidth = 1.5.dp.toPx())
                                x += step
                            }
                        }
                        // On a plate of its own: the hatching would swallow the lock.
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(hatch),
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

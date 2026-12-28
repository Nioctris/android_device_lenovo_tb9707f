/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.ui

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.delay

/*
 * Readings arrive twice a second. Bars, charts and numbers glide from one to
 * the next, at 30 frames per second: the pages show the load themselves.
 */

private const val FRAME_MS = 33L
/** A little less than the time between two readings. */
private const val GLIDE_MS = 430f

/** Calls [step] with a progress up to 1, or once if animations are turned off. */
suspend fun glide(step: (Float) -> Unit) {
    if (ValueAnimator.areAnimatorsEnabled()) {
        val start = SystemClock.uptimeMillis()
        while (true) {
            delay(FRAME_MS)
            val progress = (SystemClock.uptimeMillis() - start) / GLIDE_MS
            if (progress >= 1) break
            step(FastOutSlowInEasing.transform(progress))
        }
    }
    step(1f)
}

internal fun between(from: Float, to: Float, progress: Float) = from + (to - from) * progress

/** Follows [target] smoothly; starts at the first value. */
@Composable
fun rememberGlide(target: Float): State<Float> {
    val shown = remember { mutableFloatStateOf(target) }
    LaunchedEffect(target) {
        val from = shown.floatValue
        if (from != target) glide { shown.floatValue = between(from, target, it) }
    }
    return shown
}

/** A reading that is shown as [format] of a number on its way to [value]. */
class Reading(val value: Float, val format: (Float) -> String)

/** The text of a [Reading]; screen readers get the final value at once. */
@Composable
fun ReadingText(reading: Reading, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val number by rememberGlide(reading.value)
    val format by rememberUpdatedState(reading.format)
    // Composes only when the digits change.
    val text by remember { derivedStateOf { format(number) } }
    val final = reading.format(reading.value)
    Text(text, modifier.clearAndSetSemantics { contentDescription = final },
        style = style, color = color)
}

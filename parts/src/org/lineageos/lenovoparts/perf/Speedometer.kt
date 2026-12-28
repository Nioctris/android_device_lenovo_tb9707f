/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.perf

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import org.lineageos.lenovoparts.ui.rememberSystemSettings

/** The icon ic_perf_profile_*, with a needle that swings to the chosen profile. */
@Composable
fun Speedometer(modifier: Modifier, color: Color) {
    val profile by rememberSystemSettings(PerfProfile.SETTING) {
        PerfProfile.get(it.contentResolver)
    }
    val angle = animateFloatAsState(when (profile) {
        PerfProfile.POWERSAVE -> -45f
        PerfProfile.PERFORMANCE -> 45f
        else -> 0f
    }, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow), label = "needle")
    Canvas(modifier) {
        // On the 24 units of the icon.
        val unit = size.width / 24
        fun at(x: Float, y: Float) = Offset(x * unit, y * unit)
        drawArc(color, 180f, 180f, false, at(3f, 9f), Size(18 * unit, 18 * unit),
            style = Stroke(2 * unit, cap = StrokeCap.Round))
        rotate(angle.value, at(12f, 16f)) {
            drawLine(color, at(12f, 16f), at(12f, 8f), 2 * unit, StrokeCap.Round)
        }
        drawCircle(color, 2 * unit, at(12f, 16f))
    }
}

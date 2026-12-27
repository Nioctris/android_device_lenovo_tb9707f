/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.lineageos.lenovoparts.R

private const val POINTS = 144
private const val TILT = 0.4

/** A circle with [waves] soft bumps; [depth] is their height, 0 gives a plain circle. */
class WavyShape(private val waves: Int, private val depth: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density):
            Outline {
        val path = Path()
        for (i in 0 until POINTS) {
            val a = 2 * PI * i / POINTS
            val r = 1 - depth + depth * cos(waves * a)
            val x = (size.width / 2 * (1 + r * cos(a + TILT))).toFloat()
            val y = (size.height / 2 * (1 + r * sin(a + TILT))).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

/** The icon of a section on its own color and shape, so that it is found at a glance. */
@Composable
fun SectionBadge(icon: Int, color: Int, shape: Shape, size: Dp = 44.dp) {
    Box(
        Modifier.size(size).background(colorResource(color), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null,
            modifier = Modifier.size(size * 0.54f), tint = colorResource(R.color.section_ink))
    }
}

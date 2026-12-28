/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.lineageos.lenovoparts.R

private const val POINTS = 144
private const val TILT = 0.4
/** About the page background of the light theme. */
private const val LIGHT_PAGE = 0xFFEEEDF4.toInt()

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

/** The badge color of the section a page belongs to, a color resource; 0 outside of one. */
val LocalAccent = compositionLocalOf { 0 }

/** The section color for text on cells and the page; darker in the light theme. */
@Composable
fun accentText(): Color {
    val accent = LocalAccent.current
    val colors = MaterialTheme.colorScheme
    if (accent == 0) return colors.primary
    val color = colorResource(accent)
    return if (colors.surface.luminance() > 0.5f) deepened(color) else color
}

/** The same hue, saturated and dark enough to read on a light surface and under white text. */
private fun deepened(color: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    // The gray of the last section stays gray.
    if (hsl[1] > 0.3f) hsl[1] = 0.7f
    while (ColorUtils.calculateContrast(ColorUtils.HSLToColor(hsl), LIGHT_PAGE) < 4.5) {
        hsl[2] -= 0.01f
    }
    return Color(ColorUtils.HSLToColor(hsl))
}

/**
 * The controls of a page in the color of its section; surfaces and texts stay
 * those of the system. [accent] is a color resource, 0 changes nothing.
 */
@Composable
fun SectionTheme(accent: Int, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scheme = if (accent == 0) colors else {
        val color = colorResource(accent)
        val light = colors.surface.luminance() > 0.5f
        colors.copy(
            primary = if (light) deepened(color) else lerp(color, Color.White, 0.2f),
            onPrimary = if (light) Color.White else colorResource(R.color.section_ink),
            primaryContainer = lerp(colors.surfaceBright, color, if (light) 0.4f else 0.32f),
            onPrimaryContainer = colors.onSurface,
            secondaryContainer = lerp(colors.surfaceBright, color, if (light) 0.28f else 0.2f),
            onSecondaryContainer = colors.onSurface,
        )
    }
    CompositionLocalProvider(LocalAccent provides accent) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/**
 * The icon of a section on its own color and shape, so that it is found at a
 * glance. [live] draws an icon that shows a state in place of [icon].
 */
@Composable
fun SectionBadge(
    icon: Int,
    color: Int,
    shape: Shape,
    size: Dp = 44.dp,
    selected: Boolean = false,
    live: (@Composable (Modifier, Color) -> Unit)? = null,
) {
    // Choosing a section gives its badge one springy turn; the icon stays upright.
    val turn by animateFloatAsState(if (selected) 90f else 0f,
        spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow), label = "turn")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().graphicsLayer { rotationZ = turn }
            .background(colorResource(color), shape))
        val ink = colorResource(R.color.section_ink)
        if (live != null) live(Modifier.size(size * 0.54f), ink)
        else Icon(painterResource(icon), contentDescription = null,
            modifier = Modifier.size(size * 0.54f), tint = ink)
    }
}

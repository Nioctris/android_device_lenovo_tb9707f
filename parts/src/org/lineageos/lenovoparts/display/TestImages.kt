/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.display

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.ui.partsText

private const val SETTINGS = "com.android.settings"
private val SETTINGS_PREVIEWS = listOf("color_mode_preview1", "color_mode_preview2",
    "color_mode_preview3")

/**
 * The photos of Settings' color mode page, read from its APK at half size.
 * Missing ones are left out.
 */
private fun loadSettingsPreviews(context: Context): List<ImageBitmap> {
    val res = try {
        context.packageManager.getResourcesForApplication(SETTINGS)
    } catch (e: Exception) {
        return emptyList()
    }
    return SETTINGS_PREVIEWS.mapNotNull { name ->
        val id = res.getIdentifier(name, "drawable", SETTINGS)
        if (id == 0) return@mapNotNull null
        try {
            res.openRawResource(id).use {
                BitmapFactory.decodeStream(it, null,
                    BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap()
            }
        } catch (e: Exception) {
            null
        }
    }
}

/**
 * Test images in one frame to swipe through, with a button that shows the
 * picture without the adjustment while it is held.
 */
@Composable
fun TestImages(compare: MutableInteractionSource, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val photos by produceState(emptyList<ImageBitmap>()) {
        value = withContext(Dispatchers.IO) { loadSettingsPreviews(context) }
    }
    val pages: List<@Composable () -> Unit> = photos.map { photo ->
        @Composable {
            Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    } + listOf<@Composable () -> Unit>({ TestChart() }, { Box(Modifier.fillMaxSize().background(Color.White)) })
    val pager = rememberPagerState { pages.size }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxWidth().aspectRatio(3f / 2f)
                .clip(MaterialTheme.shapes.medium),
            pageSpacing = 8.dp,
        ) { page ->
            Box(Modifier.fillMaxSize().clip(MaterialTheme.shapes.medium)) {
                pages.getOrNull(page)?.invoke()
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(pages.size) {
                val color = if (it == pager.currentPage) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant
                Box(Modifier.size(6.dp).clip(CircleShape).background(color))
            }
        }
        Spacer(Modifier.height(8.dp))
        FilledTonalButton(onClick = {}, interactionSource = compare,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.color_compare), style = partsText(14, 500),
                textAlign = TextAlign.Center)
        }
    }
}

/** Gray ramp and steps, primary and secondary bars, and skin tones. */
@Composable
private fun TestChart() {
    Canvas(Modifier.fillMaxSize().background(Color.Black)) {
        val w = size.width
        val h = size.height
        val band = h / 4f
        drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.White)),
            size = Size(w, band))
        val steps = 16
        for (i in 0 until steps) {
            val v = i / (steps - 1f)
            drawRect(Color(v, v, v), Offset(i * w / steps, band), Size(w / steps + 1f, band))
        }
        val bars = listOf(Color.Red, Color.Green, Color.Blue, Color.Cyan, Color.Magenta,
            Color.Yellow)
        for ((i, c) in bars.withIndex()) {
            drawRect(c, Offset(i * w / bars.size, 2 * band), Size(w / bars.size + 1f, band))
        }
        val skin = listOf(0xFFF6D7C3, 0xFFEAC0A2, 0xFFD7A07D, 0xFFB97A56, 0xFF8D5A3B,
            0xFF5C3A24)
        for ((i, c) in skin.withIndex()) {
            drawRect(Color(c), Offset(i * w / skin.size, 3 * band),
                Size(w / skin.size + 1f, band))
        }
    }
}

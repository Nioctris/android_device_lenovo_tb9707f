/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.android.settingslib.spa.framework.compose.LocalNavController
import com.android.settingslib.spa.framework.theme.settingsBackground

/** Set for the pages shown beside the section list: no back arrow. */
val LocalInPane = compositionLocalOf { false }

/** Whether snow may fall on the page; not where it shows the power draw or the load. */
val LocalSnowfall = compositionLocalOf { true }

private val MAX_WIDTH = 720.dp

/**
 * A one-line title and a scrolling column of groups under it. Without [scroll]
 * the content gets the rest of the window, for a lazy list.
 */
@Composable
fun PartsScaffold(
    title: String,
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val inPane = LocalInPane.current
    val nav = LocalNavController.current
    // The section list beside the page covers the start side.
    val sides = if (inPane) WindowInsetsSides.End else WindowInsetsSides.Horizontal
    Column(
        // In the pane the window around it has the background, and the snow on it.
        (if (inPane) Modifier.fillMaxSize() else Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.settingsBackground)
            .snowfall(falling = LocalSnowfall.current))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + sides)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.widthIn(max = MAX_WIDTH).fillMaxWidth()
                .padding(start = if (inPane) 8.dp else 4.dp, end = 20.dp,
                    top = if (inPane) 20.dp else 8.dp, bottom = if (inPane) 6.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!inPane) {
                IconButton(onClick = { nav.navigateBack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface)
                }
            }
            Text(title,
                Modifier.padding(start = if (inPane) 0.dp else 4.dp).semantics { heading() },
                style = partsText(26, 500), color = MaterialTheme.colorScheme.onSurface)
        }
        Column(
            Modifier.fillMaxWidth().weight(1f)
                .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = MAX_WIDTH).fillMaxWidth()
                    .padding(start = if (inPane) 4.dp else 20.dp, end = 20.dp,
                        // Inside the scrolling part, which would cut the snow off.
                        top = SNOW_HEIGHT, bottom = if (scroll) 16.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
            if (scroll) Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
        }
    }
}

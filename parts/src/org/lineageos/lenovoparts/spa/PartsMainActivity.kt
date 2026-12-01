/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.spa

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.settingslib.spa.framework.compose.LocalNavController
import com.android.settingslib.spa.framework.compose.NavControllerWrapper
import com.android.settingslib.spa.framework.theme.SettingsTheme
import com.android.settingslib.spa.framework.theme.settingsBackground
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.ui.LocalInPane
import org.lineageos.lenovoparts.ui.PartsScaffold

/**
 * The window width picks the layout, so full screen, split screen and
 * free-form windows all follow it as they are resized:
 * - wide: a column of sections with names and short summaries;
 * - medium: a rail of section icons, the rest for the settings;
 * - narrow: the list of sections, a section opens over it (phone style).
 */
private const val WIDE_DP = 600
private const val NARROW_DP = 400
private val PANE_WIDTH = 240.dp
private val RAIL_WIDTH = 80.dp

class PartsMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val activity = this
        setContent {
            SettingsTheme {
                val width = LocalConfiguration.current.screenWidthDp
                var selected by rememberSaveable { mutableIntStateOf(0) }
                // Narrow layout only: whether a section is open over the list.
                var opened by rememberSaveable { mutableStateOf(false) }
                val narrow = width < NARROW_DP
                BackHandler(enabled = narrow && opened) { opened = false }

                val nav = object : NavControllerWrapper {
                    override fun navigate(route: String, popUpCurrent: Boolean) {
                        val index = Sections.all.indexOfFirst { it.provider.name == route }
                        if (index >= 0) {
                            selected = index
                            opened = true
                        }
                    }

                    override fun navigateBack() {
                        if (narrow && opened) opened = false else activity.finish()
                    }
                }
                CompositionLocalProvider(LocalNavController provides nav) {
                    when {
                        narrow && opened -> Page(selected, inPane = false)
                        narrow -> PartsScaffold(stringResource(R.string.app_name)) {
                            Sections.all.forEachIndexed { i, section ->
                                SectionRow(section, selected = false) {
                                    selected = i
                                    opened = true
                                }
                            }
                        }
                        else -> Row {
                            if (width >= WIDE_DP) {
                                Box(Modifier.width(PANE_WIDTH).fillMaxHeight()) {
                                    PartsScaffold(stringResource(R.string.app_name)) {
                                        Sections.all.forEachIndexed { i, section ->
                                            SectionRow(section, i == selected, short = true) {
                                                selected = i
                                            }
                                        }
                                    }
                                }
                            } else {
                                Rail(selected) { selected = it }
                            }
                            Box(Modifier.weight(1f).fillMaxHeight()) {
                                Page(selected, inPane = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Page(index: Int, inPane: Boolean) {
    CompositionLocalProvider(LocalInPane provides inPane) {
        key(index) { Sections.all[index].provider.Page(null) }
    }
}

/** Section icons only; a long press shows the name, TalkBack reads it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Rail(selected: Int, onSelect: (Int) -> Unit) {
    Column(
        Modifier.width(RAIL_WIDTH).fillMaxHeight()
            .background(MaterialTheme.colorScheme.settingsBackground)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        Sections.all.forEachIndexed { i, section ->
            val name = stringResource(section.title)
            val active = i == selected
            TooltipBox(
                positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                tooltip = { PlainTooltip { Text(name) } },
                state = rememberTooltipState(),
            ) {
                Box(
                    Modifier.padding(vertical = 6.dp).size(width = 56.dp, height = 40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (active) MaterialTheme.colorScheme.secondaryContainer
                            else Color.Transparent)
                        .clickable { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(section.icon), contentDescription = name,
                        tint = if (active) MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.android.settingslib.spa.framework.compose.LocalNavController
import com.android.settingslib.spa.framework.compose.NavControllerWrapper
import com.android.settingslib.spa.framework.theme.SettingsTheme
import com.android.settingslib.spa.framework.theme.settingsBackground
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.ui.AppIcon
import org.lineageos.lenovoparts.ui.LocalInPane
import org.lineageos.lenovoparts.ui.LocalSnowfall
import org.lineageos.lenovoparts.ui.PartsScaffold
import org.lineageos.lenovoparts.ui.SectionBadge
import org.lineageos.lenovoparts.ui.SectionTheme
import org.lineageos.lenovoparts.ui.Snow
import org.lineageos.lenovoparts.ui.partsText
import org.lineageos.lenovoparts.ui.snowfall

/** From this width on the sections are a full list, below it a rail. */
private const val WIDE_DP = 840
/** Below this width even the rail does not fit: the list opens pages over itself. */
private const val NARROW_DP = 400
private val LIST_WIDTH = 332.dp
private val RAIL_WIDTH = 92.dp
/** The rail cannot grow with the text, so its labels stop at this scale. */
private const val RAIL_FONT_SCALE = 1.15f

/** All sections in one window, with the section list always at hand. */
class PartsMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SettingsTheme { PartsMain(onExit = ::finish) }
        }
    }
}

@Composable
fun PartsMain(start: Int = 0, onExit: () -> Unit) {
    val width = LocalConfiguration.current.screenWidthDp
    var selected by rememberSaveable { mutableIntStateOf(start) }
    // Narrow layout only: whether a section is open over the list.
    var opened by rememberSaveable { mutableStateOf(false) }
    val narrow = width < NARROW_DP
    BackHandler(enabled = narrow && opened) { opened = false }

    val open = { index: Int ->
        selected = index
        opened = true
    }
    val nav = object : NavControllerWrapper {
        override fun navigate(route: String, popUpCurrent: Boolean) {
            val index = Sections.all.indexOfFirst { it.provider.name == route }
            if (index >= 0) open(index)
        }

        override fun navigateBack() {
            if (narrow && opened) opened = false else onExit()
        }
    }
    CompositionLocalProvider(LocalNavController provides nav) {
        when {
            narrow && opened -> Page(selected, inPane = false)
            narrow -> PartsScaffold(stringResource(R.string.app_name)) {
                SectionList(selected = -1) { { open(Sections.all.indexOf(it)) } }
            }
            else -> Row(
                Modifier.background(MaterialTheme.colorScheme.settingsBackground)
                    .snowfall(falling = !Sections.all[selected].measures,
                        list = if (width >= WIDE_DP) LIST_WIDTH else RAIL_WIDTH)
            ) {
                if (width >= WIDE_DP) ListPane(selected, open) else Rail(selected, open)
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    Page(selected, inPane = true)
                }
            }
        }
    }
}

@Composable
private fun Page(index: Int, inPane: Boolean) {
    val section = Sections.all[index]
    CompositionLocalProvider(LocalInPane provides inPane,
            LocalSnowfall provides !section.measures) {
        SectionTheme(section.color) {
            key(index) { section.provider.Page(null) }
        }
    }
}

private val PANE_INSETS
    @Composable get() = WindowInsets.safeDrawing
        .only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)

@Composable
private fun ListPane(selected: Int, onSelect: (Int) -> Unit) {
    Column(
        Modifier.windowInsetsPadding(PANE_INSETS)
            .width(LIST_WIDTH).fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(start = 12.dp, end = 4.dp, bottom = 12.dp)
            .selectableGroup(),
    ) {
        Row(Modifier.padding(start = 12.dp, top = 22.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (Snow.inSeason()) SnowSwitch { AppIcon(36.dp, hat = true) }
            Text(stringResource(R.string.app_name),
                style = partsText(24, 500), color = MaterialTheme.colorScheme.onSurface)
        }
        SectionList(selected) { { onSelect(Sections.all.indexOf(it)) } }
    }
}

@Composable
private fun Rail(selected: Int, onSelect: (Int) -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides
            Density(density.density, density.fontScale.coerceAtMost(RAIL_FONT_SCALE))) {
        Column(
            Modifier.windowInsetsPadding(PANE_INSETS)
                .width(RAIL_WIDTH).fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(start = 4.dp, top = 14.dp, bottom = 12.dp)
                .selectableGroup(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SnowSwitch { AppIcon(44.dp, hat = Snow.inSeason()) }
            Spacer(Modifier.height(14.dp))
            Sections.all.forEachIndexed { i, section ->
                RailItem(section, i == selected) { onSelect(i) }
            }
        }
    }
}

/** The app icon turns the snow on and off while there is any. */
@Composable
private fun SnowSwitch(icon: @Composable () -> Unit) {
    if (!Snow.inSeason()) return icon()
    val context = LocalContext.current
    val label = stringResource(R.string.snow)
    Box(
        Modifier.toggleable(Snow.isOn(), interactionSource = null, indication = null,
                role = Role.Switch) { Snow.set(context, it) }
            .semantics { contentDescription = label },
    ) { icon() }
}

@Composable
private fun RailItem(section: Section, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().heightIn(min = 76.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .selectable(selected, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SectionBadge(section.icon, section.color, section.shape, selected = selected,
            live = section.liveIcon)
        Text(stringResource(section.tab), Modifier.padding(top = 4.dp),
            style = partsText(13, if (selected) 700 else 500),
            color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

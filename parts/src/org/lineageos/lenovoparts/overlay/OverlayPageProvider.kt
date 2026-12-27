/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.overlay

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spa.framework.common.SpaEnvironmentFactory
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.ui.Group
import org.lineageos.lenovoparts.ui.PartsScaffold
import org.lineageos.lenovoparts.ui.PickItem
import org.lineageos.lenovoparts.ui.SwitchItem
import org.lineageos.lenovoparts.ui.rememberSystemSettings

/** Colors a row can use instead of the default coloring. */
private val PALETTE = listOf(
    0xFF66DC78, 0xFF4FC3F7, 0xFF7986CB, 0xFFBA68C8, 0xFFF06292,
    0xFFF05046, 0xFFFF8A3C, 0xFFFAC846, 0xFF4DB6AC, 0xFFFFFFFF,
).map { it.toInt() }

private val ROW_TITLES = mapOf(
    StatsOverlay.ROW_FPS to R.string.overlay_row_fps,
    StatsOverlay.ROW_CPU to R.string.overlay_row_cpu,
    StatsOverlay.ROW_GPU to R.string.overlay_row_gpu,
    StatsOverlay.ROW_RAM to R.string.overlay_row_ram,
    StatsOverlay.ROW_INPUT to R.string.overlay_row_input,
    StatsOverlay.ROW_BATTERY to R.string.overlay_row_battery,
)

/** As on the screen: two on top, two at the bottom. */
private val CORNERS = listOf(
    StatsOverlay.CORNER_TOP_START to R.string.overlay_corner_top_start,
    StatsOverlay.CORNER_TOP_END to R.string.overlay_corner_top_end,
    StatsOverlay.CORNER_BOTTOM_START to R.string.overlay_corner_bottom_start,
    StatsOverlay.CORNER_BOTTOM_END to R.string.overlay_corner_bottom_end,
)

private data class OverlayState(
    val enabled: Boolean,
    val rows: Int,
    val compact: Boolean,
    val rateHz: Int,
    val corner: Int,
    val colors: Map<Int, Int>,
)

object OverlayPageProvider : SettingsPageProvider {
    override val name = "Overlay"

    override fun getTitle(arguments: Bundle?): String =
        SpaEnvironmentFactory.instance.appContext.getString(R.string.overlay_title)

    @Composable
    override fun Page(arguments: Bundle?) {
        PartsScaffold(stringResource(R.string.overlay_title)) {
            OverlaySettings()
        }
    }
}

@Composable
private fun OverlaySettings() {
    val context = LocalContext.current
    val state by rememberSystemSettings(
        StatsOverlay.SETTING_ENABLED, StatsOverlay.SETTING_ROWS, StatsOverlay.SETTING_COMPACT,
        StatsOverlay.SETTING_RATE, StatsOverlay.SETTING_CORNER,
        *StatsOverlay.ROWS.map { StatsOverlay.colorKey(it) }.toTypedArray(),
    ) {
        OverlayState(StatsOverlay.isEnabled(it), StatsOverlay.rows(it),
            StatsOverlay.compact(it), StatsOverlay.rateHz(it), StatsOverlay.corner(it),
            StatsOverlay.ROWS.associateWith { row -> StatsOverlay.color(it, row) })
    }
    var picking by remember { mutableStateOf(0) }

    Group {
        SwitchItem(
            title = stringResource(R.string.overlay_enable_title),
            summary = stringResource(R.string.overlay_enable_summary),
            checked = state.enabled,
            start = { OverlayPreview(state) },
        ) { StatsOverlay.setEnabled(context, it) }
    }

    Group(stringResource(R.string.overlay_rows_title)) {
        for (row in StatsOverlay.ROWS) {
            val title = stringResource(ROW_TITLES.getValue(row))
            SwitchItem(
                title = title,
                checked = state.rows and row != 0,
                // The last row left on cannot be switched off.
                enabled = state.rows != row,
                beforeSwitch = { ColorSwatch(title, state.colors[row] ?: 0) { picking = row } },
            ) { StatsOverlay.setRow(context, row, it) }
        }
    }

    Group(stringResource(R.string.overlay_view_title)) {
        val rates = remember { StatsOverlay.RATES.sorted() }
        PickItem(
            title = stringResource(R.string.overlay_rate_title),
            labels = rates.map { pluralStringResource(R.plurals.overlay_rate_value, it, it) },
            selected = rates.indexOf(state.rateHz),
        ) { StatsOverlay.setRateHz(context, rates[it]) }
        PickItem(
            title = stringResource(R.string.overlay_corner_title),
            labels = CORNERS.map { stringResource(it.second) },
            selected = CORNERS.indexOfFirst { it.first == state.corner },
            columns = 2,
        ) { StatsOverlay.setCorner(context, CORNERS[it].first) }
        SwitchItem(
            title = stringResource(R.string.overlay_compact_title),
            summary = stringResource(R.string.overlay_compact_summary),
            checked = state.compact,
        ) { StatsOverlay.setCompact(context, it) }
    }

    if (picking != 0) {
        val row = picking
        ColorDialog(
            title = stringResource(ROW_TITLES.getValue(row)),
            selected = state.colors[row] ?: 0,
            onSelect = {
                StatsOverlay.setColor(context, row, it)
                picking = 0
            },
            onDismiss = { picking = 0 },
        )
    }
}

/** The tablet in small: which rows the overlay shows, in what colors and where. */
@Composable
private fun OverlayPreview(state: OverlayState) {
    val alignment = when (state.corner) {
        StatsOverlay.CORNER_TOP_START -> Alignment.TopStart
        StatsOverlay.CORNER_TOP_END -> Alignment.TopEnd
        StatsOverlay.CORNER_BOTTOM_START -> Alignment.BottomStart
        else -> Alignment.BottomEnd
    }
    val rows = StatsOverlay.ROWS.filter { state.rows and it != 0 }
    Box(
        Modifier.padding(vertical = 12.dp).size(width = 160.dp, height = 100.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0B0C10))
            .padding(4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1F5B47), Color(0xFF27456B))))
            .padding(6.dp)
            .alpha(if (state.enabled) 1f else 0.6f),
        contentAlignment = alignment,
    ) {
        val panel = Modifier.clip(RoundedCornerShape(5.dp)).background(Color(0xB3000000))
            .padding(horizontal = 6.dp, vertical = 5.dp)
        if (state.compact) {
            Row(panel, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (row in rows) PreviewLine(state.colors[row] ?: 0, 13.dp)
            }
        } else {
            Column(panel, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                rows.forEachIndexed { i, row ->
                    PreviewLine(state.colors[row] ?: 0, if (i % 2 == 0) 44.dp else 34.dp)
                }
            }
        }
    }
}

@Composable
private fun PreviewLine(color: Int, width: Dp) {
    Box(Modifier.size(width, 5.dp).clip(CircleShape)
        .background(if (color == 0) Color(0xFF66DC78) else Color(color)))
}

/** The color of a row, a target of its own; a line parts it from the switch. */
@Composable
private fun RowScope.ColorSwatch(title: String, color: Int, onClick: () -> Unit) {
    val description = stringResource(R.string.overlay_row_color, title)
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Swatch(color, Modifier.size(28.dp))
    }
    Box(Modifier.size(width = 1.dp, height = 28.dp)
        .background(MaterialTheme.colorScheme.outlineVariant))
}

/** A filled circle; 0 (the default coloring) shows the default palette as a gradient. */
@Composable
private fun Swatch(color: Int, modifier: Modifier = Modifier, selected: Boolean = false) {
    val ring = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.outline
    val fill = if (color == 0) {
        Modifier.background(Brush.sweepGradient(listOf(
            Color(0xFF66DC78), Color(0xFFFAC846), Color(0xFFFF8A3C), Color(0xFFF05046),
            Color(0xFF66DC78))), CircleShape)
    } else {
        Modifier.background(Color(color), CircleShape)
    }
    Box(modifier.clip(CircleShape).then(fill)
        .border(if (selected) 3.dp else 1.dp, ring, CircleShape))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorDialog(
    title: String,
    selected: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (c in listOf(0) + PALETTE) {
                    Swatch(c, Modifier.size(44.dp).clickable { onSelect(c) },
                        selected = c == selected)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

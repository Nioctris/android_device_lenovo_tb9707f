/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.overlay

import android.os.Bundle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spa.framework.common.SpaEnvironmentFactory
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.ui.Cell
import org.lineageos.lenovoparts.ui.DetailText
import org.lineageos.lenovoparts.ui.Group
import org.lineageos.lenovoparts.ui.PartsScaffold
import org.lineageos.lenovoparts.ui.PickItem
import org.lineageos.lenovoparts.ui.SwitchItem
import org.lineageos.lenovoparts.ui.TitleText
import org.lineageos.lenovoparts.ui.accentText
import org.lineageos.lenovoparts.ui.partsText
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
        ) { StatsOverlay.setEnabled(context, it) }
        Cell {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                OverlayPreview(state) { StatsOverlay.setCorner(context, it) }
                Column(Modifier.weight(1f)) {
                    TitleText(stringResource(R.string.overlay_corner_title))
                    Text(stringResource(CORNERS.first { it.first == state.corner }.second),
                        style = partsText(20, 500), color = accentText())
                    DetailText(stringResource(R.string.overlay_corner_hint),
                        Modifier.padding(top = 4.dp))
                }
            }
        }
    }

    Group(stringResource(R.string.overlay_rows_title)) {
        for (row in StatsOverlay.ROWS) {
            val title = stringResource(ROW_TITLES.getValue(row))
            SwitchItem(
                title = title,
                checked = state.rows and row != 0,
                // The last row left on cannot be switched off.
                enabled = state.rows != row,
                beforeSwitch = {
                    ColorButton(title, row, state.colors[row] ?: 0, picking == row) {
                        picking = if (picking == row) 0 else row
                    }
                },
            ) { StatsOverlay.setRow(context, row, it) }
            AnimatedVisibility(picking == row) {
                Palette(row, state.colors[row] ?: 0) { StatsOverlay.setColor(context, row, it) }
            }
        }
    }

    Group(stringResource(R.string.overlay_view_title)) {
        val rates = remember { StatsOverlay.RATES.sorted() }
        PickItem(
            title = stringResource(R.string.overlay_rate_title),
            labels = rates.map { pluralStringResource(R.plurals.overlay_rate_value, it, it) },
            selected = rates.indexOf(state.rateHz),
        ) { StatsOverlay.setRateHz(context, rates[it]) }
        SwitchItem(
            title = stringResource(R.string.overlay_compact_title),
            summary = stringResource(R.string.overlay_compact_summary),
            checked = state.compact,
        ) { StatsOverlay.setCompact(context, it) }
    }
}

/**
 * The tablet in small: which rows the overlay shows, in what colors and where.
 * A tap on a corner moves the overlay there.
 */
@Composable
private fun OverlayPreview(state: OverlayState, onCorner: (Int) -> Unit) {
    val rows = StatsOverlay.ROWS.filter { state.rows and it != 0 }
    Box(
        Modifier.size(width = 236.dp, height = 148.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0B0C10))
            .padding(5.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1F5B47), Color(0xFF27456B))))
            .selectableGroup(),
    ) {
        for ((corner, name) in CORNERS) {
            val description = stringResource(name)
            val alignment = when (corner) {
                StatsOverlay.CORNER_TOP_START -> Alignment.TopStart
                StatsOverlay.CORNER_TOP_END -> Alignment.TopEnd
                StatsOverlay.CORNER_BOTTOM_START -> Alignment.BottomStart
                else -> Alignment.BottomEnd
            }
            Box(
                Modifier.align(alignment).fillMaxSize(0.5f)
                    .selectable(corner == state.corner, role = Role.RadioButton) {
                        onCorner(corner)
                    }
                    .semantics { contentDescription = description }
                    .padding(9.dp),
                contentAlignment = alignment,
            ) {
                if (corner == state.corner) {
                    PreviewPanel(state, rows, Modifier.alpha(if (state.enabled) 1f else 0.6f))
                } else {
                    // An empty place the overlay can move to.
                    Canvas(Modifier.size(width = 62.dp, height = 36.dp)) {
                        drawRoundRect(Color(0x8CFFFFFF), cornerRadius = CornerRadius(6.dp.toPx()),
                            style = Stroke(1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(
                                    floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewPanel(state: OverlayState, rows: List<Int>, modifier: Modifier) {
    val panel = modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xB3000000))
        .padding(horizontal = 8.dp, vertical = 7.dp)
    if (state.compact) {
        Row(panel, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in rows) PreviewLine(row, state.colors[row] ?: 0, 11.dp)
        }
    } else {
        Column(panel, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.forEachIndexed { i, row ->
                PreviewLine(row, state.colors[row] ?: 0, if (i % 2 == 0) 54.dp else 42.dp)
            }
        }
    }
}

@Composable
private fun PreviewLine(row: Int, color: Int, width: Dp) {
    Box(Modifier.size(width, 5.dp).rowLine(row, color))
}

/** What a row without a color of its own does: green to red by the value. */
private val AUTO = listOf(Color(0xFF66DC78), Color(0xFFFAC846), Color(0xFFF05046))

/** A round-ended line in the color of [row]; [color] 0 shows its automatic colors. */
private fun Modifier.rowLine(row: Int, color: Int) = clip(CircleShape).background(when {
    color != 0 -> SolidColor(Color(color))
    row == StatsOverlay.ROW_INPUT -> SolidColor(AUTO.first())
    // Charging and discharging.
    row == StatsOverlay.ROW_BATTERY -> Brush.horizontalGradient(
        0.5f to AUTO.first(), 0.5f to AUTO.last())
    else -> Brush.horizontalGradient(AUTO)
})

/** The line of a row as the overlay draws it; opens the palette under the row. */
@Composable
private fun ColorButton(title: String, row: Int, color: Int, open: Boolean, onClick: () -> Unit) {
    val description = stringResource(R.string.overlay_row_color, title)
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.height(48.dp).padding(vertical = 6.dp).clip(CircleShape)
            .background(if (open) colors.secondaryContainer else colors.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(start = 14.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 34.dp, height = 10.dp).rowLine(row, color))
        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null,
            modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = if (open) 180f else 0f },
            tint = colors.onSurfaceVariant)
    }
}

/** The automatic coloring and the [PALETTE] in one line. */
@Composable
private fun Palette(row: Int, selected: Int, onSelect: (Int) -> Unit) {
    val names = stringArrayResource(R.array.overlay_color_names)
    // A large font needs the whole width for the first button.
    val stacked = LocalDensity.current.fontScale >= 1.4f
    Cell(vertical = 8.dp) {
        Column(Modifier.selectableGroup()) {
            if (stacked) AutoButton(row, selected == 0, Modifier.fillMaxWidth()) { onSelect(0) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!stacked) {
                    AutoButton(row, selected == 0, Modifier.weight(2.6f)) { onSelect(0) }
                }
                PALETTE.forEachIndexed { i, color ->
                    ColorDot(color, names[i], color == selected, Modifier.weight(1f)) {
                        onSelect(color)
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoButton(row: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.heightIn(min = 48.dp).padding(vertical = 4.dp).clip(CircleShape)
            .background(if (selected) colors.primary else colors.surfaceContainerHigh)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // On a plate of its own: the button may be as green as the line.
        Box(Modifier.clip(CircleShape).background(colors.surfaceContainerHigh).padding(4.dp)) {
            Box(Modifier.size(width = 22.dp, height = 10.dp).rowLine(row, 0))
        }
        Text(stringResource(R.string.overlay_color_auto), Modifier.padding(start = 5.dp),
            style = partsText(15, 500), maxLines = 1,
            color = if (selected) colors.onPrimary else colors.onSurface)
    }
}

@Composable
private fun ColorDot(
    color: Int,
    name: String,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val size by animateDpAsState(if (selected) 32.dp else 24.dp, label = "dot")
    Box(
        modifier.height(48.dp).clip(CircleShape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(size).clip(CircleShape).background(Color(color))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = null,
                    modifier = Modifier.size(20.dp), tint = colorResource(R.color.section_ink))
            }
        }
    }
}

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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spa.framework.common.SpaEnvironmentFactory
import com.android.settingslib.spa.framework.theme.SettingsSpace
import com.android.settingslib.spa.widget.preference.ListPreferenceModel
import com.android.settingslib.spa.widget.preference.ListPreferenceOption
import com.android.settingslib.spa.widget.preference.RadioPreferences
import com.android.settingslib.spa.widget.preference.SwitchPreference
import com.android.settingslib.spa.widget.preference.SwitchPreferenceModel
import com.android.settingslib.spa.widget.ui.Category
import com.android.settingslib.spa.widget.ui.CategoryTitle
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.ui.PartsScaffold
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

    Category {
        SwitchPreference(object : SwitchPreferenceModel {
            override val title = context.getString(R.string.overlay_enable_title)
            override val summary = { context.getString(R.string.overlay_enable_summary) }
            override val checked = { state.enabled }
            override val onCheckedChange: (Boolean) -> Unit = {
                StatsOverlay.setEnabled(context, it)
            }
        })
    }

    Spacer(Modifier.height(8.dp))
    Box(Modifier.padding(horizontal = SettingsSpace.small1)) {
        CategoryTitle(stringResource(R.string.overlay_rows_title))
    }
    Category {
        for (row in StatsOverlay.ROWS) {
            RowItem(
                title = stringResource(ROW_TITLES.getValue(row)),
                color = state.colors[row] ?: 0,
                checked = state.rows and row != 0,
                // The last row left on cannot be switched off.
                changeable = state.rows != row,
                onColorClick = { picking = row },
                onCheckedChange = { StatsOverlay.setRow(context, row, it) },
            )
        }
    }

    Spacer(Modifier.height(8.dp))
    Category {
        SwitchPreference(object : SwitchPreferenceModel {
            override val title = context.getString(R.string.overlay_compact_title)
            override val summary = { context.getString(R.string.overlay_compact_summary) }
            override val checked = { state.compact }
            override val onCheckedChange: (Boolean) -> Unit = {
                StatsOverlay.setCompact(context, it)
            }
        })
    }

    val rate = remember { mutableIntStateOf(0) }
    rate.intValue = state.rateHz
    RadioPreferences(object : ListPreferenceModel {
        override val title = context.getString(R.string.overlay_rate_title)
        override val options = StatsOverlay.RATES.map {
            ListPreferenceOption(it,
                context.resources.getQuantityString(R.plurals.overlay_rate_value, it, it))
        }
        override val selectedId: IntState = rate
        override val onIdSelected: (Int) -> Unit = { StatsOverlay.setRateHz(context, it) }
    })

    val corner = remember { mutableIntStateOf(0) }
    corner.intValue = state.corner
    RadioPreferences(object : ListPreferenceModel {
        override val title = context.getString(R.string.overlay_corner_title)
        override val options = listOf(
            ListPreferenceOption(StatsOverlay.CORNER_TOP_END,
                context.getString(R.string.overlay_corner_top_end)),
            ListPreferenceOption(StatsOverlay.CORNER_TOP_START,
                context.getString(R.string.overlay_corner_top_start)),
            ListPreferenceOption(StatsOverlay.CORNER_BOTTOM_END,
                context.getString(R.string.overlay_corner_bottom_end)),
            ListPreferenceOption(StatsOverlay.CORNER_BOTTOM_START,
                context.getString(R.string.overlay_corner_bottom_start)),
        )
        override val selectedId: IntState = corner
        override val onIdSelected: (Int) -> Unit = { StatsOverlay.setCorner(context, it) }
    })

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

/** A metric: its name, a color swatch to change its color, and a switch. */
@Composable
private fun RowItem(
    title: String,
    color: Int,
    checked: Boolean,
    changeable: Boolean,
    onColorClick: () -> Unit,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(enabled = changeable || !checked) { onCheckedChange(!checked) }
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Swatch(color, Modifier.size(32.dp).clickable(onClick = onColorClick))
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange,
            enabled = changeable || !checked)
    }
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

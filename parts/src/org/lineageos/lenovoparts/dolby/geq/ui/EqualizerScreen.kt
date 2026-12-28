/*
 * Copyright (C) 2024 Paranoid Android
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.dolby.geq.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.dolby.geq.data.Preset
import org.lineageos.lenovoparts.ui.Cell
import org.lineageos.lenovoparts.ui.DetailText
import org.lineageos.lenovoparts.ui.Group
import org.lineageos.lenovoparts.ui.TitleText
import org.lineageos.lenovoparts.ui.accentText
import org.lineageos.lenovoparts.ui.partsText

private const val COLUMNS = 3

private enum class Ask { SAVE, RENAME, DELETE, RESET }

/** The sliders of all bands and under them the presets, each with its curve. */
@Composable
fun EqualizerScreen(viewModel: EqualizerViewModel) {
    val presets by viewModel.presets.collectAsState()
    val current by viewModel.preset.collectAsState()
    var ask by remember { mutableStateOf<Ask?>(null) }
    fun isCurrent(p: Preset) = p.name == current.name && p.isUserDefined == current.isUserDefined

    Group {
        Cell(vertical = 16.dp) {
            Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                // Changed gains are no preset until they are saved.
                TitleText(if (current.isUserDefined || presets.any(::isCurrent)) current.name
                    else stringResource(R.string.dolby_preset_custom), Modifier.weight(1f))
                DetailText(stringResource(R.string.eq_unit))
            }
            EqualizerBands(current.bandGains, viewModel::setGain)
        }
        ActionRow {
            Action(painterResource(R.drawable.save_as_24px), stringResource(R.string.eq_save),
                Modifier.weight(1f)) { ask = Ask.SAVE }
            Action(painterResource(R.drawable.reset_settings_24px),
                stringResource(R.string.dolby_geq_reset_gains), Modifier.weight(1f)) {
                if (current.isUserDefined) ask = Ask.RESET else viewModel.reset()
            }
        }
        if (current.isUserDefined) {
            ActionRow {
                Action(rememberVectorPainter(Icons.Filled.Edit),
                    stringResource(R.string.dolby_geq_rename_preset), Modifier.weight(1f)) {
                    ask = Ask.RENAME
                }
                Action(rememberVectorPainter(Icons.Filled.Delete),
                    stringResource(R.string.dolby_geq_delete_preset), Modifier.weight(1f)) {
                    ask = Ask.DELETE
                }
            }
        }
    }
    Group(stringResource(R.string.eq_presets)) {
        for (row in presets.chunked(COLUMNS)) {
            ActionRow {
                for (preset in row) {
                    PresetTile(preset, isCurrent(preset), Modifier.weight(1f)) {
                        viewModel.setPreset(preset)
                    }
                }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }

    val dismiss = { ask = null }
    when (ask) {
        Ask.SAVE -> PresetNameDialog(
            title = stringResource(R.string.dolby_geq_new_preset),
            onPresetNameSet = { viewModel.createNewPreset(name = it) },
            onDismissDialog = dismiss,
        )
        Ask.RENAME -> PresetNameDialog(
            title = stringResource(R.string.dolby_geq_rename_preset),
            presetName = current.name,
            onPresetNameSet = { viewModel.renamePreset(preset = current, name = it) },
            onDismissDialog = dismiss,
        )
        Ask.DELETE -> ConfirmationDialog(
            text = stringResource(R.string.dolby_geq_delete_preset_prompt),
            onConfirm = { viewModel.deletePreset(current) },
            onDismiss = dismiss,
        )
        Ask.RESET -> ConfirmationDialog(
            text = stringResource(R.string.dolby_geq_reset_gains_prompt),
            onConfirm = { viewModel.reset() },
            onDismiss = dismiss,
        )
        null -> {}
    }
}

/** Cells of the same height beside each other. */
@Composable
private fun ActionRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(2.dp), content = content)

@Composable
private fun Action(icon: Painter, label: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(colors.surfaceBright)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp),
            tint = colors.primary)
        Spacer(Modifier.width(10.dp))
        Text(label, style = partsText(15, 500), color = colors.primary)
    }
}

@Composable
private fun PresetTile(
    preset: Preset,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val line = if (selected) accentText() else colors.onSurfaceVariant
    Cell(
        modifier.fillMaxHeight(),
        Modifier.background(if (selected) colors.secondaryContainer else colors.surfaceBright)
            .selectable(selected, role = Role.RadioButton, onClick = onClick),
        vertical = 12.dp,
    ) {
        Canvas(Modifier.fillMaxWidth().height(36.dp)) {
            val gains = preset.bandGains.map { it.gain }
            val step = size.width / (gains.size - 1)
            val half = size.height / 2
            // Most built-in presets stay within 70 units; a stronger one gets a lower curve.
            val span = maxOf(70, gains.maxOf { abs(it) })
            val points = gains.mapIndexed { i, g ->
                Offset(i * step, half - (half - 2.dp.toPx()) * g / span)
            }
            drawPath(smoothCurve(points), line,
                style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
        Text(preset.name, Modifier.padding(top = 6.dp), maxLines = 2,
            overflow = TextOverflow.Ellipsis, style = partsText(15, if (selected) 600 else 500),
            color = colors.onSurface)
    }
}

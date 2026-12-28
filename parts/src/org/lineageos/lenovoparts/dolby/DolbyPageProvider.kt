/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.dolby

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spa.framework.common.SpaEnvironmentFactory
import kotlin.math.abs
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.dolby.geq.EqualizerActivity
import org.lineageos.lenovoparts.dolby.headphones.HeadphoneCurve
import org.lineageos.lenovoparts.dolby.headphones.MiniCurve
import org.lineageos.lenovoparts.ui.Cell
import org.lineageos.lenovoparts.ui.ClickItem
import org.lineageos.lenovoparts.ui.DetailText
import org.lineageos.lenovoparts.ui.Group
import org.lineageos.lenovoparts.ui.Item
import org.lineageos.lenovoparts.ui.PartsScaffold
import org.lineageos.lenovoparts.ui.PartsSwitch
import org.lineageos.lenovoparts.ui.PickItem
import org.lineageos.lenovoparts.ui.SwitchItem
import org.lineageos.lenovoparts.ui.TitleText
import org.lineageos.lenovoparts.ui.accentText
import org.lineageos.lenovoparts.ui.snowDrift
import org.lineageos.lenovoparts.ui.partsText

object DolbyPageProvider : SettingsPageProvider {
    override val name = "Dolby"

    override fun getTitle(arguments: Bundle?): String =
        SpaEnvironmentFactory.instance.appContext.getString(R.string.dolby_title)

    @Composable
    override fun Page(arguments: Bundle?) {
        PartsScaffold(stringResource(R.string.dolby_title)) {
            DolbySettings()
        }
    }
}

private val ATTRIBUTES_MEDIA = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA)
    .build()

private fun isOnSpeaker(audio: AudioManager) =
    audio.getDevicesForAttributes(ATTRIBUTES_MEDIA).firstOrNull()?.type ==
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER

/** Everything the page shows, read from the effect in one go. */
private data class DolbyState(
    val on: Boolean,
    val bluetooth: Boolean,
    /** Off on the current output only. */
    val bypassed: Boolean,
    val profile: Int,
    val preset: String,
    val gains: List<Int>,
    val ieq: Int,
    val spkVirt: Boolean,
    val hpVirt: Boolean,
    val stereo: Int,
    val dialogue: Int,
    val bass: Boolean,
    val volume: Boolean,
    /** The correction of the connected headphones; null without one. */
    val curve: HeadphoneCurve?,
    val processingOff: Boolean,
)

private fun read(c: DolbyController) = DolbyState(
    on = c.dsOn,
    bluetooth = c.bluetoothOn,
    bypassed = c.bypassed,
    profile = c.profile,
    preset = c.getPresetName(),
    // The effect has 20 bands, the equalizer sets every other one of them.
    gains = c.getPreset().split(",").mapNotNull { it.toIntOrNull() }
        .filterIndexed { i, _ -> i % 2 == 0 },
    ieq = c.getIeqPreset(),
    spkVirt = c.getSpeakerVirtEnabled(),
    hpVirt = c.getHeadphoneVirtEnabled(),
    stereo = c.getStereoWideningAmount(),
    dialogue = c.getDialogueEnhancerAmount(),
    bass = c.getBassEnhancerEnabled(),
    volume = c.getVolumeLevelerEnabled(),
    curve = if (c.headphoneStore.enabled) {
        c.currentHeadphones()?.let { c.headphoneStore.curve(it.key) }
    } else null,
    processingOff = c.processingOff,
)

@Composable
private fun DolbySettings() {
    val context = LocalContext.current
    val controller = remember { DolbyController.getInstance(context) }
    var state by remember { mutableStateOf(read(controller)) }
    val refresh = { state = read(controller) }
    val openHeadphones = {
        context.startActivity(Intent(context, EqualizerActivity::class.java)
            .putExtra(EqualizerActivity.EXTRA_HEADPHONES, true))
    }

    // Headphone-only options follow the current media output.
    val audio = remember { context.getSystemService(AudioManager::class.java)!! }
    var onSpeaker by remember { mutableStateOf(isOnSpeaker(audio)) }
    DisposableEffect(audio) {
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<AudioDeviceInfo>) {
                onSpeaker = isOnSpeaker(audio)
                // The controller may hear of the new output after this page.
                controller.onOutputChanged()
                refresh()
            }
            override fun onAudioDevicesRemoved(removed: Array<AudioDeviceInfo>) {
                onSpeaker = isOnSpeaker(audio)
                // The controller may hear of the new output after this page.
                controller.onOutputChanged()
                refresh()
            }
        }
        audio.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        onDispose { audio.unregisterAudioDeviceCallback(callback) }
    }

    // The equalizer is a screen of its own: re-read when coming back.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    MainSwitch(state.on) {
        controller.dsOn = it
        refresh()
    }

    val profiles = remember {
        options(context, R.array.dolby_profile_entries, R.array.dolby_profile_values)
    }
    val profileName = profiles.firstOrNull { it.id == state.profile }?.name
    // An unknown profile (set by something else) has no settings to show.
    val enabled = state.on && profileName != null

    Group {
        Choice(stringResource(R.string.dolby_profile_title), profiles, state.profile,
            enabled = state.on, icons = PROFILE_ICONS) {
            controller.selectProfile(it)
            refresh()
        }
        val openEqualizer = {
            context.startActivity(Intent(context, EqualizerActivity::class.java))
        }
        // With headphones on, their options need the room.
        if (onSpeaker) {
            EqualizerCell(state.preset, state.gains, enabled, openEqualizer)
        } else {
            ClickItem(stringResource(R.string.dolby_preset), state.preset, enabled,
                onClick = openEqualizer) { GainBars(state.gains, enabled) }
        }
        Choice(stringResource(R.string.dolby_ieq),
            options(context, R.array.dolby_ieq_entries, R.array.dolby_ieq_values),
            if (state.processingOff) 0 else state.ieq, enabled && !state.processingOff) {
            controller.setIeqPreset(it)
            refresh()
        }
        Choice(stringResource(R.string.dolby_dialogue_enhancer),
            options(context, R.array.dolby_dialogue_entries, R.array.dolby_dialogue_values),
            state.dialogue, enabled) {
            controller.setDialogueEnhancerAmount(it)
            refresh()
        }
        SwitchItem(stringResource(R.string.dolby_spk_virtualizer), state.spkVirt,
            enabled = enabled) {
            controller.setSpeakerVirtEnabled(it)
            refresh()
        }
        SwitchItem(stringResource(R.string.dolby_volume_leveler), state.volume,
            enabled = enabled) {
            controller.setVolumeLevelerEnabled(it)
            refresh()
        }
    }

    val headphonesEnabled = enabled && !state.bypassed
    Group(stringResource(R.string.dolby_category_headphones)) {
        SwitchItem(stringResource(R.string.dolby_bluetooth), state.bluetooth,
            stringResource(R.string.dolby_bluetooth_summary), state.on) {
            controller.bluetoothOn = it
            refresh()
        }
        if (onSpeaker) {
            ClickItem(stringResource(R.string.dolby_no_headphones),
                stringResource(R.string.dolby_no_headphones_summary),
                onClick = openHeadphones) {
                Icon(painterResource(R.drawable.ic_bluetooth_audio), contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            ClickItem(stringResource(R.string.hp_correction),
                state.curve?.model ?: stringResource(R.string.hp_off), headphonesEnabled,
                onClick = openHeadphones) {
                state.curve?.let {
                    MiniCurve(it.gains, accentText(), Modifier.size(150.dp, 36.dp))
                }
            }
        }
        if (!onSpeaker && state.processingOff) {
            Item(stringResource(R.string.hp_processing_off),
                stringResource(R.string.hp_processing_off_summary), headphonesEnabled) {
                Icon(painterResource(R.drawable.ic_lock), contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (!onSpeaker) {
            SwitchItem(stringResource(R.string.dolby_hp_virtualizer), state.hpVirt,
                enabled = headphonesEnabled) {
                controller.setHeadphoneVirtEnabled(it)
                refresh()
            }
            Choice(stringResource(R.string.dolby_stereo_widening),
                options(context, R.array.dolby_stereo_entries, R.array.dolby_stereo_values),
                state.stereo, headphonesEnabled && state.hpVirt) {
                controller.setStereoWideningAmount(it)
                refresh()
            }
            SwitchItem(stringResource(R.string.dolby_bass_enhancer), state.bass,
                enabled = headphonesEnabled) {
                controller.setBassEnhancerEnabled(it)
                refresh()
            }
        }
    }

    Group {
        ClickItem(stringResource(R.string.dolby_reset_profile),
            profileName?.let { stringResource(R.string.dolby_reset_profile_summary, it) },
            enabled, onClick = {
                controller.resetProfileSpecificSettings()
                refresh()
                Toast.makeText(context,
                    context.getString(R.string.dolby_reset_profile_toast, profileName ?: ""),
                    Toast.LENGTH_SHORT).show()
            }) {
            Icon(Icons.Filled.Refresh, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The switch of the whole effect, as the main switch of a system page. */
@Composable
private fun MainSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.snowDrift(corner = 40.dp).fillMaxWidth().clip(CircleShape)
            .background(if (checked) colors.primaryContainer else colors.surfaceBright)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 68.dp)
            .padding(start = 24.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.dolby_enable), Modifier.weight(1f),
            style = partsText(19, 500),
            color = if (checked) colors.onPrimaryContainer else colors.onSurface)
        PartsSwitch(checked)
    }
}

/** The graphic equalizer as a curve around 0 dB; a tap opens it. */
@Composable
private fun EqualizerCell(preset: String, gains: List<Int>, enabled: Boolean, onClick: () -> Unit) {
    val color = accentText()
    val grid = MaterialTheme.colorScheme.outlineVariant
    Cell(action = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)) {
        Row(Modifier.alpha(if (enabled) 1f else 0.38f),
            verticalAlignment = Alignment.CenterVertically) {
            TitleText(stringResource(R.string.dolby_preset), Modifier.weight(1f))
            DetailText(preset)
        }
        Canvas(Modifier.padding(top = 12.dp).fillMaxWidth().height(116.dp)
            .alpha(if (enabled) 1f else 0.38f)) {
            if (gains.size < 2) return@Canvas
            val inset = 6.dp.toPx()
            val span = maxOf(70, gains.maxOf { abs(it) }).toFloat()
            val mid = size.height / 2
            val step = (size.width - 2 * inset) / (gains.size - 1)
            val points = gains.mapIndexed { i, g ->
                Offset(inset + i * step, mid - (mid - inset) * g / span)
            }
            for (p in points) {
                drawLine(grid, Offset(p.x, 0f), Offset(p.x, size.height), 1.dp.toPx())
            }
            drawLine(grid, Offset(0f, mid), Offset(size.width, mid), 2.dp.toPx())
            val line = Path()
            line.moveTo(points[0].x, points[0].y)
            for (i in 1 until points.size) {
                val a = points[i - 1]
                val b = points[i]
                line.cubicTo((a.x + b.x) / 2, a.y, (a.x + b.x) / 2, b.y, b.x, b.y)
            }
            val area = Path()
            area.addPath(line)
            area.lineTo(points.last().x, mid)
            area.lineTo(points[0].x, mid)
            area.close()
            drawPath(area, color.copy(alpha = 0.2f))
            drawPath(line, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            for (p in points) drawCircle(color, 4.5.dp.toPx(), p)
        }
        Row(Modifier.padding(top = 6.dp).alpha(if (enabled) 1f else 0.38f)) {
            DetailText(stringResource(R.string.eq_bass), Modifier.weight(1f), size = 13)
            DetailText(stringResource(R.string.eq_treble), size = 13)
        }
    }
}

/** The curve of the graphic equalizer in small. */
@Composable
private fun GainBars(gains: List<Int>, enabled: Boolean) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(width = 150.dp, height = 36.dp).alpha(if (enabled) 1f else 0.38f)) {
        if (gains.isEmpty()) return@Canvas
        val low = minOf(-60, gains.min())
        val span = (maxOf(60, gains.max()) - low).toFloat()
        val step = size.width / gains.size
        val least = 4.dp.toPx()
        gains.forEachIndexed { i, gain ->
            val h = least + (size.height - least) * (gain - low) / span
            drawRoundRect(color, Offset(i * step, size.height - h), Size(step * 0.6f, h),
                CornerRadius(step * 0.3f))
        }
    }
}

/** In the order of dolby_profile_entries. */
private val PROFILE_ICONS = listOf(R.drawable.ic_profile_dynamic, R.drawable.ic_profile_movie,
    R.drawable.ic_profile_music)

private class Option(val id: Int, val name: String)

private fun options(context: Context, entries: Int, values: Int): List<Option> {
    val names = context.resources.getStringArray(entries)
    val ids = context.resources.getStringArray(values)
    return names.indices.map { Option(ids[it].toInt(), names[it]) }
}

@Composable
private fun Choice(
    title: String,
    options: List<Option>,
    selected: Int,
    enabled: Boolean,
    icons: List<Int>? = null,
    onSelect: (Int) -> Unit,
) {
    PickItem(title, options.map { it.name }, options.indexOfFirst { it.id == selected },
        enabled, icons = icons) { onSelect(options[it].id) }
}

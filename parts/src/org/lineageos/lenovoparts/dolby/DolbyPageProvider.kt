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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.IntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spa.framework.common.SpaEnvironmentFactory
import com.android.settingslib.spa.widget.preference.ListPreference
import com.android.settingslib.spa.widget.preference.ListPreferenceModel
import com.android.settingslib.spa.widget.preference.ListPreferenceOption
import com.android.settingslib.spa.widget.preference.MainSwitchPreference
import com.android.settingslib.spa.widget.preference.Preference
import com.android.settingslib.spa.widget.preference.PreferenceModel
import com.android.settingslib.spa.widget.preference.SwitchPreference
import com.android.settingslib.spa.widget.preference.SwitchPreferenceModel
import com.android.settingslib.spa.widget.ui.Category
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.dolby.geq.EqualizerActivity
import org.lineageos.lenovoparts.ui.PartsScaffold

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
    val profile: Int,
    val preset: String,
    val ieq: Int,
    val spkVirt: Boolean,
    val hpVirt: Boolean,
    val stereo: Int,
    val dialogue: Int,
    val bass: Boolean,
    val volume: Boolean,
)

private fun read(c: DolbyController) = DolbyState(
    on = c.dsOn,
    profile = c.profile,
    preset = c.getPresetName(),
    ieq = c.getIeqPreset(),
    spkVirt = c.getSpeakerVirtEnabled(),
    hpVirt = c.getHeadphoneVirtEnabled(),
    stereo = c.getStereoWideningAmount(),
    dialogue = c.getDialogueEnhancerAmount(),
    bass = c.getBassEnhancerEnabled(),
    volume = c.getVolumeLevelerEnabled(),
)

@Composable
private fun DolbySettings() {
    val context = LocalContext.current
    val controller = remember { DolbyController.getInstance(context) }
    var state by remember { mutableStateOf(read(controller)) }
    val refresh = { state = read(controller) }

    // Headphone-only options follow the current media output.
    val audio = remember { context.getSystemService(AudioManager::class.java)!! }
    var onSpeaker by remember { mutableStateOf(isOnSpeaker(audio)) }
    DisposableEffect(audio) {
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<AudioDeviceInfo>) {
                onSpeaker = isOnSpeaker(audio)
            }
            override fun onAudioDevicesRemoved(removed: Array<AudioDeviceInfo>) {
                onSpeaker = isOnSpeaker(audio)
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

    MainSwitchPreference(object : SwitchPreferenceModel {
        override val title = context.getString(R.string.dolby_enable)
        override val checked = { state.on }
        override val onCheckedChange: (Boolean) -> Unit = {
            controller.dsOn = it
            refresh()
        }
    })

    val profiles = remember { options(context, R.array.dolby_profile_entries, R.array.dolby_profile_values) }
    Choice(context.getString(R.string.dolby_profile_title), profiles, state.profile,
        enabled = state.on) {
        controller.selectProfile(it)
        refresh()
    }

    // An unknown profile (set by something else) has no settings to show.
    val enabled = state.on && profiles.any { it.id == state.profile }
    val headphones = enabled && !onSpeaker
    val connect = context.getString(R.string.dolby_connect_headphones)

    Spacer(Modifier.height(8.dp))
    Category(stringResource(R.string.dolby_category_settings)) {
        Preference(object : PreferenceModel {
            override val title = context.getString(R.string.dolby_preset)
            override val summary = { state.preset }
            override val enabled = { enabled }
            override val onClick = {
                context.startActivity(Intent(context, EqualizerActivity::class.java))
            }
        })
        Choice(context.getString(R.string.dolby_ieq),
            options(context, R.array.dolby_ieq_entries, R.array.dolby_ieq_values),
            state.ieq, enabled) {
            controller.setIeqPreset(it)
            refresh()
        }
        Toggle(context.getString(R.string.dolby_spk_virtualizer), null, state.spkVirt, enabled) {
            controller.setSpeakerVirtEnabled(it)
            refresh()
        }
        Toggle(context.getString(R.string.dolby_hp_virtualizer), connect.takeIf { !headphones && enabled },
            state.hpVirt, headphones) {
            controller.setHeadphoneVirtEnabled(it)
            refresh()
        }
        Choice(context.getString(R.string.dolby_stereo_widening),
            options(context, R.array.dolby_stereo_entries, R.array.dolby_stereo_values),
            state.stereo, headphones && state.hpVirt) {
            controller.setStereoWideningAmount(it)
            refresh()
        }
        Choice(context.getString(R.string.dolby_dialogue_enhancer),
            options(context, R.array.dolby_dialogue_entries, R.array.dolby_dialogue_values),
            state.dialogue, enabled) {
            controller.setDialogueEnhancerAmount(it)
            refresh()
        }
        Toggle(context.getString(R.string.dolby_bass_enhancer), connect.takeIf { !headphones && enabled },
            state.bass, headphones) {
            controller.setBassEnhancerEnabled(it)
            refresh()
        }
        Toggle(context.getString(R.string.dolby_volume_leveler), null, state.volume, enabled) {
            controller.setVolumeLevelerEnabled(it)
            refresh()
        }
        Preference(object : PreferenceModel {
            override val title = context.getString(R.string.dolby_reset_profile)
            override val enabled = { enabled }
            override val onClick = {
                controller.resetProfileSpecificSettings()
                refresh()
                val name = profiles.firstOrNull { it.id == state.profile }?.text ?: ""
                Toast.makeText(context,
                    context.getString(R.string.dolby_reset_profile_toast, name),
                    Toast.LENGTH_SHORT).show()
            }
        })
    }
}

private fun options(context: Context, entries: Int, values: Int): List<ListPreferenceOption> {
    val names = context.resources.getStringArray(entries)
    val ids = context.resources.getStringArray(values)
    return names.indices.map { ListPreferenceOption(ids[it].toInt(), names[it]) }
}

/** A list in a dialog; the summary shows the chosen entry. */
@Composable
private fun Choice(
    title: String,
    options: List<ListPreferenceOption>,
    selected: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
) {
    val id = remember { mutableIntStateOf(0) }
    id.intValue = selected
    ListPreference(object : ListPreferenceModel {
        override val title = title
        override val enabled = { enabled }
        override val options = options
        override val selectedId: IntState = id
        override val onIdSelected: (Int) -> Unit = onSelect
    })
}

@Composable
private fun Toggle(
    title: String,
    summary: String?,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    SwitchPreference(object : SwitchPreferenceModel {
        override val title = title
        override val summary = { summary ?: "" }
        override val checked = { checked }
        override val changeable = { enabled }
        override val onCheckedChange: (Boolean) -> Unit = onChange
    })
}

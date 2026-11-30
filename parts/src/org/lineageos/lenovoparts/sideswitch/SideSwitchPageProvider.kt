/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.sideswitch

import android.content.Context
import android.os.Bundle
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spa.framework.common.SpaEnvironmentFactory
import com.android.settingslib.spa.widget.preference.ListPreferenceModel
import com.android.settingslib.spa.widget.preference.ListPreferenceOption
import com.android.settingslib.spa.widget.preference.RadioPreferences
import com.android.settingslib.spa.widget.preference.SwitchPreference
import com.android.settingslib.spa.widget.preference.SwitchPreferenceModel
import com.android.settingslib.spa.widget.ui.Category
import com.android.settingslib.spa.widget.ui.Footer
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.perf.PerfProfile
import org.lineageos.lenovoparts.ui.PartsScaffold
import org.lineageos.lenovoparts.ui.rememberSystemSettings

private class Action(val id: String, val title: Int, val summary: Int)

private val ACTIONS = listOf(
    Action(SideSwitch.ACTION_NONE, R.string.side_switch_none, R.string.side_switch_none_summary),
    Action(SideSwitch.ACTION_RINGER, R.string.side_switch_ringer,
        R.string.side_switch_ringer_summary),
    Action(SideSwitch.ACTION_DND, R.string.side_switch_dnd, R.string.side_switch_dnd_summary),
    Action(SideSwitch.ACTION_PERF, R.string.side_switch_perf, R.string.side_switch_perf_summary),
    Action(SideSwitch.ACTION_GAME, R.string.side_switch_game, R.string.side_switch_game_summary),
    Action(SideSwitch.ACTION_MIC, R.string.side_switch_mic, R.string.side_switch_mic_summary),
    Action(SideSwitch.ACTION_ROTATION_LOCK, R.string.side_switch_rotation_lock,
        R.string.side_switch_rotation_lock_summary),
)

private val GAME_PARTS = listOf(
    SideSwitchActions.GAME_PERF to R.string.side_switch_game_perf,
    SideSwitchActions.GAME_DND to R.string.side_switch_game_dnd,
    SideSwitchActions.GAME_120HZ to R.string.side_switch_game_120hz,
    SideSwitchActions.GAME_OVERLAY to R.string.side_switch_game_overlay,
    SideSwitchActions.GAME_BYPASS to R.string.side_switch_game_bypass,
)

private data class SwitchState(
    val action: String,
    val vibrate: Boolean,
    val perf: String,
    val game: Int,
)

object SideSwitchPageProvider : SettingsPageProvider {
    override val name = "SideSwitch"

    override fun getTitle(arguments: Bundle?): String =
        SpaEnvironmentFactory.instance.appContext.getString(R.string.side_switch_title)

    @Composable
    override fun Page(arguments: Bundle?) {
        val context = LocalContext.current
        val state by rememberSystemSettings(SideSwitch.SETTING,
            SideSwitch.SETTING_RINGER_VIBRATE, SideSwitch.SETTING_PERF,
            SideSwitch.SETTING_GAME) {
            val cr = it.contentResolver
            SwitchState(SideSwitch.getAction(cr), SideSwitch.ringerVibrate(cr),
                SideSwitch.perfProfile(cr), SideSwitch.gameParts(cr))
        }
        val selected = remember { mutableIntStateOf(0) }
        selected.intValue = ACTIONS.indexOfFirst { it.id == state.action }.coerceAtLeast(0)

        PartsScaffold(stringResource(R.string.side_switch_title)) {
            Footer(stringResource(R.string.side_switch_hint))

            RadioPreferences(object : ListPreferenceModel {
                override val title = context.getString(R.string.side_switch_action_title)
                override val options = ACTIONS.mapIndexed { i, action ->
                    ListPreferenceOption(id = i, text = context.getString(action.title),
                        summary = context.getString(action.summary))
                }
                override val selectedId: IntState = selected
                override val onIdSelected: (Int) -> Unit = {
                    SideSwitch.setAction(context.contentResolver, ACTIONS[it].id)
                }
            })

            // The options of the chosen action unfold under the list.
            Options(state.action == SideSwitch.ACTION_RINGER) { RingerOptions(context, state) }
            Options(state.action == SideSwitch.ACTION_PERF) { PerfOptions(context, state) }
            Options(state.action == SideSwitch.ACTION_GAME) { GameOptions(context, state) }
        }
    }
}

@Composable
private fun Options(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
    ) {
        Column { content() }
    }
}

@Composable
private fun RingerOptions(context: Context, state: SwitchState) {
    Spacer(Modifier.height(8.dp))
    Category {
        SwitchPreference(object : SwitchPreferenceModel {
            override val title = context.getString(R.string.side_switch_ringer_vibrate)
            override val summary = {
                context.getString(R.string.side_switch_ringer_vibrate_summary)
            }
            override val checked = { state.vibrate }
            override val onCheckedChange: (Boolean) -> Unit = {
                Settings.System.putInt(context.contentResolver,
                    SideSwitch.SETTING_RINGER_VIBRATE, if (it) 1 else 0)
            }
        })
    }
}

@Composable
private fun PerfOptions(context: Context, state: SwitchState) {
    val profiles = listOf(
        PerfProfile.PERFORMANCE to R.string.perf_profile_performance,
        PerfProfile.POWERSAVE to R.string.perf_profile_powersave,
    )
    val selected = remember { mutableIntStateOf(0) }
    selected.intValue = profiles.indexOfFirst { it.first == state.perf }.coerceAtLeast(0)
    RadioPreferences(object : ListPreferenceModel {
        override val title = context.getString(R.string.side_switch_perf_title)
        override val options = profiles.mapIndexed { i, (_, label) ->
            ListPreferenceOption(id = i, text = context.getString(label))
        }
        override val selectedId: IntState = selected
        override val onIdSelected: (Int) -> Unit = {
            Settings.System.putString(context.contentResolver, SideSwitch.SETTING_PERF,
                profiles[it].first)
        }
    })
}

@Composable
private fun GameOptions(context: Context, state: SwitchState) {
    Spacer(Modifier.height(8.dp))
    Category(stringResource(R.string.side_switch_game_title)) {
        for ((bit, label) in GAME_PARTS) {
            SwitchPreference(object : SwitchPreferenceModel {
                override val title = context.getString(label)
                override val checked = { state.game and bit != 0 }
                override val onCheckedChange: (Boolean) -> Unit = {
                    val parts = if (it) state.game or bit else state.game and bit.inv()
                    Settings.System.putInt(context.contentResolver, SideSwitch.SETTING_GAME, parts)
                }
            })
        }
    }
}

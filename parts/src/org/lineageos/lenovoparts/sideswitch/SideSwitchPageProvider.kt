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
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spa.framework.common.SpaEnvironmentFactory
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.perf.PerfProfile
import org.lineageos.lenovoparts.ui.Group
import org.lineageos.lenovoparts.ui.Hint
import org.lineageos.lenovoparts.ui.PartsScaffold
import org.lineageos.lenovoparts.ui.PickItem
import org.lineageos.lenovoparts.ui.RadioItem
import org.lineageos.lenovoparts.ui.SwitchItem
import org.lineageos.lenovoparts.ui.rememberSystemSettings

private class Action(val id: String, val title: Int, val summary: Int, val icon: Int)

private val ACTIONS = listOf(
    Action(SideSwitch.ACTION_NONE, R.string.side_switch_none, R.string.side_switch_none_summary,
        R.drawable.ic_action_none),
    Action(SideSwitch.ACTION_RINGER, R.string.side_switch_ringer,
        R.string.side_switch_ringer_summary, R.drawable.ic_action_silent),
    Action(SideSwitch.ACTION_DND, R.string.side_switch_dnd, R.string.side_switch_dnd_summary,
        R.drawable.ic_action_dnd),
    Action(SideSwitch.ACTION_PERF, R.string.side_switch_perf, R.string.side_switch_perf_summary,
        R.drawable.ic_perf_profile_high),
    Action(SideSwitch.ACTION_GAME, R.string.side_switch_game, R.string.side_switch_game_summary,
        R.drawable.ic_action_game),
    Action(SideSwitch.ACTION_MIC, R.string.side_switch_mic, R.string.side_switch_mic_summary,
        R.drawable.ic_action_mic_off),
    Action(SideSwitch.ACTION_ROTATION_LOCK, R.string.side_switch_rotation_lock,
        R.string.side_switch_rotation_lock_summary, R.drawable.ic_action_rotation_lock),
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
        PartsScaffold(stringResource(R.string.side_switch_title)) {
            Column {
                Group(stringResource(R.string.side_switch_action_title)) {
                    for (action in ACTIONS) {
                        RadioItem(
                            title = stringResource(action.title),
                            summary = stringResource(action.summary),
                            selected = action.id == state.action,
                            icon = action.icon,
                        ) { SideSwitch.setAction(context.contentResolver, action.id) }
                    }
                }
                // The options of the chosen action unfold under the list.
                Options(state.action == SideSwitch.ACTION_RINGER) { RingerOptions(context, state) }
                Options(state.action == SideSwitch.ACTION_PERF) { PerfOptions(context, state) }
                Options(state.action == SideSwitch.ACTION_GAME) { GameOptions(context, state) }
            }
            Hint(stringResource(R.string.side_switch_hint))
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
        Column(Modifier.padding(top = 12.dp)) { content() }
    }
}

@Composable
private fun RingerOptions(context: Context, state: SwitchState) {
    Group {
        SwitchItem(
            title = stringResource(R.string.side_switch_ringer_vibrate),
            summary = stringResource(R.string.side_switch_ringer_vibrate_summary),
            checked = state.vibrate,
        ) {
            Settings.System.putInt(context.contentResolver,
                SideSwitch.SETTING_RINGER_VIBRATE, if (it) 1 else 0)
        }
    }
}

@Composable
private fun PerfOptions(context: Context, state: SwitchState) {
    val profiles = listOf(
        PerfProfile.PERFORMANCE to R.string.perf_profile_performance,
        PerfProfile.POWERSAVE to R.string.perf_profile_powersave,
    )
    Group {
        PickItem(
            title = stringResource(R.string.side_switch_perf_title),
            labels = profiles.map { stringResource(it.second) },
            selected = profiles.indexOfFirst { it.first == state.perf }.coerceAtLeast(0),
        ) {
            Settings.System.putString(context.contentResolver, SideSwitch.SETTING_PERF,
                profiles[it].first)
        }
    }
}

@Composable
private fun GameOptions(context: Context, state: SwitchState) {
    Group(stringResource(R.string.side_switch_game_title)) {
        for ((bit, label) in GAME_PARTS) {
            SwitchItem(stringResource(label), checked = state.game and bit != 0) {
                val parts = if (it) state.game or bit else state.game and bit.inv()
                Settings.System.putInt(context.contentResolver, SideSwitch.SETTING_GAME, parts)
            }
        }
    }
}

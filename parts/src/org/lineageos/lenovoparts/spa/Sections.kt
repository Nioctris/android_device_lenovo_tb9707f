/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.spa

import com.android.settingslib.spa.framework.common.SettingsPageProvider
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.about.AboutPageProvider
import org.lineageos.lenovoparts.audio.BluetoothAudioPageProvider
import org.lineageos.lenovoparts.charging.PowerPageProvider
import org.lineageos.lenovoparts.display.DisplayPageProvider
import org.lineageos.lenovoparts.dolby.DolbyPageProvider
import org.lineageos.lenovoparts.overlay.OverlayPageProvider
import org.lineageos.lenovoparts.perf.PerformancePageProvider
import org.lineageos.lenovoparts.sideswitch.SideSwitchPageProvider

/** A top-level section: its entry in the list and its page. */
class Section(
    val title: Int,
    val summary: Int,
    val icon: Int,
    val provider: SettingsPageProvider,
    /** One line for the narrow section column of the two-pane layout. */
    val short: Int = summary,
)

object Sections {
    val all = listOf(
        Section(R.string.charging_title, R.string.charging_summary,
            R.drawable.ic_bypass_charging, PowerPageProvider,
            R.string.charging_short),
        Section(R.string.perf_profile_title, R.string.perf_profile_menu_summary,
            R.drawable.ic_perf_profile_mid, PerformancePageProvider,
            R.string.perf_short),
        Section(R.string.display_title, R.string.display_summary,
            R.drawable.ic_display, DisplayPageProvider,
            R.string.display_short),
        Section(R.string.overlay_title, R.string.overlay_menu_summary,
            R.drawable.ic_overlay, OverlayPageProvider,
            R.string.overlay_short),
        Section(R.string.dolby_title, R.string.dolby_menu_summary,
            R.drawable.ic_dolby, DolbyPageProvider,
            R.string.dolby_short),
        Section(R.string.bt_audio_title, R.string.bt_audio_summary,
            R.drawable.ic_bluetooth_audio, BluetoothAudioPageProvider,
            R.string.bt_audio_short),
        Section(R.string.side_switch_title, R.string.side_switch_menu_summary,
            R.drawable.ic_side_switch, SideSwitchPageProvider,
            R.string.side_switch_short),
        Section(R.string.about_title, R.string.about_summary,
            R.drawable.ic_about, AboutPageProvider,
            R.string.about_short),
    )
}

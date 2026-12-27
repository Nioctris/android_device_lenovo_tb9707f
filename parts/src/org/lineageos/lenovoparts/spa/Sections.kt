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
    /** One short word for the narrow section rail. */
    val tab: Int,
    val icon: Int,
    val provider: SettingsPageProvider,
)

object Sections {
    val all = listOf(
        Section(R.string.charging_title, R.string.charging_short, R.string.charging_tab,
            R.drawable.ic_bypass_charging, PowerPageProvider),
        Section(R.string.perf_profile_title, R.string.perf_short, R.string.perf_tab,
            R.drawable.ic_perf_profile_mid, PerformancePageProvider),
        Section(R.string.display_title, R.string.display_short, R.string.display_tab,
            R.drawable.ic_display, DisplayPageProvider),
        Section(R.string.overlay_title, R.string.overlay_short, R.string.overlay_tab,
            R.drawable.ic_overlay, OverlayPageProvider),
        Section(R.string.dolby_title, R.string.dolby_short, R.string.dolby_tab,
            R.drawable.ic_dolby, DolbyPageProvider),
        Section(R.string.bt_audio_title, R.string.bt_audio_short, R.string.bt_audio_tab,
            R.drawable.ic_bluetooth_audio, BluetoothAudioPageProvider),
        Section(R.string.side_switch_title, R.string.side_switch_short, R.string.side_switch_tab,
            R.drawable.ic_side_switch, SideSwitchPageProvider),
        Section(R.string.about_title, R.string.about_short, R.string.about_tab,
            R.drawable.ic_about, AboutPageProvider),
    )
}

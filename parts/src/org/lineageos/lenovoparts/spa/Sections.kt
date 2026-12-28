/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.spa

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.about.AboutPageProvider
import org.lineageos.lenovoparts.audio.BluetoothAudioPageProvider
import org.lineageos.lenovoparts.charging.PowerPageProvider
import org.lineageos.lenovoparts.display.DisplayPageProvider
import org.lineageos.lenovoparts.dolby.DolbyPageProvider
import org.lineageos.lenovoparts.overlay.OverlayPageProvider
import org.lineageos.lenovoparts.perf.PerformancePageProvider
import org.lineageos.lenovoparts.perf.Speedometer
import org.lineageos.lenovoparts.sideswitch.SideSwitchPageProvider
import org.lineageos.lenovoparts.ui.WavyShape

/** A top-level section: its entry in the list and its page. */
class Section(
    val title: Int,
    val summary: Int,
    /** One short word for the narrow section rail. */
    val tab: Int,
    val icon: Int,
    /** Color and shape of the badge around the icon. */
    val color: Int,
    val shape: Shape,
    val provider: SettingsPageProvider,
    /** The page shows the power draw or the load, which an animation would raise. */
    val measures: Boolean = false,
    /** Draws the icon where it shows a state. */
    val liveIcon: (@Composable (Modifier, Color) -> Unit)? = null,
)

object Sections {
    val all = listOf(
        Section(R.string.charging_title, R.string.charging_short, R.string.charging_tab,
            R.drawable.ic_bypass_charging, R.color.section_charging, WavyShape(1, 0f),
            PowerPageProvider, measures = true),
        Section(R.string.perf_profile_title, R.string.perf_short, R.string.perf_tab,
            R.drawable.ic_perf_profile_mid, R.color.section_perf, WavyShape(8, 0.09f),
            PerformancePageProvider, measures = true,
            liveIcon = { modifier, color -> Speedometer(modifier, color) }),
        Section(R.string.display_title, R.string.display_short, R.string.display_tab,
            R.drawable.ic_display, R.color.section_display, WavyShape(4, 0.13f),
            DisplayPageProvider),
        Section(R.string.overlay_title, R.string.overlay_short, R.string.overlay_tab,
            R.drawable.ic_overlay, R.color.section_overlay, WavyShape(6, 0.08f),
            OverlayPageProvider),
        Section(R.string.dolby_title, R.string.dolby_short, R.string.dolby_tab,
            R.drawable.ic_dolby, R.color.section_dolby, WavyShape(12, 0.06f),
            DolbyPageProvider),
        Section(R.string.bt_audio_title, R.string.bt_audio_short, R.string.bt_audio_tab,
            R.drawable.ic_bluetooth_audio, R.color.section_bt_audio, WavyShape(5, 0.09f),
            BluetoothAudioPageProvider),
        Section(R.string.side_switch_title, R.string.side_switch_short, R.string.side_switch_tab,
            R.drawable.ic_side_switch, R.color.section_side_switch, WavyShape(9, 0.07f),
            SideSwitchPageProvider),
        Section(R.string.about_title, R.string.about_short, R.string.about_tab,
            R.drawable.ic_about, R.color.section_about, WavyShape(7, 0.08f),
            AboutPageProvider),
    )
}

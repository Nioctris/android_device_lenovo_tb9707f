/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.display

import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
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
import com.android.settingslib.spa.widget.ui.Footer
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.ui.PartsScaffold
import org.lineageos.lenovoparts.ui.rememberSystemSettings

/** Refresh rate, screen color and test images. */
object DisplayPageProvider : SettingsPageProvider {
    override val name = "Display"

    override fun getTitle(arguments: Bundle?): String =
        SpaEnvironmentFactory.instance.appContext.getString(R.string.display_title)

    @Composable
    override fun Page(arguments: Bundle?) {
        PartsScaffold(stringResource(R.string.display_title)) {
            RefreshRateSettings()
            CoverSettings()
            Spacer(Modifier.height(8.dp))
            // Indented like the titles a Category draws itself.
            Box(Modifier.padding(horizontal = SettingsSpace.small1)) {
                CategoryTitle(stringResource(R.string.color_title))
            }
            ColorSettings()
        }
    }
}

@Composable
private fun RefreshRateSettings() {
    val context = LocalContext.current
    val rate by rememberSystemSettings(
        RefreshRate.MIN_SETTING, RefreshRate.PEAK_SETTING) { RefreshRate.read(it) }
    val selected = remember { mutableIntStateOf(0) }
    selected.intValue = if (rate.high) 1 else 0
    var overlay by remember { mutableStateOf(RefreshRateOverlay.isShown()) }

    RadioPreferences(object : ListPreferenceModel {
        override val title = context.getString(R.string.refresh_rate_fixed_title)
        override val options = listOf(
            ListPreferenceOption(0, context.getString(R.string.refresh_rate_60)),
            ListPreferenceOption(1, context.getString(R.string.refresh_rate_120)),
        )
        override val selectedId: IntState = selected
        override val onIdSelected: (Int) -> Unit = {
            rate.copy(high = it == 1).write(context)
        }
    })
    Category {
        SwitchPreference(object : SwitchPreferenceModel {
            override val title = context.getString(R.string.refresh_rate_adaptive_title)
            override val summary = {
                context.getString(if (rate.high) R.string.refresh_rate_adaptive_summary
                    else R.string.refresh_rate_adaptive_disabled)
            }
            override val checked = { rate.adaptive }
            override val changeable = { rate.high }
            override val onCheckedChange: (Boolean) -> Unit = {
                rate.copy(adaptive = it).write(context)
            }
        })
        SwitchPreference(object : SwitchPreferenceModel {
            override val title = context.getString(R.string.refresh_rate_idle_title)
            override val summary = {
                context.getString(if (rate.adaptive) R.string.refresh_rate_idle_summary
                    else R.string.refresh_rate_idle_disabled)
            }
            override val checked = { rate.deepIdle }
            override val changeable = { rate.adaptive }
            override val onCheckedChange: (Boolean) -> Unit = {
                rate.copy(deepIdle = it).write(context)
            }
        })
        SwitchPreference(object : SwitchPreferenceModel {
            override val title = context.getString(R.string.refresh_rate_overlay_title)
            override val summary = { context.getString(R.string.refresh_rate_overlay_summary) }
            override val checked = { overlay }
            override val onCheckedChange: (Boolean) -> Unit = {
                RefreshRateOverlay.set(context, it)
                overlay = RefreshRateOverlay.isShown()
            }
        })
    }
}

@Composable
private fun CoverSettings() {
    val context = LocalContext.current
    var cover by remember { mutableStateOf(SmartCover.isEnabled(context)) }
    Category(stringResource(R.string.smart_cover_category)) {
        SwitchPreference(object : SwitchPreferenceModel {
            override val title = context.getString(R.string.smart_cover_title)
            override val summary = { context.getString(R.string.smart_cover_summary) }
            override val checked = { cover }
            override val onCheckedChange: (Boolean) -> Unit = {
                SmartCover.setEnabled(context, it)
                cover = SmartCover.isEnabled(context)
            }
        })
    }
}

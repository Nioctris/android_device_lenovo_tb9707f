/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.display

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spa.framework.common.SpaEnvironmentFactory
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.ui.Group
import org.lineageos.lenovoparts.ui.PartsScaffold
import org.lineageos.lenovoparts.ui.PickItem
import org.lineageos.lenovoparts.ui.SwitchItem
import org.lineageos.lenovoparts.ui.rememberSystemSettings

/** Refresh rate, screen color and test images. */
object DisplayPageProvider : SettingsPageProvider {
    override val name = "Display"

    override fun getTitle(arguments: Bundle?): String =
        SpaEnvironmentFactory.instance.appContext.getString(R.string.display_title)

    @Composable
    override fun Page(arguments: Bundle?) {
        PartsScaffold(stringResource(R.string.display_title)) {
            Group {
                RefreshRateSettings()
                CoverSettings()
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
    var overlay by remember { mutableStateOf(RefreshRateOverlay.isShown()) }

    PickItem(
        title = stringResource(R.string.refresh_rate_fixed_title),
        labels = listOf(stringResource(R.string.refresh_rate_60),
            stringResource(R.string.refresh_rate_120)),
        selected = if (rate.high) 1 else 0,
    ) { rate.copy(high = it == 1).write(context) }
    SwitchItem(
        title = stringResource(R.string.refresh_rate_adaptive_title),
        summary = stringResource(if (rate.high) R.string.refresh_rate_adaptive_summary
            else R.string.refresh_rate_adaptive_disabled),
        checked = rate.adaptive,
        enabled = rate.high,
    ) { rate.copy(adaptive = it).write(context) }
    SwitchItem(
        title = stringResource(R.string.refresh_rate_idle_title),
        summary = stringResource(if (rate.adaptive) R.string.refresh_rate_idle_summary
            else R.string.refresh_rate_idle_disabled),
        checked = rate.deepIdle,
        enabled = rate.adaptive,
    ) { rate.copy(deepIdle = it).write(context) }
    SwitchItem(
        title = stringResource(R.string.refresh_rate_overlay_title),
        summary = stringResource(R.string.refresh_rate_overlay_summary),
        checked = overlay,
    ) {
        RefreshRateOverlay.set(context, it)
        overlay = RefreshRateOverlay.isShown()
    }
}

@Composable
private fun CoverSettings() {
    val context = LocalContext.current
    var cover by remember { mutableStateOf(SmartCover.isEnabled(context)) }
    SwitchItem(
        title = stringResource(R.string.smart_cover_title),
        summary = stringResource(R.string.smart_cover_summary),
        checked = cover,
    ) {
        SmartCover.setEnabled(context, it)
        cover = SmartCover.isEnabled(context)
    }
}

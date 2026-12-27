/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.about

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemProperties
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spa.framework.common.SpaEnvironmentFactory
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.ui.AppIcon
import org.lineageos.lenovoparts.ui.Cell
import org.lineageos.lenovoparts.ui.ClickItem
import org.lineageos.lenovoparts.ui.DetailText
import org.lineageos.lenovoparts.ui.Group
import org.lineageos.lenovoparts.ui.PartsScaffold
import org.lineageos.lenovoparts.ui.partsText

private const val REPO = "https://github.com/Nioctris/android_device_lenovo_tb9707f"
private const val AUTHOR = "https://github.com/Nioctris"
private const val XIAOMI_DOLBY = "https://github.com/swiitch-OFF-Lab/hardware_dolby/tree/XiaomiDolby"
private const val LINEAGE = "https://lineageos.org"
private const val SETTINGSLIB =
    "https://android.googlesource.com/platform/frameworks/base/+/main/packages/SettingsLib/Spa"
private const val LICENSE = "https://www.apache.org/licenses/LICENSE-2.0"

object AboutPageProvider : SettingsPageProvider {
    override val name = "About"

    override fun getTitle(arguments: Bundle?): String =
        SpaEnvironmentFactory.instance.appContext.getString(R.string.about_title)

    @Composable
    override fun Page(arguments: Bundle?) {
        PartsScaffold(stringResource(R.string.about_title)) {
            About()
        }
    }
}

private fun open(context: Context, url: String) {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
private fun Link(title: String, summary: String, url: String, icon: Int? = null) {
    val context = LocalContext.current
    ClickItem(title, summary, icon = icon, onClick = { open(context, url) })
}

@Composable
private fun About() {
    val context = LocalContext.current
    val version = remember {
        SystemProperties.get("ro.lineage.version", Build.DISPLAY)
    }

    // The app icon, name and the build it ships with.
    Group {
        Cell(vertical = 18.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                AppIcon(84.dp)
                Column {
                    Text(stringResource(R.string.app_name), style = partsText(24, 500),
                        color = MaterialTheme.colorScheme.onSurface)
                    DetailText(stringResource(R.string.about_device))
                    DetailText(version, size = 13)
                }
            }
        }
    }

    Group {
        Link(stringResource(R.string.about_author), "Nioctris", AUTHOR,
            R.drawable.ic_link_author)
        Link(stringResource(R.string.about_source), stringResource(R.string.about_source_summary),
            REPO, R.drawable.ic_link_source)
        Link(stringResource(R.string.about_issues), stringResource(R.string.about_issues_summary),
            "$REPO/issues", R.drawable.ic_link_issues)
        Link(stringResource(R.string.about_license), "Apache License 2.0", LICENSE,
            R.drawable.ic_link_license)
    }

    Group(stringResource(R.string.about_credits)) {
        Link("LineageOS", stringResource(R.string.about_credit_lineage), LINEAGE)
        Link("Paranoid Android (AOSPA)", stringResource(R.string.about_credit_dolby),
            XIAOMI_DOLBY)
        Link("AOSP SettingsLib", stringResource(R.string.about_credit_spa), SETTINGSLIB)
    }
}

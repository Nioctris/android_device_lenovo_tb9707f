/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.about

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemProperties
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spa.framework.common.SpaEnvironmentFactory
import com.android.settingslib.spa.widget.preference.Preference
import com.android.settingslib.spa.widget.preference.PreferenceModel
import com.android.settingslib.spa.widget.ui.Category
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.ui.PartsScaffold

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
private fun Link(title: String, summary: String, url: String) {
    val context = LocalContext.current
    Preference(object : PreferenceModel {
        override val title = title
        override val summary = { summary }
        override val onClick = { open(context, url) }
    })
}

@Composable
private fun About() {
    val context = LocalContext.current
    val version = remember {
        SystemProperties.get("ro.lineage.version", Build.DISPLAY)
    }

    // The app icon, name and the build it ships with.
    Column(
        Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val icon = remember {
            val drawable = context.packageManager.getApplicationIcon(context.packageName)
            val bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, 256, 256)
            drawable.draw(Canvas(bitmap))
            bitmap.asImageBitmap()
        }
        Image(icon, contentDescription = null,
            modifier = Modifier.size(88.dp).clip(RoundedCornerShape(24.dp)))
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.about_device), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(version, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    Category {
        Link(stringResource(R.string.about_author), "Nioctris", AUTHOR)
        Link(stringResource(R.string.about_source), stringResource(R.string.about_source_summary),
            REPO)
        Link(stringResource(R.string.about_issues), stringResource(R.string.about_issues_summary),
            "$REPO/issues")
        Link(stringResource(R.string.about_license), "Apache License 2.0", LICENSE)
    }

    Spacer(Modifier.height(8.dp))
    Category(stringResource(R.string.about_credits)) {
        Link("LineageOS", stringResource(R.string.about_credit_lineage), LINEAGE)
        Link("Paranoid Android (AOSPA)", stringResource(R.string.about_credit_dolby),
            XIAOMI_DOLBY)
        Link("AOSP SettingsLib", stringResource(R.string.about_credit_spa), SETTINGSLIB)
    }
}

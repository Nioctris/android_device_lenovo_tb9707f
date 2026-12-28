/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.dolby.headphones

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.android.settingslib.spa.framework.compose.LocalNavController
import com.android.settingslib.spa.framework.compose.NavControllerWrapper
import com.android.settingslib.spa.framework.theme.SettingsTheme
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.ui.SectionTheme

/** The correction of each pair of headphones, and the list of models to choose one from. */
class HeadphonesActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val activity = this
        setContent {
            // The key of the headphones that get a model; null on the main page.
            var choosing by rememberSaveable { mutableStateOf<String?>(null) }
            // The headphones on the main page; null for the connected ones.
            var shown by rememberSaveable { mutableStateOf<String?>(null) }
            val nav = object : NavControllerWrapper {
                override fun navigate(route: String, popUpCurrent: Boolean) {}

                override fun navigateBack() {
                    if (choosing != null) choosing = null else activity.finish()
                }
            }
            BackHandler(enabled = choosing != null) { choosing = null }
            SettingsTheme {
                CompositionLocalProvider(LocalNavController provides nav) {
                    SectionTheme(R.color.section_dolby) {
                        val key = choosing
                        if (key == null) {
                            HeadphonesScreen(shown, onShow = { shown = it },
                                onChoose = { choosing = it })
                        } else {
                            ModelScreen(key, onDone = { choosing = null })
                        }
                    }
                }
            }
        }
    }
}

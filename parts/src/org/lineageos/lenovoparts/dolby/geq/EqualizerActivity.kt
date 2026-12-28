/*
 * Copyright (C) 2024 Paranoid Android
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.dolby.geq

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.res.stringResource
import com.android.settingslib.spa.framework.compose.LocalNavController
import com.android.settingslib.spa.framework.compose.NavControllerWrapper
import com.android.settingslib.spa.framework.theme.SettingsTheme
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.dolby.geq.ui.EqualizerScreen
import org.lineageos.lenovoparts.dolby.geq.ui.EqualizerViewModel
import org.lineageos.lenovoparts.dolby.headphones.HeadphonesPages
import org.lineageos.lenovoparts.ui.PartsScaffold
import org.lineageos.lenovoparts.ui.SectionTheme

/** The screens that the Dolby page opens: the equalizer or the headphone correction. */
class EqualizerActivity : ComponentActivity() {

    private val viewModel: EqualizerViewModel by viewModels { EqualizerViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val headphones = intent.getBooleanExtra(EXTRA_HEADPHONES, false)
        if (headphones) setTitle(R.string.hp_title)
        setContent {
            SettingsTheme {
                SectionTheme(R.color.section_dolby) {
                    if (headphones) HeadphonesPages(onClose = ::finish) else Equalizer()
                }
            }
        }
    }

    @Composable
    private fun Equalizer() {
        val activity = this
        val nav = object : NavControllerWrapper {
            override fun navigate(route: String, popUpCurrent: Boolean) {}

            override fun navigateBack() = activity.finish()
        }
        CompositionLocalProvider(LocalNavController provides nav) {
            PartsScaffold(stringResource(R.string.dolby_preset)) {
                EqualizerScreen(viewModel)
            }
        }
    }

    companion object {
        /** True opens the headphone correction in place of the equalizer. */
        const val EXTRA_HEADPHONES = "headphones"
    }
}

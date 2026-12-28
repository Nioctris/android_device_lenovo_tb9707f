/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts

import android.app.Application
import com.android.settingslib.spa.framework.common.SpaEnvironmentFactory
import org.lineageos.lenovoparts.audio.BluetoothRateController
import org.lineageos.lenovoparts.charging.BatteryHealth
import org.lineageos.lenovoparts.display.SmartCover
import org.lineageos.lenovoparts.dolby.DolbyController
import org.lineageos.lenovoparts.overlay.StatsOverlay
import org.lineageos.lenovoparts.spa.PartsSpaEnvironment

class LenovoPartsApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        BatteryHealth.start(this)
        SpaEnvironmentFactory.reset(PartsSpaEnvironment(this))
        Monitor.start(this)
        StatsOverlay.restore(this)
        SmartCover.start(this)
        DolbyController.onProcessStarted(this)
        BluetoothRateController.start(this)
    }
}

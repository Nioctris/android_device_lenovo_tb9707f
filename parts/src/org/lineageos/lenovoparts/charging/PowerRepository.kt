/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.charging

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import org.lineageos.lenovoparts.Monitor
import org.lineageos.lenovoparts.ui.Samples
import org.lineageos.lenovoparts.ui.rememberReadings

/** Battery and charger readings with the charging settings. */
class PowerState(
    val stats: PowerStats,
    val bypass: Boolean,
    val fast: Boolean,
    val highAllowed: Boolean,
    val watts: Int,
    val history: Samples,
    val now: Long,
)

object PowerRepository {
    /** Follows the [Monitor] readings while the page is seen. */
    @Composable
    fun state(context: Context): State<PowerState?> {
        val cr = context.applicationContext.contentResolver
        return rememberReadings { r ->
            PowerState(
                stats = r.power,
                bypass = BypassCharging.isEnabled(cr),
                fast = ChargingPower.isFastEnabled(cr),
                highAllowed = ChargingPower.isHighAllowed(cr),
                watts = ChargingPower.getWatts(cr),
                history = Monitor.power.snapshot(r.time - Monitor.WINDOW_MS - 2000),
                now = r.time,
            )
        }
    }
}

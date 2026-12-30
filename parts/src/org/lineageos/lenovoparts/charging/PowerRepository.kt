/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.charging

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import kotlin.math.roundToInt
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
    /** The last ten minutes, and means over the last hours. */
    val history: Samples,
    val longHistory: Samples,
    val minutesLeft: Int?,
    val apps: List<AppUse>,
    val now: Long,
)

/** An app in the list, rounded so that it changes only when its texts do. */
data class AppUse(
    val packageName: String,
    val minutes: Int,
    val tenthWatts: Int,
    val minutesLeft: Int?,
)

object PowerRepository {
    private const val APPS = 10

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
                longHistory = Monitor.powerLong.snapshot(
                    r.time - Monitor.LONG_WINDOW_MS - 2 * Monitor.LONG_PERIOD_MS),
                minutesLeft = BatteryLife.minutesLeft(context, r.power, r.time),
                apps = AppPower.totals().take(APPS).map {
                    AppUse(it.packageName, (it.ms / 60_000).toInt(), (it.watts * 10).roundToInt(),
                        BatteryLife.minutes(context, r.power, it.watts))
                },
                now = r.time,
            )
        }
    }
}

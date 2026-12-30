/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.charging

import android.content.Context
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import kotlin.math.roundToInt
import org.lineageos.lenovoparts.Monitor
import org.lineageos.lenovoparts.ui.Samples

/** How long the battery lasts at a measured draw. */
object BatteryLife {
    /** Mean voltage over a discharge, to turn the charge into energy. */
    private const val MEAN_VOLTS = 3.85
    /** Less of a discharge than this says nothing about the time left. */
    private const val MIN_DISCHARGE_MS = 60_000L

    /**
     * Minutes left at the mean draw of the last ten minutes, or since the charger was
     * taken off; null while charging and while it is too early to tell.
     */
    fun minutesLeft(context: Context, s: PowerStats, now: Long): Int? {
        if (s.status != "Discharging" || s.usbPresent) return null
        val draw = draw(Monitor.power.snapshot(now - Monitor.WINDOW_MS)) ?: return null
        return minutes(context, s, draw)
    }

    /** Minutes the present charge lasts at [draw] watts; the estimate is not good to a minute. */
    fun minutes(context: Context, s: PowerStats, draw: Double): Int? {
        // The design capacity until a full charge has measured the real one.
        val fullUah = BatteryHealth.getFullUah(context).takeIf { it > 0 } ?: s.chargeDesignUah
        if (!(draw > 0) || fullUah <= 0 || s.capacity < 0) return null
        val hours = fullUah / 1e6 * MEAN_VOLTS * s.capacity / 100 / draw
        return (hours * 12).roundToInt() * 5
    }

    private fun draw(history: Samples): Double? {
        val start = history.values.indexOfLast { it > 0 } + 1
        if (start >= history.size ||
                history.times.last() - history.times[start] < MIN_DISCHARGE_MS) return null
        var sum = 0.0
        for (i in start until history.size) sum -= history.values[i]
        return sum / (history.size - start)
    }

    /** "5 hr 20 min" in the language of the user. */
    fun text(context: Context, minutes: Int): String {
        val parts = listOfNotNull(
            Measure(minutes / 60, MeasureUnit.HOUR).takeIf { minutes >= 60 },
            Measure(minutes % 60, MeasureUnit.MINUTE).takeIf { minutes < 60 || minutes % 60 > 0 })
        return MeasureFormat.getInstance(context.resources.configuration.locales[0],
            MeasureFormat.FormatWidth.SHORT).formatMeasures(*parts.toTypedArray())
    }
}

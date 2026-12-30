/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.lineageos.lenovoparts.charging.AppPower
import org.lineageos.lenovoparts.charging.PowerStats
import org.lineageos.lenovoparts.perf.PerfStats
import org.lineageos.lenovoparts.ui.Series

/**
 * Samples power and load twice a second for the whole life of the app
 * process, so the charts already hold the last minutes when a page opens.
 * It takes no wake lock: while the device sleeps the loop sleeps too, and
 * the charts show the gap.
 */
object Monitor {
    const val PERIOD_MS = 500L
    const val WINDOW_MS = 10 * 60 * 1000L
    /** The long history of the battery power: a mean for every [LONG_PERIOD_MS]. */
    const val LONG_PERIOD_MS = 10_000L
    const val LONG_WINDOW_MS = 6 * 60 * 60 * 1000L
    /** A shorter time between two samples gives no useful CPU load. */
    private const val MIN_PERIOD_MS = 100L
    private const val CAPACITY = (WINDOW_MS / PERIOD_MS).toInt() + 16

    class Reading(
        val time: Long,
        val power: PowerStats,
        val perf: PerfStats,
        /** Whole-CPU load in percent, weighted by the cores per cluster; -1 if unknown. */
        val cpuLoad: Float,
        val ramLoad: Float,
    )

    val power = Series(CAPACITY)
    val powerLong = Series((LONG_WINDOW_MS / LONG_PERIOD_MS).toInt() + 16)
    val cpu = Series(CAPACITY)
    val gpu = Series(CAPACITY)
    val ram = Series(CAPACITY)

    private val _latest = MutableStateFlow<Reading?>(null)
    /** The newest full reading while observed; a new value means the series have grown. */
    val latest: StateFlow<Reading?> = _latest.asStateFlow()

    /** The last full reading, also when nobody observes any more. */
    @Volatile private var lastFull: Reading? = null
    /** Time of the newest sample in the series. */
    @Volatile private var newest = 0L

    /**
     * What a page can show until its first own reading: the series are up to date,
     * the rest is from the last full reading. Null if there was none yet.
     */
    fun current(): Reading? = lastFull?.let {
        Reading(newest, it.power, it.perf, it.cpuLoad, it.ramLoad)
    }

    private var started = false

    @Synchronized
    fun start(context: Context) {
        if (started) return
        started = true
        AppPower.start(context)
        val sampler = PerfStats.Sampler(context.applicationContext)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            while (true) {
                if (sample(sampler)) delay(PERIOD_MS)
                // A page that opens meanwhile gets its full reading at once.
                else withTimeoutOrNull(PERIOD_MS) {
                    delay(MIN_PERIOD_MS)
                    _latest.subscriptionCount.first { it > 0 }
                }
            }
        }
    }

    private var longStart = 0L
    private var longLast = 0L
    private var longSum = 0.0
    private var longCount = 0

    private fun addLong(time: Long, watts: Double) {
        // Also after a sleep, so that no mean reaches across it.
        if (longCount > 0 && (time - longStart >= LONG_PERIOD_MS ||
                time - longLast > 4 * PERIOD_MS)) {
            powerLong.add((longStart + longLast) / 2, (longSum / longCount).toFloat())
            longCount = 0
            longSum = 0.0
        }
        if (longCount == 0) longStart = time
        longLast = time
        longSum += watts
        longCount++
    }

    /** Takes one sample; returns whether it was a full reading. */
    private fun sample(sampler: PerfStats.Sampler): Boolean {
        val time = SystemClock.elapsedRealtime()
        // Full readings only while a page shows them; the charts alone need
        // just a handful of nodes.
        val full = _latest.subscriptionCount.value > 0
        val p = if (full) PowerStats.read() else null
        val watts = p?.batteryWatts()?.takeUnless { it.isNaN() } ?: PowerStats.readBatteryWatts()
        val s = sampler.read(full)
        var cores = 0
        var total = 0f
        for (i in s.clusters.indices) {
            val load = s.clusters[i].loadPercent
            if (load >= 0) {
                val n = PerfStats.CLUSTERS[i].size
                total += load * n
                cores += n
            }
        }
        val cpuLoad = if (cores > 0) total / cores else -1f
        val ramLoad = if (s.memTotalKb > 0)
            100f * (s.memTotalKb - s.memAvailKb) / s.memTotalKb else -1f

        if (!watts.isNaN()) {
            power.add(time, watts.toFloat())
            addLong(time, watts)
            AppPower.add(time, watts)
        }
        // Unknown readings repeat the last value; the first CPU reading has
        // no previous one to compare with.
        (if (cpuLoad >= 0) cpuLoad else cpu.last())?.let { cpu.add(time, it) }
        gpu.add(time, if (s.gpuBusy >= 0) s.gpuBusy.toFloat() else gpu.last() ?: 0f)
        ram.add(time, if (ramLoad >= 0) ramLoad else ram.last() ?: 0f)
        // Without a page, drop the last reading so the next one to subscribe
        // waits for a full reading instead of getting a stale one.
        val reading = if (p != null) Reading(time, p, s, cpuLoad, ramLoad) else null
        if (reading != null) lastFull = reading
        _latest.value = reading
        newest = time
        return full
    }
}

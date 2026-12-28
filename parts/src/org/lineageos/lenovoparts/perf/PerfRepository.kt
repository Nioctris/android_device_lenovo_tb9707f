/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.perf

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import org.lineageos.lenovoparts.Monitor
import org.lineageos.lenovoparts.ui.Samples
import org.lineageos.lenovoparts.ui.rememberReadings

/** CPU, GPU, temperature and memory readings with their load history. */
class PerfState(
    val stats: PerfStats,
    /** Whole-CPU load in percent, weighted by the cores per cluster; -1 if unknown. */
    val cpuLoad: Float,
    val ramLoad: Float,
    val cpuHistory: Samples,
    val gpuHistory: Samples,
    val ramHistory: Samples,
    val now: Long,
)

object PerfRepository {
    /** Follows the [Monitor] readings while the page is seen. */
    @Composable
    fun state(): State<PerfState?> = rememberReadings { r ->
        val since = r.time - Monitor.WINDOW_MS - 2000
        PerfState(r.perf, r.cpuLoad, r.ramLoad, Monitor.cpu.snapshot(since),
            Monitor.gpu.snapshot(since), Monitor.ram.snapshot(since), r.time)
    }
}

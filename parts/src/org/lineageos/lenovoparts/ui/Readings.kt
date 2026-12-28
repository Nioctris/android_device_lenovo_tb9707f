/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import org.lineageos.lenovoparts.Monitor

/**
 * The [Monitor] readings as [build] makes them, for as long as the page is seen.
 * It starts with the history up to this moment, both when the page opens and when
 * the app comes back, so that a chart never shows where it stopped before.
 */
@Composable
fun <T : Any> rememberReadings(build: (Monitor.Reading) -> T): State<T?> {
    val first = remember { Monitor.current()?.let(build) }
    val readings = remember {
        flow<T?> {
            Monitor.current()?.let { emit(build(it)) }
            emitAll(Monitor.latest.filterNotNull().map { build(it) }.flowOn(Dispatchers.IO))
        }
    }
    return readings.collectAsStateWithLifecycle(first)
}

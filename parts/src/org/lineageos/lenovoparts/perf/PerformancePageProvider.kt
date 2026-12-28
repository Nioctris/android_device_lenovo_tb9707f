/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.perf

import android.content.Context
import android.os.Bundle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spa.framework.common.SpaEnvironmentFactory
import kotlin.math.roundToInt
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.ui.AreaChart
import org.lineageos.lenovoparts.ui.Cell
import org.lineageos.lenovoparts.ui.DetailText
import org.lineageos.lenovoparts.ui.Fact
import org.lineageos.lenovoparts.ui.Facts
import org.lineageos.lenovoparts.ui.Group
import org.lineageos.lenovoparts.ui.Hint
import org.lineageos.lenovoparts.ui.NO_VALUE
import org.lineageos.lenovoparts.ui.PartsScaffold
import org.lineageos.lenovoparts.ui.Samples
import org.lineageos.lenovoparts.ui.Segmented
import org.lineageos.lenovoparts.ui.TitleText
import org.lineageos.lenovoparts.ui.Units
import org.lineageos.lenovoparts.ui.partsText
import org.lineageos.lenovoparts.ui.rememberSystemSettings

object PerformancePageProvider : SettingsPageProvider {
    override val name = "Performance"

    override fun getTitle(arguments: Bundle?): String =
        SpaEnvironmentFactory.instance.appContext.getString(R.string.perf_profile_title)

    @Composable
    override fun Page(arguments: Bundle?) = PerformancePage()
}

private val PROFILES = listOf(
    PerfProfile.POWERSAVE to R.string.perf_profile_powersave,
    PerfProfile.BALANCED to R.string.perf_profile_balanced,
    PerfProfile.PERFORMANCE to R.string.perf_profile_performance,
)

@Composable
private fun PerformancePage() {
    val context = LocalContext.current
    val state by PerfRepository.state(context).collectAsStateWithLifecycle()
    val profile by rememberSystemSettings(PerfProfile.SETTING) {
        PerfProfile.get(it.contentResolver)
    }

    PartsScaffold(stringResource(R.string.perf_profile_title)) {
        Segmented(
            labels = PROFILES.map { stringResource(it.second) },
            selected = PROFILES.indexOfFirst { it.first == profile },
            height = 56.dp,
            icons = listOf(R.drawable.ic_profile_powersave, R.drawable.ic_profile_balanced,
                R.drawable.ic_profile_performance),
            container = MaterialTheme.colorScheme.surfaceBright,
        ) { PerfProfile.set(context, PROFILES[it].first) }
        Group { Facts(perfFacts(context, state?.stats)) }
        Group(stringResource(R.string.load_graph_title)) {
            val now = state?.now ?: 0L
            LoadCell(stringResource(R.string.load_cpu), state?.cpuHistory, now,
                colorResource(R.color.graph_cpu))
            LoadCell(stringResource(R.string.load_gpu), state?.gpuHistory, now,
                colorResource(R.color.graph_gpu))
            LoadCell(stringResource(R.string.load_ram), state?.ramHistory, now,
                colorResource(R.color.graph_ram), flat = true)
        }
        Hint(stringResource(R.string.perf_profile_hint))
    }
}

@Composable
private fun LoadCell(
    label: String,
    history: Samples?,
    now: Long,
    color: Color,
    flat: Boolean = false,
) {
    val samples = history ?: Samples.EMPTY
    Cell {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val summary = if (samples.size == 0) null else stringResource(
                R.string.load_average_peak, samples.values.average().roundToInt(),
                samples.values.max().roundToInt())
            // A large font leaves no room for the summary beside the title.
            val stacked = LocalDensity.current.fontScale >= 1.4f
            Column(Modifier.weight(1f)) {
                TitleText(label)
                if (stacked && summary != null) DetailText(summary)
            }
            if (!stacked && summary != null) DetailText(summary, Modifier.padding(end = 14.dp))
            Text(samples.lastOrNull()?.let { "${it.roundToInt()}%" } ?: NO_VALUE,
                style = partsText(20, 600), color = color)
        }
        AreaChart(
            samples = samples, now = now, min = 0f, max = 100f, color = color,
            gridLines = if (flat) listOf(100f to "100%", 0f to "0%")
                else listOf(100f to "100%", 50f to "50%", 0f to "0%"),
            format = { "${it.roundToInt()}%" },
            height = if (flat) 76.dp else 140.dp,
            markPeak = true,
        )
    }
}

private fun perfFacts(context: Context, s: PerfStats?): List<Fact> {
    fun str(id: Int, vararg args: Any) = context.getString(id, *args)
    val labels = listOf(R.string.perf_card_silver, R.string.perf_card_gold,
        R.string.perf_card_prime, R.string.perf_card_gpu, R.string.perf_card_temp,
        R.string.perf_card_memory)
    if (s == null) return labels.map { Fact(str(it), NO_VALUE) }
    fun load(percent: Int) = if (percent >= 0) str(R.string.perf_load, percent) else null
    fun level(percent: Int) = if (percent >= 0) percent / 100f else null
    val clusters = s.clusters.mapIndexed { i, c ->
        Fact(str(labels[i]), Units.ghz(context, c.curKhz * 1000), load(c.loadPercent),
            level(c.loadPercent), R.color.graph_cpu)
    }
    val gpu = Fact(str(R.string.perf_card_gpu),
        if (s.gpuHz > 0) Units.mhz(context, s.gpuHz) else str(R.string.perf_gpu_idle),
        load(s.gpuBusy), level(s.gpuBusy), R.color.graph_gpu)
    val temp = Fact(str(R.string.perf_card_temp), Units.celsius(context, s.cpuTemp),
        str(R.string.perf_temp_gpu, Units.celsius(context, s.gpuTemp)) + "\n" +
            str(R.string.perf_temp_body, Units.celsius(context, s.skinTemp)))
    val memory = if (s.memTotalKb > 0) {
        var detail = str(R.string.perf_memory_detail, Units.gigabytes(context, s.memTotalKb))
        if (s.swapTotalKb > 0) {
            detail += "\n" + str(R.string.perf_zram,
                Units.gigabytes(context, s.swapTotalKb - s.swapFreeKb))
        }
        Fact(str(R.string.perf_card_memory), Units.gigabytes(context, s.memAvailKb), detail,
            s.memAvailKb.toFloat() / s.memTotalKb, R.color.graph_ram)
    } else Fact(str(R.string.perf_card_memory), NO_VALUE)
    return clusters + gpu + temp + memory
}

/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.charging

import android.content.Context
import android.os.Bundle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spa.framework.common.SpaEnvironmentFactory
import kotlin.math.ceil
import kotlin.math.floor
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.ui.AreaChart
import org.lineageos.lenovoparts.ui.Cell
import org.lineageos.lenovoparts.ui.DetailText
import org.lineageos.lenovoparts.ui.Fact
import org.lineageos.lenovoparts.ui.Facts
import org.lineageos.lenovoparts.ui.Group
import org.lineageos.lenovoparts.ui.Hint
import org.lineageos.lenovoparts.ui.LockedSlider
import org.lineageos.lenovoparts.ui.NO_VALUE
import org.lineageos.lenovoparts.ui.PartsScaffold
import org.lineageos.lenovoparts.ui.Samples
import org.lineageos.lenovoparts.ui.SwitchItem
import org.lineageos.lenovoparts.ui.TitleText
import org.lineageos.lenovoparts.ui.Units
import org.lineageos.lenovoparts.ui.partsText

object PowerPageProvider : SettingsPageProvider {
    override val name = "Power"

    override fun getTitle(arguments: Bundle?): String =
        SpaEnvironmentFactory.instance.appContext.getString(R.string.charging_title)

    @Composable
    override fun Page(arguments: Bundle?) = PowerPage()
}

@Composable
private fun PowerPage() {
    val context = LocalContext.current
    val state by PowerRepository.state(context).collectAsStateWithLifecycle()
    var askHigh by remember { mutableStateOf(false) }

    PartsScaffold(stringResource(R.string.charging_title)) {
        Group {
            BatteryCell(state)
            Facts(powerFacts(context, state?.stats))
        }
        Group(stringResource(R.string.power_controls_title)) {
            val s = state
            SwitchItem(
                title = stringResource(R.string.bypass_charging_title),
                summary = stringResource(R.string.bypass_charging_summary),
                checked = s?.bypass == true,
                enabled = s != null,
            ) { BypassCharging.setEnabled(context, it) }
            SwitchItem(
                title = stringResource(R.string.fast_charging_title),
                summary = stringResource(R.string.fast_charging_summary),
                checked = s?.fast == true,
                enabled = s != null,
            ) { ChargingPower.setFastEnabled(context, it) }
            if (s != null) {
                LockedSlider(
                    title = stringResource(R.string.charging_power_title),
                    value = s.watts,
                    range = ChargingPower.MIN_WATTS..ChargingPower.MAX_WATTS,
                    limit = ChargingPower.SAFE_WATTS,
                    locked = !s.highAllowed,
                    enabled = s.fast,
                    format = { context.getString(R.string.charging_power_summary, it) },
                    onCommit = { ChargingPower.setWatts(context, it) },
                    onUnlockRequest = { askHigh = true },
                    onLock = { ChargingPower.setHighAllowed(context, false) },
                    note = stringResource(if (s.highAllowed) R.string.charging_power_high_on
                        else R.string.charging_power_high_locked),
                )
            }
        }
        Hint(stringResource(R.string.charging_hint))
    }

    if (askHigh) {
        AlertDialog(
            onDismissRequest = { askHigh = false },
            title = { Text(stringResource(R.string.charging_power_warning_title)) },
            text = { Text(stringResource(R.string.charging_power_warning_text)) },
            confirmButton = {
                TextButton(onClick = {
                    ChargingPower.setHighAllowed(context, true)
                    askHigh = false
                }) { Text(stringResource(R.string.charging_power_warning_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { askHigh = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

/** The charge, what the battery does right now and its last ten minutes. */
@Composable
private fun BatteryCell(state: PowerState?) {
    val context = LocalContext.current
    val stats = state?.stats
    val charge = colorResource(R.color.graph_charge)
    val discharge = colorResource(R.color.graph_discharge)
    Cell(vertical = 16.dp) {
        Row(verticalAlignment = Alignment.Bottom) {
            if (stats != null) {
                ChargeBadge(stats, Modifier.padding(end = 16.dp).align(Alignment.CenterVertically))
            }
            Text(if (stats != null) "${stats.capacity}%" else NO_VALUE,
                style = partsText(52, 500), color = MaterialTheme.colorScheme.onSurface)
            if (stats != null) {
                // A large font leaves no room for two columns beside the charge.
                val stacked = LocalDensity.current.fontScale >= 1.4f
                Column(Modifier.weight(1f).padding(start = 16.dp, bottom = 7.dp)) {
                    TitleText(stringResource(statusText(stats)))
                    modeText(stats)?.let { DetailText(stringResource(it)) }
                    DetailText(listOfNotNull(Units.celsius(context, stats.batteryTemp / 10f),
                        healthText(stats)?.let { stringResource(it) }).joinToString(" · "))
                    if (stacked) BatteryPower(stats)
                }
                if (!stacked) {
                    Column(Modifier.padding(start = 12.dp, bottom = 7.dp),
                        horizontalAlignment = Alignment.End) { BatteryPower(stats) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        val history = state?.history ?: Samples.EMPTY
        val max = ceil(maxOf(5f, history.values.maxOrNull() ?: 0f) / 5f) * 5f
        val min = floor(minOf(-5f, history.values.minOrNull() ?: 0f) / 5f) * 5f
        fun mark(watts: Float) = context.getString(R.string.unit_w,
            if (watts > 0) "+${watts.toInt()}" else "−${-watts.toInt()}")
        AreaChart(
            samples = history, now = state?.now ?: 0L, min = min, max = max, base = 0f,
            color = charge, negativeColor = discharge,
            format = { Units.signedWatts(context, it.toDouble()) },
            gridLines = listOf(max to mark(max), 0f to "0", min to mark(min)),
            // As much as a portrait screen has to spare.
            height = if (LocalConfiguration.current.screenHeightDp >= 900) 250.dp else 150.dp,
        )
    }
}

/** The badge of the section as a gauge: filled up to the charge. */
@Composable
private fun ChargeBadge(stats: PowerStats, modifier: Modifier) {
    val color = colorResource(R.color.section_charging)
    val empty = lerp(MaterialTheme.colorScheme.surfaceBright, color, 0.5f)
    val level by animateFloatAsState(stats.capacity / 100f, label = "charge")
    Box(modifier.size(64.dp).clip(CircleShape).drawBehind {
        drawRect(empty)
        // A soft wave on top of the fill.
        val y = size.height * (1 - level)
        val wave = if (level < 1f) 3.dp.toPx() else 0f
        val path = Path()
        path.moveTo(0f, y)
        path.quadraticTo(size.width * 0.25f, y - wave * 2, size.width * 0.5f, y)
        path.quadraticTo(size.width * 0.75f, y + wave * 2, size.width, y)
        path.lineTo(size.width, size.height)
        path.lineTo(0f, size.height)
        path.close()
        drawPath(path, color)
    }, contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_bypass_charging), contentDescription = null,
            modifier = Modifier.size(32.dp), tint = colorResource(R.color.section_ink))
    }
}

@Composable
private fun BatteryPower(stats: PowerStats) {
    val context = LocalContext.current
    val watts = stats.batteryWatts()
    Text(Units.signedWatts(context, watts), style = partsText(17, 600),
        color = when {
            watts.isNaN() -> MaterialTheme.colorScheme.onSurface
            watts < 0 -> colorResource(R.color.graph_discharge)
            else -> colorResource(R.color.graph_charge)
        })
    DetailText(stringResource(R.string.power_card_power_detail,
        Units.signedAmps(context, stats.batteryUa), Units.volts(context, stats.batteryUv)))
}

private fun statusText(s: PowerStats) = when (s.status) {
    null -> R.string.power_status_unknown
    "Charging" -> R.string.power_status_charging
    "Full" -> R.string.power_status_full
    "Not charging" -> R.string.power_status_not_charging
    else -> R.string.power_status_discharging
}

private fun modeText(s: PowerStats) = when {
    !s.usbPresent -> null
    s.bypass -> R.string.power_mode_bypass
    s.limitBypass -> R.string.power_mode_limit
    else -> null
}

/** The kernel's power_supply_health_text. */
private fun healthText(s: PowerStats) = when (s.health) {
    null, "Unknown" -> null
    "Good" -> R.string.power_health_good
    "Cold" -> R.string.power_health_cold
    "Cool" -> R.string.power_health_cool
    "Warm" -> R.string.power_health_warm
    "Hot" -> R.string.power_health_hot
    "Overheat" -> R.string.power_health_overheat
    else -> R.string.power_health_fault
}

private fun powerFacts(context: Context, s: PowerStats?): List<Fact> {
    fun str(id: Int, vararg args: Any) = context.getString(id, *args)
    if (s == null) {
        return listOf(R.string.power_card_charger, R.string.power_card_pumps,
            R.string.power_card_capacity).map { Fact(str(it), NO_VALUE) }
    }
    val charger = if (s.usbPresent) {
        Fact(
            str(R.string.power_card_charger),
            when (s.pdActive) {
                2 -> "USB-PD PPS"
                1 -> "USB-PD"
                else -> s.usbType?.replace('_', ' ') ?: "USB"
            },
            "${Units.volts(context, s.vbusUv)} · ${Units.watts(context, s.inputWatts())}",
        )
    } else {
        Fact(str(R.string.power_card_charger), str(R.string.power_charger_none),
            str(R.string.power_charger_none_detail))
    }
    val pumps = if (s.pumpEnabled) {
        Fact(str(R.string.power_card_pumps), str(R.string.power_pump_on),
            Units.amps(context, s.pumpInputUa()) + " · " +
                Units.celsius(context, s.pumpTemp / 10f))
    } else {
        Fact(str(R.string.power_card_pumps), str(R.string.power_pump_off),
            if (s.usbPresent) null else str(R.string.power_pump_wait))
    }
    // The averaged estimate if there is one, the gauge's own value until then.
    val estimate = BatteryHealth.get(context)
    val full = estimate?.uah ?: s.chargeFullUah
    val design = estimate?.designUah ?: s.chargeDesignUah
    val capacity = if (PowerStats.valid(full) && design > 0) {
        val percent = estimate?.percent ?: Math.round(100.0 * full / design).toInt()
        val detail = str(R.string.power_capacity_detail, full / 1000, design / 1000, s.cycles)
        Fact(str(R.string.power_card_capacity), "$percent%",
            if (estimate != null && percent < 80) str(R.string.power_capacity_reduced) + "\n" + detail
            else detail, percent / 100f, R.color.graph_charge)
    } else {
        Fact(str(R.string.power_card_capacity), NO_VALUE)
    }
    return listOf(charger, pumps, capacity)
}

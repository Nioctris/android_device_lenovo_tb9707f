/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.charging

import android.animation.ValueAnimator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spa.framework.common.SpaEnvironmentFactory
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sin
import kotlinx.coroutines.delay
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

private const val WAVE_STEPS = 24
private const val WAVE_FRAME_MS = 33L

/** Red when nearly empty, over orange and yellow to green. */
private val CHARGE_COLORS = listOf(
    0.10f to Color(0xFFF05046),
    0.30f to Color(0xFFFF8A3C),
    0.50f to Color(0xFFFAC846),
    0.80f to Color(0xFF66DC78),
)

private fun chargeColor(level: Float): Color {
    val next = CHARGE_COLORS.indexOfFirst { level <= it.first }
    if (next < 0) return CHARGE_COLORS.last().second
    if (next == 0) return CHARGE_COLORS.first().second
    val (from, low) = CHARGE_COLORS[next - 1]
    val (to, high) = CHARGE_COLORS[next]
    return lerp(low, high, (level - from) / (to - from))
}

/** Bubbles of the charging badge: place across, size in dp, head start. */
private val BUBBLES = listOf(
    Triple(0.24f, 1.8f, 0.1f), Triple(0.38f, 2.6f, 0.62f), Triple(0.55f, 1.6f, 0.34f),
    Triple(0.66f, 2.4f, 0.86f), Triple(0.79f, 1.8f, 0.5f),
)

/**
 * A round gauge filled up to the charge. While charging the waves run faster,
 * bubbles rise and a light runs around the rim.
 */
@Composable
private fun ChargeBadge(stats: PowerStats, modifier: Modifier) {
    val level by animateFloatAsState(stats.capacity / 100f, label = "charge")
    val color = chargeColor(level)
    val surface = MaterialTheme.colorScheme.surfaceBright
    val empty = lerp(surface, color, 0.35f)
    val back = lerp(surface, color, 0.65f)
    val charging = stats.status == "Charging" && ValueAnimator.areAnimatorsEnabled()
    val period = if (charging) 1800 else 4000
    // Read only while drawing: a frame of the waves composes nothing anew. 30 frames per
    // second and none in the background, because this page shows the power draw itself.
    val phase = remember { mutableFloatStateOf(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, period) {
        if (!ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(WAVE_FRAME_MS)
                phase.floatValue = (phase.floatValue + WAVE_FRAME_MS.toFloat() / period) % 1f
            }
        }
    }
    val path = remember { Path() }
    // The head of the light is at the end of the turn, its tail fades out behind it.
    val light = remember {
        Brush.sweepGradient(0f to Color.Transparent, 0.45f to Color.Transparent,
            1f to Color.White)
    }
    Box(modifier.size(64.dp).clip(CircleShape).drawBehind {
        drawRect(empty)
        val y = size.height * (1 - level)
        val height = if (level < 1f) 3.dp.toPx() else 0f
        // Two waves as wide as the badge; whole turns only, so that the loop has no seam.
        fun wave(turn: Float, color: Color) {
            path.rewind()
            path.moveTo(0f, size.height)
            for (i in 0..WAVE_STEPS) {
                val f = i / WAVE_STEPS.toFloat()
                path.lineTo(f * size.width, y + height * sin(2 * PI * (f + turn)).toFloat())
            }
            path.lineTo(size.width, size.height)
            path.close()
            drawPath(path, color)
        }
        wave(0.4f - phase.floatValue, back)
        wave(phase.floatValue, color)
        if (!charging) return@drawBehind
        for ((x, radius, start) in BUBBLES) {
            // From the bottom to the surface, fading at both ends.
            val way = (phase.floatValue + start) % 1f
            drawCircle(Color.White.copy(alpha = 0.6f * sin(PI * way).toFloat()), radius.dp.toPx(),
                Offset(x * size.width, size.height - way * (size.height - y)))
        }
        val rim = 3.5.dp.toPx()
        rotate(360 * phase.floatValue - 90) {
            drawArc(light, 0f, 360f, false, Offset(rim / 2, rim / 2),
                Size(size.width - rim, size.height - rim), style = Stroke(rim))
        }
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

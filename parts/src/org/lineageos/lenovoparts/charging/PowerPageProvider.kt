/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.charging

import android.animation.ValueAnimator
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spa.framework.common.SpaEnvironmentFactory
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.lineageos.lenovoparts.Monitor
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.ui.AreaChart
import org.lineageos.lenovoparts.ui.Cell
import org.lineageos.lenovoparts.ui.DetailText
import org.lineageos.lenovoparts.ui.Fact
import org.lineageos.lenovoparts.ui.Facts
import org.lineageos.lenovoparts.ui.FitWidth
import org.lineageos.lenovoparts.ui.Group
import org.lineageos.lenovoparts.ui.Hint
import org.lineageos.lenovoparts.ui.LockedSlider
import org.lineageos.lenovoparts.ui.NO_VALUE
import org.lineageos.lenovoparts.ui.PartsScaffold
import org.lineageos.lenovoparts.ui.Samples
import org.lineageos.lenovoparts.ui.Segmented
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
    val state by PowerRepository.state(context)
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
        val apps = state?.apps.orEmpty()
        if (apps.isNotEmpty()) {
            Group(stringResource(R.string.power_apps_title)) {
                for (app in apps) key(app.packageName) { AppCell(app) }
            }
            Hint(stringResource(R.string.power_apps_hint, AppPower.DAYS))
            TextButton(onClick = { AppPower.clear() }) {
                Text(stringResource(R.string.power_apps_clear))
            }
        }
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
        FitWidth(480.dp) { roomy -> Column {
            when {
                roomy || stats == null -> RoomyHeader(state)
                // Too narrow for two columns, or a large font.
                else -> FitWidth(300.dp) { beside -> CompactHeader(state, stats, beside) }
            }
            Spacer(Modifier.height(10.dp))
            var window by rememberSaveable { mutableIntStateOf(0) }
            val long = window > 0
            val since = (state?.now ?: 0L) - WINDOWS_MIN[window] * 60_000L
            val history = (if (long) state?.longHistory?.since(since) else state?.history)
                ?: Samples.EMPTY
            val highest = history.values.maxOrNull() ?: 0f
            val lowest = history.values.minOrNull() ?: 0f
            // In a small window a side of zero with nothing to show takes no room.
            val onlyCharge = !roomy && lowest >= -QUIET_WATTS
            val onlyDischarge = !roomy && !onlyCharge && highest <= QUIET_WATTS
            val max = if (onlyDischarge) 0f else ceil(maxOf(5f, highest) / 5f) * 5f
            val min = if (onlyCharge) 0f else floor(minOf(-5f, lowest) / 5f) * 5f
            fun mark(watts: Float): String {
                val size = Units.short(abs(watts).toDouble())
                return context.getString(R.string.unit_w, if (watts > 0) "+$size" else "−$size")
            }
            AreaChart(
                samples = history, now = state?.now ?: 0L, min = min, max = max, base = 0f,
                color = charge, negativeColor = discharge,
                format = { Units.signedWatts(context, it.toDouble()) },
                gridLines = when {
                    onlyCharge -> listOf(max to mark(max), max / 2 to mark(max / 2), 0f to "0")
                    onlyDischarge -> listOf(0f to "0", min / 2 to mark(min / 2), min to mark(min))
                    else -> listOf(max to mark(max), 0f to "0", min to mark(min))
                },
                // As much as a portrait screen has to spare.
                height = when {
                    !roomy -> 132.dp
                    LocalConfiguration.current.screenHeightDp >= 900 -> 250.dp
                    else -> 150.dp
                },
                window = WINDOWS_MIN[window] * 60_000L,
                period = if (long) Monitor.LONG_PERIOD_MS else Monitor.PERIOD_MS,
            )
            Spacer(Modifier.height(12.dp))
            Segmented(
                labels = WINDOWS_MIN.map { BatteryLife.text(context, it) },
                selected = window,
                height = 40.dp,
            ) { window = it }
        } }
    }
}

/** The charge, the state beside it and the power at the end of the line. */
@Composable
private fun RoomyHeader(state: PowerState?) {
    val stats = state?.stats
    Row(verticalAlignment = Alignment.Bottom) {
        if (stats != null) {
            ChargeBadge(stats, Modifier.padding(end = 16.dp).align(Alignment.CenterVertically))
        }
        Text(if (stats != null) "${stats.capacity}%" else NO_VALUE,
            style = partsText(52, 500), color = MaterialTheme.colorScheme.onSurface)
        if (stats != null) {
            Column(Modifier.weight(1f).padding(start = 16.dp, bottom = 7.dp)) {
                TitleText(stringResource(statusText(stats)))
                StateDetails(state)
            }
            Column(Modifier.padding(start = 12.dp, bottom = 7.dp),
                horizontalAlignment = Alignment.End) { BatteryPower(stats) }
        }
    }
}

/** The state goes under the charge; the power stays [beside] it or goes under it too. */
@Composable
private fun CompactHeader(state: PowerState?, stats: PowerStats, beside: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ChargeBadge(stats, Modifier.padding(end = 16.dp))
        val charged = @Composable { modifier: Modifier ->
            Text("${stats.capacity}%", modifier, style = partsText(if (beside) 46 else 40, 500),
                color = MaterialTheme.colorScheme.onSurface)
        }
        Column(Modifier.weight(1f)) {
            if (beside) {
                Row {
                    charged(Modifier.weight(1f).alignByBaseline())
                    PowerText(stats, 24, Modifier.alignByBaseline())
                }
                Row {
                    TitleText(stringResource(statusText(stats)),
                        Modifier.weight(1f).alignByBaseline())
                    PowerDetail(stats, Modifier.padding(start = 8.dp).alignByBaseline())
                }
                StateDetails(state)
            } else {
                charged(Modifier)
                TitleText(stringResource(statusText(stats)))
                StateDetails(state)
                BatteryPower(stats)
            }
        }
    }
}

@Composable
private fun StateDetails(state: PowerState?) {
    val context = LocalContext.current
    val stats = state?.stats ?: return
    modeText(stats)?.let { DetailText(stringResource(it)) }
    DetailText(listOfNotNull(Units.celsius(context, stats.batteryTemp / 10f),
        healthText(stats)?.let { stringResource(it) }).joinToString(" · "))
    state.minutesLeft?.let {
        DetailText(stringResource(R.string.power_time_left, BatteryLife.text(context, it)))
    }
}

/** Less than this in either direction does not open a side of the chart of its own. */
private const val QUIET_WATTS = 0.5f

/** What the chart can show, in minutes: the first is every sample, the rest means. */
private val WINDOWS_MIN = listOf(10, 60, 360)

private const val WAVE_STEPS = 32

/** The clock of the badge without a charger: calm waves. */
private const val CALM_SPEED = 0.5f
/** About 60 frames per second: the page shows the power draw itself. */
private const val FRAME_NANOS = 15_000_000L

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

/** A bubble of the charging badge: place across from the center, dp, head start, seconds. */
private class Bubble(val x: Float, val radius: Float, val start: Float, val period: Float)

private val BUBBLES = listOf(
    Bubble(-0.52f, 1.3f, 0.1f, 2.6f), Bubble(-0.3f, 2f, 0.55f, 3.1f),
    Bubble(-0.08f, 1.2f, 0.3f, 2.3f), Bubble(0.2f, 1.7f, 0.8f, 2.9f),
    Bubble(0.42f, 1.3f, 0.45f, 2.5f), Bubble(0.6f, 1f, 0f, 3.3f),
)

/** Head starts of the two rings that spread around the charging badge. */
private val RINGS = listOf(0f, 0.5f)

private fun wave(turn: Float) = sin(2 * PI * turn).toFloat()

/**
 * A round gauge filled up to the charge. While charging rings spread around it, bubbles
 * rise and a light goes up through the liquid.
 */
@Composable
private fun ChargeBadge(stats: PowerStats, modifier: Modifier) {
    val level by animateFloatAsState(stats.capacity / 100f, label = "charge")
    val color = chargeColor(level)
    val surface = MaterialTheme.colorScheme.surfaceBright
    val empty = lerp(surface, color, 0.32f)
    val back = lerp(surface, color, 0.65f)
    val ring = if (surface.luminance() > 0.5f) lerp(color, Color.Black, 0.12f)
        else lerp(color, Color.White, 0.45f)
    val moving = ValueAnimator.areAnimatorsEnabled()
    val charging = stats.status == "Charging" && moving
    // Fades the charging part in and out with the charger.
    val pulse = animateFloatAsState(if (charging) 1f else 0f, tween(600), label = "pulse")
    // Read only while drawing: a frame composes nothing anew. None in the background.
    val clock = remember { mutableLongStateOf(0L) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    if (moving) LaunchedEffect(lifecycle, charging) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = withFrameNanos { it }
            while (true) withFrameNanos { now ->
                if (now - last >= FRAME_NANOS) {
                    // A pause of the frames does not make the waves jump.
                    val step = min(now - last, 100_000_000L)
                    clock.longValue += if (charging) step else (step * CALM_SPEED).toLong()
                    last = now
                }
            }
        }
    }
    val liquid = remember { Path() }
    val disc = remember { Path() }
    Box(modifier.size(64.dp).drawWithCache {
        val center = Offset(size.width / 2, size.height / 2)
        val radius = size.width / 2 - 2.dp.toPx()
        val bottom = center.y + radius
        val depth = 2 * radius * level
        disc.rewind()
        disc.addOval(Rect(center, radius))
        val depthLight = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), bottom - depth, bottom)
        val band = 10.dp.toPx()
        val bandLight = Brush.verticalGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = 0.38f), Color.Transparent),
            0f, 2 * band)
        onDrawBehind {
            val shown = pulse.value
            // Part of the current turn of something that takes so many seconds.
            fun turn(seconds: Float, start: Float = 0f): Float {
                val nanos = (seconds * 1e9f).toLong()
                return ((clock.longValue % nanos).toFloat() / nanos + start) % 1f
            }
            if (shown > 0f) for (start in RINGS) {
                val way = turn(2.4f, start)
                val spread = 1 - (1 - way) * (1 - way)
                drawCircle(ring.copy(alpha = 0.55f * shown * (1 - way) * min(1f, way * 8)),
                    radius + spread * 9.dp.toPx(), center,
                    style = Stroke((2.6f - 1.8f * way).dp.toPx()))
            }
            fun fill(turn: Float, height: Float, color: Color) {
                liquid.rewind()
                liquid.moveTo(center.x - radius, bottom)
                for (i in 0..WAVE_STEPS) {
                    val f = i / WAVE_STEPS.toFloat()
                    liquid.lineTo(center.x - radius + 2 * radius * f,
                        bottom - depth + height * wave(f + turn))
                }
                liquid.lineTo(center.x + radius, bottom)
                liquid.close()
                drawPath(liquid, color)
            }
            clipPath(disc) {
                drawRect(empty)
                val height = if (level < 1f) 2.5.dp.toPx() else 0f
                fill(0.4f - turn(2.7f), height, back)
                fill(turn(2.1f), height, color)
                clipPath(liquid) {
                    drawRect(depthLight)
                    if (shown > 0f) {
                        val top = bottom - turn(2.4f) * (depth + 2 * band)
                        translate(top = top) {
                            drawRect(bandLight, size = Size(size.width, 2 * band), alpha = shown)
                        }
                    }
                }
                if (shown > 0f) for (bubble in BUBBLES) {
                    // From the bottom to the surface, fading at both ends.
                    val way = turn(bubble.period, bubble.start)
                    val sway = 1.2.dp.toPx() * wave(turn(1.7f, bubble.start))
                    drawCircle(
                        Color.White.copy(alpha = 0.6f * shown * minOf(1f, way * 5, (1 - way) * 6)),
                        bubble.radius.dp.toPx() * (0.7f + 0.5f * way),
                        Offset(center.x + bubble.x * radius + sway, bottom - way * depth))
                }
            }
        }
    }, contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_bypass_charging), contentDescription = null,
            modifier = Modifier.size(28.dp), tint = colorResource(R.color.section_ink))
    }
}

@Composable
private fun BatteryPower(stats: PowerStats) {
    PowerText(stats, 17)
    PowerDetail(stats)
}

@Composable
private fun PowerText(stats: PowerStats, size: Int, modifier: Modifier = Modifier) {
    val watts = stats.batteryWatts()
    Text(Units.signedWatts(LocalContext.current, watts), modifier, style = partsText(size, 600),
        color = when {
            watts.isNaN() -> MaterialTheme.colorScheme.onSurface
            watts < 0 -> colorResource(R.color.graph_discharge)
            else -> colorResource(R.color.graph_charge)
        })
}

@Composable
private fun PowerDetail(stats: PowerStats, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    DetailText(stringResource(R.string.power_card_power_detail,
        Units.signedAmps(context, stats.batteryUa), Units.volts(context, stats.batteryUv)),
        modifier)
}

private class AppFace(val label: String, val icon: ImageBitmap)

/** An app, how long it was in front and what the tablet drew meanwhile. */
@Composable
private fun AppCell(app: AppUse) {
    val context = LocalContext.current
    val face by produceState<AppFace?>(null, app.packageName) {
        value = withContext(Dispatchers.IO) {
            try {
                val pm = context.packageManager
                val info = pm.getApplicationInfo(app.packageName, 0)
                AppFace(info.loadLabel(pm).toString(),
                    info.loadIcon(pm).toBitmap(ICON_PX, ICON_PX).asImageBitmap())
            } catch (e: PackageManager.NameNotFoundException) {
                null // removed since
            }
        }
    }
    Cell(vertical = 10.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp)) {
                face?.let { Image(it.icon, contentDescription = null, Modifier.fillMaxSize()) }
            }
            Column(Modifier.weight(1f)) {
                TitleText(face?.label ?: app.packageName)
                DetailText(stringResource(R.string.power_app_time,
                    BatteryLife.text(context, app.minutes)))
                app.minutesLeft?.let {
                    DetailText(stringResource(R.string.power_app_left,
                        BatteryLife.text(context, it)))
                }
            }
            Text(Units.watts(context, app.tenthWatts / 10.0), style = partsText(17, 600),
                color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** Side of an app icon in pixels, enough for 40 dp. */
private const val ICON_PX = 120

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
    val fullUah = BatteryHealth.getFullUah(context)
    val capacity = if (fullUah > 0 && s.chargeDesignUah > 0) {
        val percent = Math.round(100.0 * fullUah / s.chargeDesignUah).toInt().coerceAtMost(100)
        val detail = str(R.string.power_capacity_detail, fullUah / 1000,
            s.chargeDesignUah / 1000, s.cycles)
        Fact(str(R.string.power_card_capacity), "$percent%",
            if (percent < 80) str(R.string.power_capacity_reduced) + "\n" + detail
            else detail, percent / 100f, R.color.graph_charge)
    } else {
        Fact(str(R.string.power_card_capacity), NO_VALUE, str(R.string.power_capacity_none))
    }
    return listOf(charger, pumps, capacity)
}

/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.audio

import android.bluetooth.BluetoothCodecConfig
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.settingslib.spa.framework.common.SettingsPageProvider
import com.android.settingslib.spa.framework.common.SpaEnvironmentFactory
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.ui.Cell
import org.lineageos.lenovoparts.ui.ClickItem
import org.lineageos.lenovoparts.ui.DetailText
import org.lineageos.lenovoparts.ui.Fact
import org.lineageos.lenovoparts.ui.Facts
import org.lineageos.lenovoparts.ui.Group
import org.lineageos.lenovoparts.ui.Hint
import org.lineageos.lenovoparts.ui.NO_VALUE
import org.lineageos.lenovoparts.ui.PartsScaffold
import org.lineageos.lenovoparts.ui.PickItem
import org.lineageos.lenovoparts.ui.SectionBadge
import org.lineageos.lenovoparts.ui.Segmented
import org.lineageos.lenovoparts.ui.SwitchItem
import org.lineageos.lenovoparts.ui.Units
import org.lineageos.lenovoparts.ui.WavyShape
import org.lineageos.lenovoparts.ui.partsText

object BluetoothAudioPageProvider : SettingsPageProvider {
    override val name = "BluetoothAudio"

    override fun getTitle(arguments: Bundle?): String =
        SpaEnvironmentFactory.instance.appContext.getString(R.string.bt_audio_title)

    @Composable
    override fun Page(arguments: Bundle?) = BluetoothAudioPage()
}

/* Codec types in a fixed order: the stack sorts by priority, which moves the chosen one. */
private val CODEC_ORDER = listOf(
    BluetoothCodecConfig.SOURCE_CODEC_TYPE_LDAC, BluetoothCodecConfig.SOURCE_CODEC_TYPE_APTX_HD,
    BluetoothCodecConfig.SOURCE_CODEC_TYPE_APTX, BluetoothCodecConfig.SOURCE_CODEC_TYPE_AAC,
    BluetoothCodecConfig.SOURCE_CODEC_TYPE_SBC, BluetoothCodecConfig.SOURCE_CODEC_TYPE_OPUS,
)
private const val AUTO_ID = -1
/** LDAC quality in the order of the bitrate; the default and adaptive have none. */
private val LDAC_VALUES = listOf(-1L, 1002L, 1001L, 1000L, 1003L)
/** The sample rates that can be fixed in a profile. */
private val PROFILE_RATES = listOf(
    BluetoothCodecConfig.SAMPLE_RATE_44100, BluetoothCodecConfig.SAMPLE_RATE_48000,
    BluetoothCodecConfig.SAMPLE_RATE_88200, BluetoothCodecConfig.SAMPLE_RATE_96000)
private val XQ_RATES = listOf("452", "512", "552", "617")
private const val XQ_DEFAULT = 2
/** The button after the automatic rate. */
private const val RATE_BY_TRACK = 1

@Composable
private fun BluetoothAudioPage() {
    val context = LocalContext.current
    val state by BluetoothAudioRepository.state(context).collectAsStateWithLifecycle()
    val s = state
    val profile = s?.profile
    val connected = s?.device != null && s.selectable.isNotEmpty() && profile != null

    PartsScaffold(stringResource(R.string.bt_audio_title)) {
        Group {
            val codec = s?.codec
            if (s?.device == null) {
                // To where headphones are paired; without a new task, so that Back returns here.
                ClickItem(stringResource(R.string.bt_not_connected),
                    stringResource(R.string.bt_profile_hint_none),
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                    }) { HeadphonesIcon(24.dp) }
            } else {
                DeviceCell(s)
                if (codec != null) Facts(streamFacts(context, s, codec))
            }
        }

        if (connected) Settings(s!!, profile!!)
    }
}

@Composable
private fun HeadphonesIcon(size: Dp) {
    Icon(painterResource(R.drawable.ic_bluetooth_audio), contentDescription = null,
        modifier = Modifier.size(size), tint = MaterialTheme.colorScheme.primary)
}

/** The headphones and the codec they play with. */
@Composable
private fun DeviceCell(s: BluetoothAudioState) {
    val context = LocalContext.current
    Cell(vertical = 16.dp) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionBadge(R.drawable.ic_bluetooth_audio, R.color.section_bt_audio,
                WavyShape(5, 0.09f), 56.dp)
            Column(Modifier.weight(1f)) {
                Text(s.name ?: NO_VALUE, style = partsText(22, 500),
                    color = MaterialTheme.colorScheme.onSurface)
                DetailText(if (s.battery >= 0) stringResource(R.string.bt_connected_battery, s.battery)
                    else stringResource(R.string.bt_connected))
            }
            s.codec?.let { codec ->
                Column(horizontalAlignment = Alignment.End) {
                    Text(codecName(codec.codecType), style = partsText(22, 500),
                        color = MaterialTheme.colorScheme.onSurface)
                    bitrate(context, s, codec)?.let { DetailText(it) }
                }
            }
        }
    }
}

/** The codec, then only the settings that work with it. */
@Composable
private fun Settings(s: BluetoothAudioState, profile: BluetoothProfiles.Profile) {
    val context = LocalContext.current
    fun update(change: (BluetoothProfiles.Profile) -> Unit) =
        BluetoothAudioRepository.update(context, change)

    val codecs = s.selectable.sortedBy { CODEC_ORDER.indexOf(it.codecType) }
    val ids = listOf(AUTO_ID) + codecs.map { it.codecType }
    val selected = profile.codec.toIntOrNull()?.takeIf { it in ids } ?: AUTO_ID
    val auto = selected == AUTO_ID
    val inUse = if (auto) s.codec?.codecType else selected
    val capability = codecs.find { it.codecType == inUse }

    Group(stringResource(R.string.bt_codec_category)) {
        Cell {
            Segmented(
                labels = ids.map {
                    if (it == AUTO_ID) stringResource(R.string.bt_auto) else codecName(it)
                },
                selected = ids.indexOf(selected),
            ) { i ->
                update {
                    it.codec = if (ids[i] == AUTO_ID) BluetoothProfiles.CODEC_AUTO
                        else ids[i].toString()
                }
            }
            if (capability != null) {
                val summary = codecSummary(context, s, capability)
                DetailText(if (auto) stringResource(R.string.bt_codec_auto_detail,
                        codecName(capability.codecType) + " · " + summary) else summary,
                    Modifier.padding(top = 10.dp))
            }
        }
        when (inUse) {
            BluetoothCodecConfig.SOURCE_CODEC_TYPE_LDAC -> PickItem(
                title = stringResource(R.string.ldac_quality_title),
                labels = listOf(stringResource(R.string.bt_ldac_default), "330", "660", "990",
                    stringResource(R.string.bt_ldac_auto)),
                // The stack takes a quality only together with the codec.
                selected = if (auto) 0 else LDAC_VALUES.indexOf(profile.ldacQuality)
                    .coerceAtLeast(0),
                detail = stringResource(R.string.unit_kbps_name),
            ) { i ->
                if (!auto || i > 0) update {
                    it.ldacQuality = LDAC_VALUES[i]
                    it.codec = BluetoothCodecConfig.SOURCE_CODEC_TYPE_LDAC.toString()
                }
            }
            BluetoothCodecConfig.SOURCE_CODEC_TYPE_SBC -> PickItem(
                title = stringResource(R.string.sbc_xq_title),
                labels = listOf(stringResource(R.string.dolby_off)) + XQ_RATES,
                selected = if (!profile.sbcXq) 0 else 1 + XQ_RATES.indexOf(profile.sbcXqBitrate)
                    .let { if (it < 0) XQ_DEFAULT else it },
                detail = stringResource(R.string.sbc_xq_bitrate_detail, XQ_RATES[XQ_DEFAULT]),
            ) { i ->
                update {
                    it.sbcXq = i > 0
                    if (i > 0) it.sbcXqBitrate = XQ_RATES[i - 1]
                }
            }
        }
    }

    var matching by remember { mutableIntStateOf(BluetoothRateController.getMode(context)) }
    val rates = PROFILE_RATES.filter { (capability?.sampleRate ?: 0) and it != 0 }
    // A rate kept for another codec: this one plays at its default.
    val unsupported = profile.sampleRate != BluetoothProfiles.RATE_AUTO &&
        profile.sampleRate !in rates
    val byTrack = profile.sampleRate == BluetoothProfiles.RATE_AUTO &&
        matching != BluetoothRateController.MODE_OFF
    if (capability != null) Group {
        if (rates.size < 2) {
            Cell {
                DetailText(stringResource(R.string.bt_rate_only, stringResource(R.string.unit_khz,
                    range(capability.sampleRate, RATE_BITS, RATES_KHZ) ?: NO_VALUE)))
            }
            return@Group
        }
        fun match(mode: Int) {
            matching = mode
            BluetoothRateController.setMode(context, mode)
        }
        PickItem(
            title = stringResource(R.string.bt_sample_rate_title),
            labels = listOf(stringResource(R.string.bt_auto),
                stringResource(R.string.bt_rate_track)) +
                rates.map { range(it, RATE_BITS, RATES_KHZ) ?: NO_VALUE },
            selected = when {
                byTrack -> RATE_BY_TRACK
                unsupported || profile.sampleRate == BluetoothProfiles.RATE_AUTO -> 0
                else -> 2 + rates.indexOf(profile.sampleRate)
            },
            detail = if (unsupported) stringResource(R.string.bt_sample_rate_unsupported,
                stringResource(R.string.unit_khz,
                    range(profile.sampleRate, RATE_BITS, RATES_KHZ) ?: NO_VALUE))
                else stringResource(R.string.unit_khz_name),
        ) { i ->
            val rate = if (i > RATE_BY_TRACK) rates[i - 2] else BluetoothProfiles.RATE_AUTO
            if (rate != profile.sampleRate) update { it.sampleRate = rate }
            // With a fixed rate the matching goes on for the mixer alone.
            val off = matching == BluetoothRateController.MODE_OFF
            if (i == 0 && !off) match(BluetoothRateController.MODE_OFF)
            if (i == RATE_BY_TRACK && off) match(BluetoothRateController.MODE_PAUSE)
        }
        if (byTrack) {
            SwitchItem(
                title = stringResource(R.string.bt_rate_now_title),
                summary = stringResource(R.string.bt_rate_now_summary),
                checked = matching == BluetoothRateController.MODE_NOW,
            ) { on ->
                match(if (on) BluetoothRateController.MODE_NOW
                    else BluetoothRateController.MODE_PAUSE)
            }
        }
    }
    val kept = stringResource(R.string.bt_profile_hint, s.name ?: "")
    Hint(if (byTrack && rates.size > 1) kept + " " + stringResource(R.string.bt_rate_track_hint)
        else kept)
}

/** What the headphones support with [c]: rates, depths and the highest bitrate. */
private fun codecSummary(context: Context, s: BluetoothAudioState, c: BluetoothCodecConfig):
        String {
    val parts = mutableListOf<String>()
    range(c.sampleRate, RATE_BITS, RATES_KHZ)?.let {
        parts += context.getString(R.string.unit_khz, it)
    }
    range(c.bitsPerSample, DEPTH_BITS, DEPTHS)?.let {
        parts += context.getString(R.string.unit_bit, it)
    }
    peerRate(context, s, c.codecType)?.let { parts += it }
    return parts.joinToString(" · ")
}

/** The highest bitrate the headphones accept for a codec, if known. */
private fun peerRate(context: Context, s: BluetoothAudioState, type: Int): String? = when (type) {
    BluetoothCodecConfig.SOURCE_CODEC_TYPE_SBC -> if (s.peerSbcBitpool > 0) {
        context.getString(R.string.bt_rate_sbc, sbcKbps(minOf(s.peerSbcBitpool, 53), false),
            sbcKbps(s.peerSbcBitpool, true))
    } else null
    BluetoothCodecConfig.SOURCE_CODEC_TYPE_AAC -> if (s.peerAacBitrateBps > 0) {
        context.getString(R.string.bt_rate_up_to, s.peerAacBitrateBps / 1000)
    } else null
    BluetoothCodecConfig.SOURCE_CODEC_TYPE_LDAC -> context.getString(R.string.bt_rate_up_to, 990)
    BluetoothCodecConfig.SOURCE_CODEC_TYPE_APTX -> context.getString(R.string.bt_rate_up_to, 384)
    BluetoothCodecConfig.SOURCE_CODEC_TYPE_APTX_HD ->
        context.getString(R.string.bt_rate_up_to, 576)
    else -> null
}

/** The current bitrate; for LDAC its quality mode until the stack reports one. */
private fun bitrate(context: Context, s: BluetoothAudioState, c: BluetoothCodecConfig): String? {
    if (c.codecType == BluetoothCodecConfig.SOURCE_CODEC_TYPE_SBC && s.sbcBitpool > 0) {
        return Units.kbps(context, sbcKbps(s.sbcBitpool, s.sbcMode == "dual")) + " · " +
            context.getString(R.string.bt_bitpool, s.sbcBitpool)
    }
    val parts = mutableListOf<String>()
    if (s.bitrateBps >= 1000) parts += Units.kbps(context, s.bitrateBps / 1000)
    if (c.codecType == BluetoothCodecConfig.SOURCE_CODEC_TYPE_LDAC) {
        ldacMode(context, c.codecSpecific1, named = parts.isEmpty())?.let { parts += it }
    }
    return parts.joinToString(" · ").ifEmpty { null }
}

private fun streamFacts(context: Context, s: BluetoothAudioState, c: BluetoothCodecConfig):
        List<Fact> {
    fun str(id: Int, vararg args: Any) = context.getString(id, *args)
    val rate = range(c.sampleRate, RATE_BITS, RATES_KHZ)
    val depth = range(c.bitsPerSample, DEPTH_BITS, DEPTHS)
    return listOf(
        Fact(str(R.string.bt_card_format), rate?.let { str(R.string.unit_khz, it) } ?: NO_VALUE,
            depth?.let { str(R.string.unit_bit, it) }),
        when (s.encoding) {
            "offload" -> Fact(str(R.string.bt_card_encoding), str(R.string.bt_encoding_dsp),
                str(R.string.bt_encoding_dsp_detail))
            "software" -> Fact(str(R.string.bt_card_encoding), str(R.string.bt_encoding_cpu),
                str(R.string.bt_encoding_cpu_detail))
            else -> Fact(str(R.string.bt_card_encoding), NO_VALUE)
        },
        Fact(str(R.string.bt_card_channels),
            if (c.channelMode == BluetoothCodecConfig.CHANNEL_MODE_MONO)
                str(R.string.bt_channels_mono) else str(R.string.bt_channels_stereo),
            when {
                c.codecType != BluetoothCodecConfig.SOURCE_CODEC_TYPE_SBC -> null
                s.sbcMode == "dual" -> str(R.string.bt_sbc_dual)
                s.sbcMode == "joint" -> str(R.string.bt_sbc_joint)
                else -> null
            }),
    )
}

/* SBC at 44.1 kHz, 8 subbands, 16 blocks, stereo: frame size to kbps. */
private fun sbcKbps(bitpool: Int, dual: Boolean): Long {
    val frame = if (dual) 12 + 4 * bitpool else 12 + (8 + 16 * bitpool + 7) / 8
    return Math.round(frame * 8 * 44100.0 / 128 / 1000)
}

private fun codecName(type: Int) = when (type) {
    BluetoothCodecConfig.SOURCE_CODEC_TYPE_SBC -> "SBC"
    BluetoothCodecConfig.SOURCE_CODEC_TYPE_AAC -> "AAC"
    BluetoothCodecConfig.SOURCE_CODEC_TYPE_APTX -> "aptX"
    BluetoothCodecConfig.SOURCE_CODEC_TYPE_APTX_HD -> "aptX HD"
    BluetoothCodecConfig.SOURCE_CODEC_TYPE_LDAC -> "LDAC"
    BluetoothCodecConfig.SOURCE_CODEC_TYPE_OPUS -> "Opus"
    else -> "—"
}

/** The LDAC mode: with its nominal bitrate if [named], else only "adaptive". */
private fun ldacMode(context: Context, specific1: Long, named: Boolean): String? {
    val nominal = when ((specific1 % 10).toInt()) {
        0 -> 990L
        1 -> 660L
        2 -> 330L
        else -> return context.getString(R.string.bt_ldac_adaptive)
    }
    return if (named) Units.kbps(context, nominal) else null
}

private val RATE_BITS = listOf(BluetoothCodecConfig.SAMPLE_RATE_44100,
    BluetoothCodecConfig.SAMPLE_RATE_48000, BluetoothCodecConfig.SAMPLE_RATE_88200,
    BluetoothCodecConfig.SAMPLE_RATE_96000, BluetoothCodecConfig.SAMPLE_RATE_176400,
    BluetoothCodecConfig.SAMPLE_RATE_192000)
private val RATES_KHZ = listOf(44.1, 48.0, 88.2, 96.0, 176.4, 192.0)
private val DEPTH_BITS = listOf(BluetoothCodecConfig.BITS_PER_SAMPLE_16,
    BluetoothCodecConfig.BITS_PER_SAMPLE_24, BluetoothCodecConfig.BITS_PER_SAMPLE_32)
private val DEPTHS = listOf(16.0, 24.0, 32.0)

/* "44.1–96 kHz" from a capability mask, or the single value. */
private fun range(mask: Int, bits: List<Int>, values: List<Double>): String? {
    val set = bits.indices.filter { mask and bits[it] != 0 }.map { Units.short(values[it]) }
    return when (set.size) {
        0 -> null
        1 -> set[0]
        else -> "${set.first()}–${set.last()}"
    }
}

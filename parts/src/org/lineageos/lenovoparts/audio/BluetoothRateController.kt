/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.audio

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothCodecConfig
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log

/**
 * Follows the sample rate of the music on Bluetooth headphones, so that a
 * 44.1 kHz track is not resampled to 48 kHz and back: first the codec is
 * switched, then the media mixer is reopened at the same rate. A rate fixed in
 * the headphones profile is kept, only the mixer follows it.
 *
 * A switch interrupts the sound, so there are guards: a delay before it, a quiet
 * time after it, a limit of switches per minute, and no retry after a failure
 * until the track rate or the headphones change.
 */
object BluetoothRateController {
    const val MODE_OFF = 0
    /** Switches only while nothing plays. */
    const val MODE_PAUSE = 1
    /** Switches as soon as a track with another rate starts. */
    const val MODE_NOW = 2

    private const val TAG = "BluetoothRate"
    private const val PREFS = "bluetooth_rate"
    private const val PREF_MODE = "mode"

    private const val DEBOUNCE_MS = 700L
    private const val SILENCE_MS = 2000L
    /* The stack and BluetoothConnectReceiver set the codec up first. */
    private const val CONNECT_QUIET_MS = 3500L
    private const val SWITCH_QUIET_MS = 2000L
    private const val MIN_INTERVAL_MS = 5000L
    private const val MINUTE_MS = 60_000L
    private const val MAX_PER_MINUTE = 3
    private const val CODEC_TIMEOUT_MS = 3000L
    private const val CODEC_POLL_MS = 50L
    /* The audio HAL takes the new codec configuration after the broadcast. */
    private const val CODEC_SETTLE_MS = 200L

    private const val HZ_44100 = 44100
    private const val HZ_48000 = 48000

    private val MEDIA: AudioAttributes =
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()

    private val thread by lazy { HandlerThread(TAG).apply { start() } }
    private val handler by lazy { Handler(thread.looper) }

    /* Everything below is used on the handler thread only. */
    private lateinit var app: Context
    private val audio by lazy { app.getSystemService(AudioManager::class.java)!! }
    private val adapter by lazy { app.getSystemService(BluetoothManager::class.java)?.adapter }
    private var mode = MODE_OFF
    private var a2dp: BluetoothA2dp? = null
    private var players: List<AudioPlaybackConfiguration> = emptyList()
    private var trackHz = 0
    private var silentSince = 0L
    private var quietUntil = 0L
    private var failed: String? = null
    private val switches = ArrayDeque<Long>()

    private val evaluate = Runnable { evaluate() }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
            onPlayers(configs)
            schedule(DEBOUNCE_MS)
        }
    }
    private val modeListener = AudioManager.OnModeChangedListener { schedule(SWITCH_QUIET_MS) }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != BluetoothA2dp.ACTION_CODEC_CONFIG_CHANGED) {
                failed = null
                switches.clear()
                quietFor(CONNECT_QUIET_MS)
            }
            schedule(DEBOUNCE_MS)
        }
    }
    private val serviceListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            handler.post {
                a2dp = proxy as BluetoothA2dp
                schedule(DEBOUNCE_MS)
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            handler.post { a2dp = null }
        }
    }

    private fun prefs(context: Context) = context.createDeviceProtectedStorageContext()
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getMode(context: Context): Int = prefs(context).getInt(PREF_MODE, MODE_OFF)

    fun setMode(context: Context, value: Int) {
        prefs(context).edit().putInt(PREF_MODE, value).apply()
        val appContext = context.applicationContext
        handler.post { apply(appContext, value) }
    }

    fun start(context: Context) {
        val value = getMode(context)
        if (value != MODE_OFF) {
            val appContext = context.applicationContext
            handler.post { apply(appContext, value) }
        }
    }

    private fun apply(context: Context, value: Int) {
        app = context
        val old = mode
        mode = value
        failed = null
        if (old == MODE_OFF && value != MODE_OFF) register()
        if (old != MODE_OFF && value == MODE_OFF) unregister()
        if (value != MODE_OFF) schedule(DEBOUNCE_MS)
    }

    private fun register() {
        silentSince = SystemClock.elapsedRealtime()
        onPlayers(audio.activePlaybackConfigurations)
        audio.registerAudioPlaybackCallback(playbackCallback, handler)
        audio.addOnModeChangedListener(handler::post, modeListener)
        val filter = IntentFilter().apply {
            addAction(BluetoothA2dp.ACTION_CODEC_CONFIG_CHANGED)
            addAction(BluetoothA2dp.ACTION_ACTIVE_DEVICE_CHANGED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
        }
        app.registerReceiver(receiver, filter, null, handler, Context.RECEIVER_EXPORTED)
        adapter?.getProfileProxy(app, serviceListener, BluetoothProfile.A2DP)
    }

    /** Returns the codec and the mixer to their usual rates. */
    private fun unregister() {
        handler.removeCallbacks(evaluate)
        audio.unregisterAudioPlaybackCallback(playbackCallback)
        audio.removeOnModeChangedListener(modeListener)
        app.unregisterReceiver(receiver)
        val proxy = a2dp
        val device = activeDevice()
        if (proxy != null && device != null) {
            val profile = BluetoothProfiles.load(app, device)
            if (profile.sampleRate == BluetoothProfiles.RATE_AUTO) {
                BluetoothProfiles.apply(proxy, device, profile, true)
            }
            sink(device)?.let { if (mixerHz(it) != HZ_48000) setMixer(it, HZ_48000) }
        }
        proxy?.let { adapter?.closeProfileProxy(BluetoothProfile.A2DP, it) }
        a2dp = null
        trackHz = 0
        switches.clear()
    }

    private fun schedule(delay: Long) {
        handler.removeCallbacks(evaluate)
        handler.postDelayed(evaluate, delay)
    }

    private fun quietFor(ms: Long) {
        quietUntil = maxOf(quietUntil, SystemClock.elapsedRealtime() + ms)
    }

    private fun activeDevice(): BluetoothDevice? =
        adapter?.getActiveDevices(BluetoothProfile.A2DP)?.firstOrNull()

    private fun sink(device: BluetoothDevice): AudioDeviceInfo? =
        audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP && it.address == device.address
        }

    private fun AudioPlaybackConfiguration.onA2dp() = isActive &&
        audioDeviceInfo?.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP

    private fun onPlayers(configs: List<AudioPlaybackConfiguration>) {
        val wasPlaying = players.any { it.onA2dp() }
        players = configs
        if (wasPlaying && configs.none { it.onA2dp() }) {
            silentSince = SystemClock.elapsedRealtime()
        }
    }

    /** 44.1 kHz for its multiples, 48 kHz for everything else. */
    private fun family(hz: Int) = if (hz % 11025 == 0) HZ_44100 else HZ_48000

    private fun family(config: BluetoothCodecConfig) = when (config.sampleRate) {
        BluetoothCodecConfig.SAMPLE_RATE_44100, BluetoothCodecConfig.SAMPLE_RATE_88200,
        BluetoothCodecConfig.SAMPLE_RATE_176400 -> HZ_44100
        else -> HZ_48000
    }

    private fun mixerHz(sink: AudioDeviceInfo): Int =
        audio.getPreferredMixerAttributes(MEDIA, sink)?.format?.sampleRate ?: HZ_48000

    private fun setMixer(sink: AudioDeviceInfo, hz: Int): Boolean {
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .setSampleRate(hz)
            .build()
        val set = audio.setPreferredMixerAttributes(MEDIA, sink,
            AudioMixerAttributes.Builder(format).build())
        return set && mixerHz(sink) == hz
    }

    /** The rate of the music; with several rates at once, the one in use wins. */
    private fun updateTrack(currentHz: Int) {
        val rates = players.filter {
            it.onA2dp() && it.sampleRate > 0 &&
                (it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA ||
                    it.audioAttributes.usage == AudioAttributes.USAGE_GAME)
        }.map { family(it.sampleRate) }
        if (rates.isNotEmpty()) trackHz = if (currentHz in rates) currentHz else rates.first()
    }

    private fun evaluate() {
        if (mode == MODE_OFF) return
        val proxy = a2dp ?: return
        val device = activeDevice() ?: return
        val status = proxy.getCodecStatus(device) ?: return
        val codec = status.codecConfig ?: return
        val sink = sink(device) ?: return
        val codecHz = family(codec)
        updateTrack(codecHz)
        if (trackHz == 0 || audio.mode != AudioManager.MODE_NORMAL) return

        // The mixer always follows the codec, also when the codec cannot follow the track.
        val rateBit = if (trackHz == HZ_44100) BluetoothCodecConfig.SAMPLE_RATE_44100
            else BluetoothCodecConfig.SAMPLE_RATE_48000
        val fixed = BluetoothProfiles.load(app, device).sampleRate != BluetoothProfiles.RATE_AUTO
        val switchCodec = !fixed && codecHz != trackHz &&
            BluetoothProfiles.supportsRate(status, codec.codecType, rateBit)
        val targetHz = if (switchCodec) trackHz else codecHz
        val currentMixerHz = mixerHz(sink)
        if (!switchCodec && currentMixerHz == targetHz) return

        val key = "${device.address} ${codec.codecType} $targetHz"
        if (key == failed) return
        val wait = waitTime()
        if (wait == null) return
        if (wait > 0) {
            schedule(wait)
            return
        }

        Log.i(TAG, "Track $trackHz: codec $codecHz, mixer $currentMixerHz -> $targetHz")
        val started = SystemClock.elapsedRealtime()
        val done = (!switchCodec || setCodec(proxy, device, rateBit)) && setMixer(sink, targetHz)
        val now = SystemClock.elapsedRealtime()
        switches.addLast(now)
        quietFor(SWITCH_QUIET_MS)
        if (done) {
            failed = null
            Log.i(TAG, "Switched in ${now - started} ms")
        } else {
            failed = key
            Log.w(TAG, "Switch failed after ${now - started} ms, back to $HZ_48000")
            if (switchCodec && BluetoothProfiles.supportsRate(status, codec.codecType,
                    BluetoothCodecConfig.SAMPLE_RATE_48000)) {
                setCodec(proxy, device, BluetoothCodecConfig.SAMPLE_RATE_48000)
            }
            setMixer(sink, HZ_48000)
        }
    }

    /** How long to wait before a switch: 0 for now, null for the next event. */
    private fun waitTime(): Long? {
        val now = SystemClock.elapsedRealtime()
        while (switches.isNotEmpty() && now - switches.first() >= MINUTE_MS) switches.removeFirst()
        var at = quietUntil
        switches.lastOrNull()?.let { at = maxOf(at, it + MIN_INTERVAL_MS) }
        if (switches.size >= MAX_PER_MINUTE) at = maxOf(at, switches.first() + MINUTE_MS)
        if (mode == MODE_PAUSE) {
            // The end of the playback is an event.
            if (players.any { it.onA2dp() }) return null
            at = maxOf(at, silentSince + SILENCE_MS)
        }
        return maxOf(at - now, 0L)
    }

    private fun setCodec(proxy: BluetoothA2dp, device: BluetoothDevice, rateBit: Int): Boolean {
        BluetoothProfiles.setRate(proxy, device, rateBit)
        val deadline = SystemClock.elapsedRealtime() + CODEC_TIMEOUT_MS
        while (proxy.getCodecStatus(device)?.codecConfig?.sampleRate != rateBit) {
            if (SystemClock.elapsedRealtime() >= deadline) return false
            SystemClock.sleep(CODEC_POLL_MS)
        }
        SystemClock.sleep(CODEC_SETTLE_MS)
        return true
    }
}

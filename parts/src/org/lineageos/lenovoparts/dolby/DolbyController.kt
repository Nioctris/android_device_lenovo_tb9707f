/*
 * Copyright (C) 2023-24 Paranoid Android
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.dolby

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioManager.AudioPlaybackCallback
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.SystemProperties
import android.util.Log
import kotlin.math.roundToInt
import org.lineageos.lenovoparts.dolby.DolbyConstants.Companion.dlog
import org.lineageos.lenovoparts.dolby.DolbyConstants.DsParam
import org.lineageos.lenovoparts.dolby.headphones.DOLBY_BANDS
import org.lineageos.lenovoparts.dolby.headphones.HeadphoneCurve
import org.lineageos.lenovoparts.dolby.headphones.HeadphoneStore
import org.lineageos.lenovoparts.dolby.headphones.Headphones
import org.lineageos.lenovoparts.R

internal class DolbyController private constructor(
    private val context: Context
) {
    private var dolbyEffect = DolbyAudioEffect(EFFECT_PRIORITY, audioSession = 0)
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(context.mainLooper)

    val headphoneStore = HeadphoneStore(context)

    /** The correction for the headphones that play now; null without one. */
    @Volatile
    private var correction: HeadphoneCurve? = null

    /** Whether the correction keeps the rest of the headphone processing off. */
    @Volatile
    var processingOff = false
        private set

    /** The effect is held off on the current output; the saved [dsOn] is untouched. */
    var bypassed = false
        private set

    /** Whether the effect has the settings that belong to the current output. */
    private var outputApplied = false

    // The correction belongs to one pair of headphones and must not reach another output
    private val outputListener =
        AudioManager.OnDevicesForAttributesChangedListener { _, _ -> onOutputChanged() }

    // Restore current profile on every media session
    private val playbackCallback = object : AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
            val isPlaying = configs.any {
                it.playerState == AudioPlaybackConfiguration.PLAYER_STATE_STARTED
            }
            dlog(TAG, "onPlaybackConfigChanged: isPlaying=$isPlaying")
            if (isPlaying && !bypassed)
                setCurrentProfile()
        }
    }

    // Restore current profile on audio device change
    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>) {
            dlog(TAG, "onAudioDevicesAdded")
            updateBypass()
            if (!bypassed)
                setCurrentProfile()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>) {
            dlog(TAG, "onAudioDevicesRemoved")
            updateBypass()
            if (!bypassed)
                setCurrentProfile()
        }
    }

    private var registerCallbacks = false
        set(value) {
            if (field == value) return
            field = value
            dlog(TAG, "setRegisterCallbacks($value)")
            if (value) {
                audioManager!!.registerAudioPlaybackCallback(playbackCallback, handler)
                audioManager.registerAudioDeviceCallback(audioDeviceCallback, handler)
                audioManager.addOnDevicesForAttributesChangedListener(
                    ATTRIBUTES_MEDIA, context.mainExecutor, outputListener)
            } else {
                audioManager!!.unregisterAudioPlaybackCallback(playbackCallback)
                audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
                audioManager.removeOnDevicesForAttributesChangedListener(outputListener)
            }
        }

    /** Settings that are not per profile: on/off and the current profile. */
    private val mainPrefs
        get() = context.getSharedPreferences(PREFS_MAIN, Context.MODE_PRIVATE)

    private fun profilePrefs(profile: Int) =
        context.getSharedPreferences("$PREFS_PROFILE$profile", Context.MODE_PRIVATE)

    /** Saves a per-profile value; restored at boot by [restoreSettings]. */
    private fun save(profile: Int, key: String, value: Any) {
        profilePrefs(profile).edit().apply {
            when (value) {
                is Boolean -> putBoolean(key, value)
                else -> putString(key, value.toString())
            }
        }.apply()
    }

    /** The user's choice: stays on while the effect is bypassed on Bluetooth. */
    var dsOn: Boolean
        get() =
            (bypassed || dolbyEffect.dsOn).also {
                dlog(TAG, "getDsOn: $it")
            }
        set(value) {
            dlog(TAG, "setDsOn: $value")
            mainPrefs.edit().putBoolean(DolbyConstants.PREF_ENABLE, value).apply()
            turn(value)
            if (value)
                applyOutput()
        }

    /** Whether the effect also processes the sound of Bluetooth A2DP devices. */
    var bluetoothOn: Boolean
        get() = mainPrefs.getBoolean(DolbyConstants.PREF_BLUETOOTH, true)
        set(value) {
            dlog(TAG, "setBluetoothOn: $value")
            mainPrefs.edit().putBoolean(DolbyConstants.PREF_BLUETOOTH, value).apply()
            if (dsOn) {
                registerCallbacks = true
                updateBypass()
            }
        }

    var profile: Int
        get() =
            dolbyEffect.profile.also {
                dlog(TAG, "getProfile: $it")
            }
        set(value) {
            dlog(TAG, "setProfile: $value")
            checkEffect()
            dolbyEffect.profile = value
        }

    init {
        dlog(TAG, "initialized")
    }

    private fun turn(on: Boolean) {
        checkEffect()
        bypassed = on && shouldBypass()
        dolbyEffect.dsOn = on && !bypassed
        registerCallbacks = on
        if (on && !bypassed)
            setCurrentProfile()
    }

    /** True when media plays to an A2DP device, not when one is merely connected. */
    private fun shouldBypass() = !bluetoothOn &&
        audioManager!!.getDevicesForAttributes(ATTRIBUTES_MEDIA).any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
        }

    /** Follows the output while Dolby is on, without changing the saved settings. */
    private fun updateBypass() {
        // A queued callback may still arrive after Dolby was turned off
        if (!registerCallbacks) return
        val bypass = shouldBypass()
        if (bypass == bypassed) return
        dlog(TAG, "updateBypass: $bypass")
        try {
            checkEffect()
            // The settings of the new output come first, so that it never
            // plays with the correction of the headphones
            if (!bypass)
                applyOutput()
            dolbyEffect.dsOn = !bypass
            bypassed = bypass
            if (!bypass) {
                setCurrentProfile()
                outputApplied = false
                applyOutput()
            }
        } catch (e: RuntimeException) {
            // As in applyOutput: tried again with the next change
            Log.e(TAG, "failed to follow the output", e)
        }
    }

    /** Call it when media moves to another output. */
    fun onOutputChanged() {
        updateBypass()
        applyOutput()
    }

    fun onBootCompleted() {
        dlog(TAG, "onBootCompleted")

        // Restore our main settings
        turn(mainPrefs.getBoolean(DolbyConstants.PREF_ENABLE, true))

        profiles
            .forEach { profile ->
                // Reset dolby first to prevent it from loading bad settings
                dolbyEffect.resetProfileSpecificSettings(profile)
                // Now restore our profile-specific settings
                restoreSettings(profile)
            }

        // Finally restore the current profile.
        setCurrentProfile()
        outputApplied = false
        applyOutput()
    }

    private val profiles
        get() = context.resources.getStringArray(R.array.dolby_profile_values).map { it.toInt() }

    /** The headphones that media plays on; null on the speakers. */
    fun currentHeadphones(): Headphones? {
        val output = audioManager!!.getDevicesForAttributes(ATTRIBUTES_MEDIA).firstOrNull()
            ?: return null
        val info = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.type == output.type }
            .let { all -> all.firstOrNull { it.address == output.address } ?: all.firstOrNull() }
        return Headphones.of(output.type, output.address, info?.productName?.toString() ?: "")
    }

    /**
     * Gives the effect the correction of the current headphones, or takes it
     * back. Call it when the output or a setting of [headphoneStore] changes.
     */
    fun applyOutput() {
        val curve = if (headphoneStore.enabled) {
            currentHeadphones()?.let { headphoneStore.curve(it.key) }
        } else null
        dlog(TAG, "applyOutput: ${curve?.model}")
        if (curve == null && correction == null && outputApplied) return
        correction = curve
        processingOff = curve != null && headphoneStore.clean
        try {
            checkEffect()
            for (profile in profiles) {
                writeGains(profile)
                writeProcessing(profile)
            }
            outputApplied = true
        } catch (e: RuntimeException) {
            // This also runs on its own, so it must not bring the process down
            Log.e(TAG, "failed to apply the headphone correction", e)
            outputApplied = false
        }
    }

    /** The gains of the equalizer with the correction on top. */
    private fun writeGains(profile: Int) {
        var gains = getPreset(profile).split(",").map { it.toInt() }
        correction?.let { curve ->
            gains = gains.mapIndexed { i, gain ->
                val tenths = curve.gains[i] - curve.headroom
                (gain + tenths * DolbyConstants.UNITS_PER_DB / 10f).roundToInt()
                    .coerceAtLeast(MIN_GAIN)
            }
        }
        dolbyEffect.setDapParameter(DsParam.GEQ_BAND_GAINS, gains.toIntArray(), profile)
    }

    /** Turns off what would change the corrected sound, or restores the user's choice. */
    private fun writeProcessing(profile: Int) {
        val prefs = profilePrefs(profile)
        if (processingOff) {
            // Once turned off, the effect no longer knows a value that was never saved
            if (!prefs.contains(DolbyConstants.PREF_IEQ))
                save(profile, DolbyConstants.PREF_IEQ, getIeqPreset(profile))
            if (!prefs.contains(DolbyConstants.PREF_HP_VIRTUALIZER))
                save(profile, DolbyConstants.PREF_HP_VIRTUALIZER, getHeadphoneVirtEnabled(profile))
            if (!prefs.contains(DolbyConstants.PREF_BASS))
                save(profile, DolbyConstants.PREF_BASS, getBassEnhancerEnabled(profile))
            dolbyEffect.setDapParameter(DsParam.IEQ_PRESET, 0, profile)
            dolbyEffect.setDapParameter(DsParam.HEADPHONE_VIRTUALIZER, false, profile)
            dolbyEffect.setDapParameter(DsParam.BASS_ENHANCER_ENABLE, false, profile)
            return
        }
        prefs.getString(DolbyConstants.PREF_IEQ, null)?.let {
            dolbyEffect.setDapParameter(DsParam.IEQ_PRESET, it.toInt(), profile)
        }
        if (prefs.contains(DolbyConstants.PREF_HP_VIRTUALIZER))
            dolbyEffect.setDapParameter(DsParam.HEADPHONE_VIRTUALIZER,
                prefs.getBoolean(DolbyConstants.PREF_HP_VIRTUALIZER, false), profile)
        if (prefs.contains(DolbyConstants.PREF_BASS))
            dolbyEffect.setDapParameter(DsParam.BASS_ENHANCER_ENABLE,
                prefs.getBoolean(DolbyConstants.PREF_BASS, false), profile)
    }

    private fun restoreSettings(profile: Int) {
        dlog(TAG, "restoreSettings(profile=$profile)")
        val prefs = profilePrefs(profile)
        setPreset(
            prefs.getString(DolbyConstants.PREF_PRESET, getPreset(profile))!!,
            profile
        )
        setIeqPreset(
            prefs.getString(
                DolbyConstants.PREF_IEQ,
                getIeqPreset(profile).toString()
            )!!.toInt(),
            profile
        )
        setHeadphoneVirtEnabled(
            prefs.getBoolean(DolbyConstants.PREF_HP_VIRTUALIZER, getHeadphoneVirtEnabled(profile)),
            profile
        )
        setSpeakerVirtEnabled(
            prefs.getBoolean(DolbyConstants.PREF_SPK_VIRTUALIZER, getSpeakerVirtEnabled(profile)),
            profile
        )
        setStereoWideningAmount(
            prefs.getString(
                DolbyConstants.PREF_STEREO,
                getStereoWideningAmount(profile).toString()
            )!!.toInt(),
            profile
        )
        setDialogueEnhancerAmount(
            prefs.getString(
                DolbyConstants.PREF_DIALOGUE,
                getDialogueEnhancerAmount(profile).toString()
            )!!.toInt(),
            profile
        )
        setBassEnhancerEnabled(
            prefs.getBoolean(DolbyConstants.PREF_BASS, getBassEnhancerEnabled(profile)),
            profile
        )
        setVolumeLevelerEnabled(
            prefs.getBoolean(DolbyConstants.PREF_VOLUME, getVolumeLevelerEnabled(profile)),
            profile
        )
    }

    private fun checkEffect() {
        if (!dolbyEffect.hasControl()) {
            Log.w(TAG, "lost control, recreating effect")
            dolbyEffect.release()
            dolbyEffect = DolbyAudioEffect(EFFECT_PRIORITY, audioSession = 0)
        }
    }

    private fun setCurrentProfile() {
        dlog(TAG, "setCurrentProfile")
        profile = mainPrefs.getString(DolbyConstants.PREF_PROFILE, "0" /*dynamic*/)!!.toInt()
    }

    /** The profile chosen by the user: applied and kept across boots. */
    fun selectProfile(value: Int) {
        mainPrefs.edit().putString(DolbyConstants.PREF_PROFILE, value.toString()).apply()
        profile = value
    }

    fun getProfileName(): String? {
        val profile = dolbyEffect.profile.toString()
        val profiles = context.resources.getStringArray(R.array.dolby_profile_values)
        val profileIndex = profiles.indexOf(profile)
        dlog(TAG, "getProfileName: profile=$profile index=$profileIndex")
        return if (profileIndex == -1) null else context.resources.getStringArray(
            R.array.dolby_profile_entries
        )[profileIndex]
    }

    fun resetProfileSpecificSettings() {
        dlog(TAG, "resetProfileSpecificSettings")
        checkEffect()
        dolbyEffect.resetProfileSpecificSettings()
        context.deleteSharedPreferences("$PREFS_PROFILE$profile")
        outputApplied = false
        applyOutput()
    }

    /** The user's equalizer, without the correction that the effect has on top. */
    fun getPreset(profile: Int = this.profile): String =
        (profilePrefs(profile).getString(DolbyConstants.PREF_PRESET, null) ?: FLAT).also {
            dlog(TAG, "getPreset: $it")
        }

    fun setPreset(value: String, profile: Int = this.profile) {
        dlog(TAG, "setPreset: $value")
        checkEffect()
        save(profile, DolbyConstants.PREF_PRESET, value)
        writeGains(profile)
    }

    fun getPresetName(): String {
        val presets = context.resources.getStringArray(R.array.dolby_preset_values)
        val presetIndex = presets.indexOf(getPreset())
        return if (presetIndex == -1) {
            context.getString(R.string.dolby_preset_custom)
        } else {
            context.resources.getStringArray(
                R.array.dolby_preset_entries
            )[presetIndex]
        }
    }

    /** The user's choice: the effect may have another value while a correction works. */
    private fun savedOr(profile: Int, key: String, read: () -> Boolean): Boolean {
        val prefs = profilePrefs(profile)
        return if (prefs.contains(key)) prefs.getBoolean(key, false) else read()
    }

    fun getHeadphoneVirtEnabled(profile: Int = this.profile) =
        savedOr(profile, DolbyConstants.PREF_HP_VIRTUALIZER) {
            dolbyEffect.getDapParameterBool(DsParam.HEADPHONE_VIRTUALIZER, profile)
        }.also {
            dlog(TAG, "getHeadphoneVirtEnabled: $it")
        }

    fun setHeadphoneVirtEnabled(value: Boolean, profile: Int = this.profile) {
        dlog(TAG, "setHeadphoneVirtEnabled: $value")
        checkEffect()
        if (!processingOff) dolbyEffect.setDapParameter(DsParam.HEADPHONE_VIRTUALIZER, value, profile)
        save(profile, DolbyConstants.PREF_HP_VIRTUALIZER, value)
    }

    fun getSpeakerVirtEnabled(profile: Int = this.profile) =
        dolbyEffect.getDapParameterBool(DsParam.SPEAKER_VIRTUALIZER, profile).also {
            dlog(TAG, "getSpeakerVirtEnabled: $it")
        }

    fun setSpeakerVirtEnabled(value: Boolean, profile: Int = this.profile) {
        dlog(TAG, "setSpeakerVirtEnabled: $value")
        checkEffect()
        dolbyEffect.setDapParameter(DsParam.SPEAKER_VIRTUALIZER, value, profile)
        save(profile, DolbyConstants.PREF_SPK_VIRTUALIZER, value)
    }

    fun getBassEnhancerEnabled(profile: Int = this.profile) =
        savedOr(profile, DolbyConstants.PREF_BASS) {
            dolbyEffect.getDapParameterBool(DsParam.BASS_ENHANCER_ENABLE, profile)
        }.also {
            dlog(TAG, "getBassEnhancerEnabled: $it")
        }

    fun setBassEnhancerEnabled(value: Boolean, profile: Int = this.profile) {
        dlog(TAG, "setBassEnhancerEnabled: $value")
        checkEffect()
        if (!processingOff) dolbyEffect.setDapParameter(DsParam.BASS_ENHANCER_ENABLE, value, profile)
        save(profile, DolbyConstants.PREF_BASS, value)
    }

    fun getVolumeLevelerEnabled(profile: Int = this.profile) =
        dolbyEffect.getDapParameterBool(DsParam.VOLUME_LEVELER_ENABLE, profile).also {
            dlog(TAG, "getVolumeLevelerEnabled: $it")
        }

    fun setVolumeLevelerEnabled(value: Boolean, profile: Int = this.profile) {
        dlog(TAG, "setVolumeLevelerEnabled: $value")
        checkEffect()
        dolbyEffect.setDapParameter(DsParam.VOLUME_LEVELER_ENABLE, value, profile)
        save(profile, DolbyConstants.PREF_VOLUME, value)
    }

    fun getStereoWideningAmount(profile: Int = this.profile) =
        dolbyEffect.getDapParameterInt(DsParam.STEREO_WIDENING_AMOUNT, profile).also {
            dlog(TAG, "getStereoWideningAmount: $it")
        }

    fun setStereoWideningAmount(value: Int, profile: Int = this.profile) {
        dlog(TAG, "setStereoWideningAmount: $value")
        checkEffect()
        dolbyEffect.setDapParameter(DsParam.STEREO_WIDENING_AMOUNT, value, profile)
        save(profile, DolbyConstants.PREF_STEREO, value)
    }

    fun getDialogueEnhancerAmount(profile: Int = this.profile): Int {
        val enabled = dolbyEffect.getDapParameterBool(DsParam.DIALOGUE_ENHANCER_ENABLE, profile)
        val amount = if (enabled) {
            dolbyEffect.getDapParameterInt(DsParam.DIALOGUE_ENHANCER_AMOUNT, profile)
        } else 0
        dlog(TAG, "getDialogueEnhancerAmount: enabled=$enabled amount=$amount")
        return amount
    }

    fun setDialogueEnhancerAmount(value: Int, profile: Int = this.profile) {
        dlog(TAG, "setDialogueEnhancerAmount: $value")
        checkEffect()
        dolbyEffect.setDapParameter(DsParam.DIALOGUE_ENHANCER_ENABLE, (value > 0), profile)
        dolbyEffect.setDapParameter(DsParam.DIALOGUE_ENHANCER_AMOUNT, value, profile)
        save(profile, DolbyConstants.PREF_DIALOGUE, value)
    }

    fun getIeqPreset(profile: Int = this.profile) =
        (profilePrefs(profile).getString(DolbyConstants.PREF_IEQ, null)?.toInt()
            ?: dolbyEffect.getDapParameterInt(DsParam.IEQ_PRESET, profile)).also {
            dlog(TAG, "getIeqPreset: $it")
        }

    fun setIeqPreset(value: Int, profile: Int = this.profile) {
        dlog(TAG, "setIeqPreset: $value")
        checkEffect()
        if (!processingOff) dolbyEffect.setDapParameter(DsParam.IEQ_PRESET, value, profile)
        save(profile, DolbyConstants.PREF_IEQ, value)
    }

    companion object {
        private const val TAG = "DolbyController"
        private const val EFFECT_PRIORITY = 100
        private val FLAT = List(DOLBY_BANDS.size) { 0 }.joinToString(",")
        /** The lowest gain the effect takes, -36 dB. */
        private const val MIN_GAIN = -576
        private val ATTRIBUTES_MEDIA = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .build()
        const val PREFS_MAIN = "dolby"
        const val PREFS_PROFILE = "dolby_profile_"
        const val PREFS_PRESETS = "dolby_presets"

        @Volatile
        private var instance: DolbyController? = null

        fun getInstance(context: Context) =
            instance ?: synchronized(this) {
                instance ?: DolbyController(context.applicationContext).also { instance = it }
            }

        /**
         * Call it when the process starts. After a crash there is no boot
         * broadcast, and nobody would take a correction back on the speakers.
         */
        fun onProcessStarted(context: Context) {
            if (!SystemProperties.getBoolean("sys.boot_completed", false)) return
            try {
                getInstance(context).onBootCompleted()
            } catch (e: RuntimeException) {
                // Must not crash the process that has just come back
                Log.e(TAG, "failed to restore the settings", e)
            }
        }
    }
}

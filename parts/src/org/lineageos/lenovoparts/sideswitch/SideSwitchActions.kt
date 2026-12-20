/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.sideswitch

import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import android.hardware.SensorPrivacyManager
import android.media.AudioManager
import android.os.UserHandle
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import org.lineageos.lenovoparts.R
import org.lineageos.lenovoparts.charging.BypassCharging
import org.lineageos.lenovoparts.display.RefreshRate
import org.lineageos.lenovoparts.overlay.StatsOverlay
import org.lineageos.lenovoparts.perf.PerfProfile

/**
 * What the side switch does, run in the LenovoParts process (the key
 * handler in system_server forwards the switch position here).
 *
 * Switching on remembers the state each action changes; switching off
 * puts back exactly that state, not a fixed "off". The snapshot belongs to
 * the action that took it, so changing the action while the switch is on
 * still restores the right things.
 */
object SideSwitchActions {
    private const val TAG = "SideSwitchActions"
    private const val PREFS = "side_switch"
    private const val KEY_ACTIVE = "active_action"

    // Game mode parts (SideSwitch.SETTING_GAME bitmask)
    const val GAME_PERF = 1
    const val GAME_DND = 2
    const val GAME_120HZ = 4
    const val GAME_OVERLAY = 8
    const val GAME_BYPASS = 16
    const val GAME_DEFAULT = GAME_PERF or GAME_DND or GAME_120HZ or GAME_OVERLAY

    private const val MIN_REFRESH = "min_refresh_rate"
    private const val PEAK_REFRESH = "peak_refresh_rate"
    private const val HIGH_HZ = 120f

    private fun prefs(context: Context): SharedPreferences =
        context.createDeviceProtectedStorageContext()
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun apply(context: Context, on: Boolean) {
        val prefs = prefs(context)
        val active = prefs.getString(KEY_ACTIVE, null)
        try {
            if (on) {
                // A second "on" (or a reboot with the switch on) keeps the
                // first snapshot: it holds the state from before the switch.
                if (active != null) return
                val action = SideSwitch.getAction(context.contentResolver)
                val edit = prefs.edit().putString(KEY_ACTIVE, action)
                val message = switchOn(context, action, edit) ?: return
                edit.commit()
                feedback(context, message)
            } else {
                if (active == null) {
                    // Nothing remembered: the stateless actions still turn off.
                    val action = SideSwitch.getAction(context.contentResolver)
                    switchOff(context, action, prefs)?.let { feedback(context, it) }
                    return
                }
                val message = switchOff(context, active, prefs)
                prefs.edit().clear().commit()
                message?.let { feedback(context, it) }
            }
        } catch (e: RuntimeException) {
            Log.e(TAG, "side switch ${if (on) "on" else "off"} failed", e)
        }
    }

    /** Returns the message to show, or null when the action does nothing. */
    private fun switchOn(context: Context, action: String, edit: SharedPreferences.Editor): Int? {
        val cr = context.contentResolver
        return when (action) {
            SideSwitch.ACTION_ROTATION_LOCK -> {
                setRotationLocked(context, true)
                R.string.side_switch_msg_rotation_on
            }
            SideSwitch.ACTION_DND -> {
                edit.putInt("zen", zen(context))
                setZen(context, Settings.Global.ZEN_MODE_IMPORTANT_INTERRUPTIONS)
                R.string.side_switch_msg_dnd_on
            }
            SideSwitch.ACTION_RINGER -> {
                val audio = context.getSystemService(AudioManager::class.java)!!
                edit.putInt("ringer", audio.ringerModeInternal)
                val vibrate = SideSwitch.ringerVibrate(cr)
                audio.ringerModeInternal =
                    if (vibrate) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_SILENT
                if (vibrate) R.string.side_switch_msg_vibrate else R.string.side_switch_msg_silent
            }
            SideSwitch.ACTION_PERF -> {
                edit.putString("perf", PerfProfile.get(cr))
                PerfProfile.set(context, SideSwitch.perfProfile(cr))
                if (SideSwitch.perfProfile(cr) == PerfProfile.POWERSAVE)
                    R.string.side_switch_msg_powersave else R.string.side_switch_msg_performance
            }
            SideSwitch.ACTION_GAME -> {
                val parts = SideSwitch.gameParts(cr)
                edit.putInt("game", parts)
                if (parts and GAME_PERF != 0) {
                    edit.putString("perf", PerfProfile.get(cr))
                    PerfProfile.set(context, PerfProfile.PERFORMANCE)
                }
                if (parts and GAME_DND != 0) {
                    edit.putInt("zen", zen(context))
                    setZen(context, Settings.Global.ZEN_MODE_IMPORTANT_INTERRUPTIONS)
                }
                if (parts and GAME_120HZ != 0) {
                    edit.putString("min_hz", Settings.System.getString(cr, MIN_REFRESH))
                    edit.putString("peak_hz", Settings.System.getString(cr, PEAK_REFRESH))
                    Settings.System.putFloat(cr, MIN_REFRESH, HIGH_HZ)
                    Settings.System.putFloat(cr, PEAK_REFRESH, HIGH_HZ)
                }
                if (parts and GAME_OVERLAY != 0) {
                    edit.putBoolean("overlay", StatsOverlay.isEnabled(context))
                    StatsOverlay.setEnabled(context, true)
                }
                if (parts and GAME_BYPASS != 0) {
                    edit.putBoolean("bypass", BypassCharging.isEnabled(cr))
                    BypassCharging.setEnabled(context, true)
                }
                R.string.side_switch_msg_game_on
            }
            SideSwitch.ACTION_MIC -> {
                val privacy = context.getSystemService(SensorPrivacyManager::class.java)!!
                edit.putBoolean("mic", micBlocked(privacy))
                privacy.setSensorPrivacy(SensorPrivacyManager.Sensors.MICROPHONE, true)
                R.string.side_switch_msg_mic_off
            }
            else -> null
        }
    }

    private fun switchOff(context: Context, action: String, prefs: SharedPreferences): Int? {
        val cr = context.contentResolver
        return when (action) {
            SideSwitch.ACTION_ROTATION_LOCK -> {
                setRotationLocked(context, false)
                R.string.side_switch_msg_rotation_off
            }
            SideSwitch.ACTION_DND -> {
                setZen(context, prefs.getInt("zen", Settings.Global.ZEN_MODE_OFF))
                R.string.side_switch_msg_dnd_off
            }
            SideSwitch.ACTION_RINGER -> {
                val audio = context.getSystemService(AudioManager::class.java)!!
                audio.ringerModeInternal = prefs.getInt("ringer", AudioManager.RINGER_MODE_NORMAL)
                R.string.side_switch_msg_ringer_on
            }
            SideSwitch.ACTION_PERF -> {
                PerfProfile.set(context, prefs.getString("perf", PerfProfile.BALANCED))
                R.string.side_switch_msg_perf_restored
            }
            SideSwitch.ACTION_GAME -> {
                // Only the parts this snapshot changed.
                val parts = prefs.getInt("game", 0)
                if (parts and GAME_PERF != 0)
                    PerfProfile.set(context, prefs.getString("perf", PerfProfile.BALANCED))
                if (parts and GAME_DND != 0)
                    setZen(context, prefs.getInt("zen", Settings.Global.ZEN_MODE_OFF))
                if (parts and GAME_120HZ != 0) {
                    Settings.System.putString(cr, MIN_REFRESH, prefs.getString("min_hz", null))
                    Settings.System.putString(cr, PEAK_REFRESH, prefs.getString("peak_hz", null))
                    RefreshRate.restore(context)
                }
                if (parts and GAME_OVERLAY != 0)
                    StatsOverlay.setEnabled(context, prefs.getBoolean("overlay", false))
                if (parts and GAME_BYPASS != 0)
                    BypassCharging.setEnabled(context, prefs.getBoolean("bypass", false))
                R.string.side_switch_msg_game_off
            }
            SideSwitch.ACTION_MIC -> {
                val privacy = context.getSystemService(SensorPrivacyManager::class.java)!!
                privacy.setSensorPrivacy(SensorPrivacyManager.Sensors.MICROPHONE,
                    prefs.getBoolean("mic", false))
                R.string.side_switch_msg_mic_on
            }
            else -> null
        }
    }

    private fun micBlocked(privacy: SensorPrivacyManager) =
        privacy.isSensorPrivacyEnabled(SensorPrivacyManager.TOGGLE_TYPE_SOFTWARE,
            SensorPrivacyManager.Sensors.MICROPHONE)

    private fun setRotationLocked(context: Context, locked: Boolean) {
        Settings.System.putIntForUser(context.contentResolver,
            Settings.System.ACCELEROMETER_ROTATION, if (locked) 0 else 1, UserHandle.USER_CURRENT)
    }

    private fun zen(context: Context) =
        context.getSystemService(NotificationManager::class.java)!!.zenMode

    private fun setZen(context: Context, mode: Int) {
        context.getSystemService(NotificationManager::class.java)!!.setZenMode(mode, null, TAG)
    }

    private fun feedback(context: Context, message: Int) {
        context.getSystemService(Vibrator::class.java)
            ?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}

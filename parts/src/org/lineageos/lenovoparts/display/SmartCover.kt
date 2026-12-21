/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.display

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.os.SystemClock

/**
 * Magnetic cover: sleep when it closes, wake when it opens.
 * The tablet has no lid switch in the kernel; the cover is a hall effect
 * sensor on the sensor hub (ah1902) that reports 0 for closed and 1 for open.
 */
object SmartCover : SensorEventListener {
    private const val SENSOR_TYPE = "qti.sensor.hall_effect"
    private const val PREFS = "smart_cover"
    private const val KEY_ENABLED = "enabled"
    private const val UNKNOWN = -1
    private const val CLOSED = 0
    private const val OPEN = 1

    private var appContext: Context? = null
    private var registered = false
    private var last = UNKNOWN

    private fun prefs(context: Context) = context.createDeviceProtectedStorageContext()
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        start(context)
    }

    /** Follow the setting: listen to the cover or stop listening. */
    @Synchronized
    fun start(context: Context) {
        val app = context.applicationContext
        val sensors = app.getSystemService(SensorManager::class.java) ?: return
        val enabled = isEnabled(app)
        if (enabled && !registered) {
            val sensor = sensors.getSensorList(Sensor.TYPE_ALL).firstOrNull {
                it.stringType == SENSOR_TYPE && it.isWakeUpSensor
            } ?: return
            appContext = app
            last = UNKNOWN
            registered = sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        } else if (!enabled && registered) {
            sensors.unregisterListener(this)
            registered = false
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val state = if (event.values[0] < 0.5f) CLOSED else OPEN
        val before = last
        last = state
        // The first report after registering is the current state, not a change.
        if (before == UNKNOWN || before == state) return
        val power = appContext?.getSystemService(PowerManager::class.java) ?: return
        val now = SystemClock.uptimeMillis()
        if (state == CLOSED) {
            power.goToSleep(now, PowerManager.GO_TO_SLEEP_REASON_LID_SWITCH, 0)
        } else {
            power.wakeUp(now, PowerManager.WAKE_REASON_LID, "lenovoparts:cover")
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

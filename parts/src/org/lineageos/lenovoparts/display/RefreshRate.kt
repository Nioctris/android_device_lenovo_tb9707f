/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.display

import android.content.Context
import android.provider.Settings

/**
 * Panel refresh rate, kept in the platform's minimum and peak settings.
 * [adaptive]: drop from 120 Hz when the image does not change, to 60 Hz or,
 * with [deepIdle], to 30 Hz. Some panels flicker at 30 Hz, so it is opt-in.
 */
data class RefreshRate(val high: Boolean, val adaptive: Boolean, val deepIdle: Boolean) {

    fun write(context: Context) {
        val cr = context.contentResolver
        val min = when {
            !high -> LOW
            !adaptive -> HIGH
            deepIdle -> IDLE
            else -> LOW
        }
        Settings.System.putFloat(cr, MIN_SETTING, min)
        Settings.System.putFloat(cr, PEAK_SETTING, if (high) HIGH else LOW)
    }

    companion object {
        const val MIN_SETTING = "min_refresh_rate"
        const val PEAK_SETTING = "peak_refresh_rate"

        private const val HIGH = 120f
        private const val LOW = 60f
        /* Lowest rate the panel's touch controller has a scan table for. */
        private const val IDLE = 30f

        private const val PREFS = "refresh_rate"
        private const val KEY_MIGRATED = "idle_opt_in_migrated"

        fun read(context: Context): RefreshRate {
            val cr = context.contentResolver
            val peak = Settings.System.getFloat(cr, PEAK_SETTING, HIGH)
            val min = Settings.System.getFloat(cr, MIN_SETTING, LOW)
            val high = peak > LOW + 1f
            val adaptive = high && min < HIGH - 1f
            return RefreshRate(high, adaptive, adaptive && min < LOW - 1f)
        }

        /**
         * An unset minimum lets the panel go down to 30 Hz, so set it to 60 Hz.
         * Builds before 30 Hz became opt-in also stored 30 for "adaptive":
         * raise that once, later a stored 30 is the user's choice.
         */
        @JvmStatic
        fun restore(context: Context) {
            val cr = context.contentResolver
            val prefs = context.createDeviceProtectedStorageContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val min = Settings.System.getFloat(cr, MIN_SETTING, 0f)
            val migrated = prefs.getBoolean(KEY_MIGRATED, false)
            if (min < IDLE || (!migrated && min < LOW)) {
                Settings.System.putFloat(cr, MIN_SETTING, LOW)
            }
            if (!migrated) prefs.edit().putBoolean(KEY_MIGRATED, true).apply()
        }
    }
}

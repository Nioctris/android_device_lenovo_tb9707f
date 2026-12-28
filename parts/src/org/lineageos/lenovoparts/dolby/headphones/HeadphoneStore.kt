/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.dolby.headphones

import android.content.Context
import android.media.AudioDeviceInfo

/** A pair of headphones as the tablet knows it, e.g. by its Bluetooth address. */
data class Headphones(val key: String, val name: String, val wired: Boolean) {

    companion object {
        private val WIRED = setOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET)
        private val USB = setOf(AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE)
        private val BLUETOOTH = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_HEARING_AID)

        /**
         * Null for the speakers, HDMI and the like. The jack does not tell what
         * is plugged in, so all wired headphones are one pair without a name.
         */
        fun of(type: Int, address: String, product: String): Headphones? = when (type) {
            in WIRED -> Headphones("wired", "", wired = true)
            // The address of a USB device is a card number that changes.
            in USB -> Headphones("usb:$product", product, wired = true)
            in BLUETOOTH -> Headphones("bt:$address", product, wired = false)
            else -> null
        }
    }
}

/** Which correction belongs to which headphones. */
class HeadphoneStore(context: Context) {

    private val prefs = context.getSharedPreferences("dolby_headphones", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(ENABLED, true)
        set(value) = prefs.edit().putBoolean(ENABLED, value).apply()

    /** Whether the rest of the Dolby processing stays off while a correction works. */
    var clean: Boolean
        get() = prefs.getBoolean(CLEAN, true)
        set(value) = prefs.edit().putBoolean(CLEAN, value).apply()

    val all: Map<Headphones, HeadphoneCurve>
        get() = prefs.all.keys.filter { it.startsWith(PAIR) }.sorted()
            .mapNotNull { read(it.removePrefix(PAIR)) }.toMap()

    fun curve(key: String): HeadphoneCurve? = read(key)?.second

    /** Null takes the correction away. */
    fun setCurve(headphones: Headphones, curve: HeadphoneCurve?) {
        val key = PAIR + headphones.key
        if (curve == null) {
            prefs.edit().remove(key).apply()
            return
        }
        val fields = listOf(headphones.name, if (headphones.wired) "1" else "0", curve.model,
            curve.source, curve.gains.joinToString(","))
        prefs.edit().putString(key,
            fields.joinToString("\t") { it.replace('\t', ' ') }).apply()
    }

    private fun read(key: String): Pair<Headphones, HeadphoneCurve>? {
        val fields = prefs.getString(PAIR + key, null)?.split('\t') ?: return null
        if (fields.size != 5) return null
        val gains = HeadphoneCurve.parseGains(fields[4]) ?: return null
        return Headphones(key, fields[0], fields[1] == "1") to
            HeadphoneCurve(fields[2], fields[3], gains)
    }

    private companion object {
        const val ENABLED = "enabled"
        const val CLEAN = "clean"
        const val PAIR = "pair_"
    }
}

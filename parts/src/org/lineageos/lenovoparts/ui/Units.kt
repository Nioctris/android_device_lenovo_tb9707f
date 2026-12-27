/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.ui

import android.content.Context
import java.util.Locale
import org.lineageos.lenovoparts.R

const val NO_VALUE = "—"

/** Numbers with their unit in the language of the user. */
object Units {
    fun watts(context: Context, w: Double) = unit(context, R.string.unit_w, "%.1f", w)
    fun signedWatts(context: Context, w: Double) = unit(context, R.string.unit_w, "%+.1f", w)
    fun amps(context: Context, ua: Long) = micro(context, R.string.unit_a, "%.2f", ua)
    fun signedAmps(context: Context, ua: Long) = micro(context, R.string.unit_a, "%+.2f", ua)
    fun volts(context: Context, uv: Long) = micro(context, R.string.unit_v, "%.2f", uv)
    fun celsius(context: Context, c: Float) =
        unit(context, R.string.unit_celsius, "%.1f", c.toDouble())
    fun ghz(context: Context, hz: Long) =
        if (hz <= 0) NO_VALUE else unit(context, R.string.unit_ghz, "%.2f", hz / 1e9)
    fun mhz(context: Context, hz: Long) =
        if (hz <= 0) NO_VALUE else unit(context, R.string.unit_mhz, "%.0f", hz / 1e6)
    fun gigabytes(context: Context, kb: Long) =
        unit(context, R.string.unit_gb, "%.1f", kb / 1048576.0)
    fun kbps(context: Context, value: Long): String =
        context.getString(R.string.unit_kbps, value.toString())

    /** A number without needless zeros: 44.1, but 48. */
    fun short(v: Double): String =
        String.format(Locale.getDefault(), if (v % 1.0 == 0.0) "%.0f" else "%.1f", v)

    private fun micro(context: Context, id: Int, format: String, v: Long) =
        if (v == Long.MIN_VALUE) NO_VALUE else unit(context, id, format, v / 1e6)

    private fun unit(context: Context, id: Int, format: String, v: Double): String =
        if (v.isNaN()) NO_VALUE
        else context.getString(id,
            String.format(Locale.getDefault(), format, v).replace('-', '−'))
}

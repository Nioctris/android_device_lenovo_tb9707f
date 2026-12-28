/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.dolby.headphones

import kotlin.math.roundToInt
import kotlin.math.sqrt

/** The centers of the 20 bands of the Dolby equalizer in Hz, as in dax-default.xml. */
val DOLBY_BANDS = intArrayOf(47, 141, 234, 328, 469, 656, 844, 1031, 1313, 1688, 2250, 3000,
    3750, 4688, 5813, 7125, 9000, 11250, 13875, 19688)

/**
 * What corrects the sound of a headphone model: [gains] of the [DOLBY_BANDS]
 * in tenths of a dB around their average. [source] is who measured the model.
 */
data class HeadphoneCurve(val model: String, val source: String, val gains: List<Int>) {

    /** Tenths of a dB the sound has to go down so that no band is raised above full scale. */
    val headroom get() = maxOf(0, gains.max())

    companion object {
        /** No sane correction has more; keeps a broken file away from the ears. */
        private const val MAX_FILE_GAIN = 40.0

        fun parseGains(text: String): List<Int>? =
            text.split(',').mapNotNull { it.toIntOrNull() }.takeIf { it.size == DOLBY_BANDS.size }

        /**
         * Reads a GraphicEQ.txt of AutoEq ("GraphicEQ: 20 -7.5; 21 -7.6; ...").
         * Each band gets the average of the points nearest to it, as in
         * tools/autoeq/update.py. Null if [text] is something else.
         */
        fun fromGraphicEq(model: String, text: String): HeadphoneCurve? {
            val line = text.lineSequence().map { it.trim().removePrefix("\uFEFF") }
                .firstOrNull { it.startsWith("GraphicEQ:", ignoreCase = true) } ?: return null
            val points = line.substringAfter(':').split(';').filter { it.isNotBlank() }.map {
                val parts = it.trim().split(Regex("\\s+"))
                val freq = parts[0].toDoubleOrNull()
                val gain = parts.getOrNull(1)?.toDoubleOrNull()
                if (parts.size != 2 || freq == null || gain == null || !(freq > 0) ||
                    !(gain in -MAX_FILE_GAIN..MAX_FILE_GAIN)) return null
                freq to gain
            }.sortedBy { it.first }
            if (points.size < 2) return null
            val bands = DOLBY_BANDS.indices.map { i ->
                val low = if (i == 0) 0.0 else border(i - 1)
                val high = if (i == DOLBY_BANDS.lastIndex) Double.MAX_VALUE else border(i)
                val inside = points.filter { it.first >= low && it.first < high }
                if (inside.isEmpty()) between(points, DOLBY_BANDS[i].toDouble())
                else inside.sumOf { it.second } / inside.size
            }
            val average = bands.average()
            return HeadphoneCurve(model, "", bands.map { ((it - average) * 10).roundToInt() })
        }

        /** Where band [i] ends and the next one begins. */
        private fun border(i: Int) = sqrt(DOLBY_BANDS[i].toDouble() * DOLBY_BANDS[i + 1])

        private fun between(points: List<Pair<Double, Double>>, freq: Double): Double {
            val next = points.indexOfFirst { it.first >= freq }
            if (next == -1) return points.last().second
            if (next == 0) return points.first().second
            val (f0, g0) = points[next - 1]
            val (f1, g1) = points[next]
            return g0 + (g1 - g0) * (freq - f0) / (f1 - f0)
        }
    }
}

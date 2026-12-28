/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.dolby.headphones

import android.content.Context
import org.lineageos.lenovoparts.R

/** The models of AutoEq (https://github.com/jaakkopasanen/AutoEq), sorted by name. */
class HeadphoneModels(val all: List<HeadphoneCurve>) {

    private val keys = all.map { key(it.model) }

    /** The models with every word of [query]; "wh1000" finds "WH-1000XM5". */
    fun search(query: String): List<HeadphoneCurve> {
        val words = query.split(' ').map(::key).filter { it.isNotEmpty() }
        if (words.isEmpty()) return all
        return all.filterIndexed { i, _ -> words.all { it in keys[i] } }
    }

    companion object {
        /** Letters and digits only: hyphens and spaces are written in many ways. */
        private fun key(text: String) =
            text.lowercase().filter { it.isLetterOrDigit() || it == '+' }

        /** Reads the 6000 lines; not for the main thread. */
        fun load(context: Context) = HeadphoneModels(
            context.resources.openRawResource(R.raw.autoeq).bufferedReader().useLines { lines ->
                lines.mapNotNull { line ->
                    val (model, source, gains) = line.split('\t').takeIf { it.size == 3 }
                        ?: return@mapNotNull null
                    HeadphoneCurve.parseGains(gains)?.let { HeadphoneCurve(model, source, it) }
                }.toList()
            })
    }
}

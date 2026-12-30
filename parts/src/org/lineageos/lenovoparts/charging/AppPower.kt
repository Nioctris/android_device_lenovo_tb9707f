/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.charging

import android.app.ActivityManager
import android.app.ActivityTaskManager
import android.app.TaskStackListener
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.PowerManager
import android.os.UserManager
import android.util.Log
import java.time.LocalDate

/**
 * What the whole tablet draws from the battery while an app is in front, for the last
 * [DAYS] days. It counts only with the screen on and no charger, and stays on the tablet.
 */
object AppPower {
    private const val TAG = "AppPower"
    private const val PREFS = "app_power"
    const val DAYS = 7
    /** An app in front for less than this is not listed. */
    private const val MIN_MS = 60_000L
    private const val SAVE_MS = 5 * 60_000L
    /** Without a word from the system the app in front is asked for this often. */
    private const val ASK_MS = 10_000L
    /** Between two samples further apart than this the tablet was asleep. */
    private const val MAX_STEP_MS = 2000L

    class Use(var ms: Long = 0, var joules: Double = 0.0)

    /** Time in front and the mean draw meanwhile. */
    class Total(val packageName: String, val ms: Long, val watts: Double)

    /** By day (days since 1970) and package. */
    private val days = HashMap<Long, HashMap<String, Use>>()
    private lateinit var app: Context
    private var prefs: SharedPreferences? = null

    @Volatile private var screenOn = true
    @Volatile private var moved = true
    private var front: String? = null
    private var askedAt = 0L
    private var lastTime = 0L
    private var savedAt = 0L
    private var unsaved = false

    fun start(context: Context) {
        app = context.applicationContext
        screenOn = app.getSystemService(PowerManager::class.java).isInteractive
        app.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                screenOn = intent.action == Intent.ACTION_SCREEN_ON
            }
        }, IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON) },
            Context.RECEIVER_NOT_EXPORTED)
        try {
            ActivityTaskManager.getService().registerTaskStackListener(
                object : TaskStackListener() {
                    override fun onTaskStackChanged() { moved = true }
                    override fun onTaskFocusChanged(taskId: Int, focused: Boolean) { moved = true }
                    override fun onTaskMovedToFront(info: ActivityManager.RunningTaskInfo) {
                        moved = true
                    }
                })
        } catch (e: Exception) {
            Log.w(TAG, "No task stack listener", e)
        }
    }

    /** One sample of the battery power, from the thread of the monitor. */
    @Synchronized
    fun add(time: Long, watts: Double) {
        val step = time - lastTime
        lastTime = time
        if (!screenOn) {
            if (unsaved) save(time)
            return
        }
        if (step !in 1..MAX_STEP_MS || !(watts < 0) || PowerStats.isPlugged() || !load()) return
        if (moved || time - askedAt >= ASK_MS) {
            moved = false
            askedAt = time
            front = frontApp()
        }
        val name = front ?: return
        val day = days.getOrPut(LocalDate.now().toEpochDay()) { HashMap() }
        day.getOrPut(name) { Use() }.apply {
            ms += step
            joules -= watts * step / 1000
        }
        unsaved = true
        if (time - savedAt >= SAVE_MS) save(time)
    }

    /** The longest in front first. */
    @Synchronized
    fun totals(): List<Total> {
        if (!load()) return emptyList()
        val oldest = LocalDate.now().toEpochDay() - DAYS
        val sums = HashMap<String, Use>()
        for ((day, uses) in days) if (day > oldest) for ((name, use) in uses) {
            sums.getOrPut(name) { Use() }.apply {
                ms += use.ms
                joules += use.joules
            }
        }
        return sums.filter { it.value.ms >= MIN_MS }
            .map { (name, use) -> Total(name, use.ms, use.joules * 1000 / use.ms) }
            .sortedByDescending { it.ms }
    }

    @Synchronized
    fun clear() {
        days.clear()
        unsaved = false
        prefs?.edit()?.clear()?.apply()
    }

    private fun frontApp(): String? = try {
        ActivityTaskManager.getService().focusedRootTaskInfo?.topActivity?.packageName
    } catch (e: Exception) {
        Log.w(TAG, "No focused task", e)
        null
    }

    /** The list is private, so it lies in the storage that opens with the first unlock. */
    private fun load(): Boolean {
        if (prefs != null) return true
        if (!app.getSystemService(UserManager::class.java).isUserUnlocked) return false
        val stored = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        for ((key, value) in stored.all) {
            val day = key.substringBefore('/').toLongOrNull() ?: continue
            val numbers = (value as? String)?.split(' ') ?: continue
            val ms = numbers.getOrNull(0)?.toLongOrNull() ?: continue
            val joules = numbers.getOrNull(1)?.toDoubleOrNull() ?: continue
            days.getOrPut(day) { HashMap() }[key.substringAfter('/')] = Use(ms, joules)
        }
        prefs = stored
        return true
    }

    private fun save(time: Long) {
        val stored = prefs ?: return
        savedAt = time
        unsaved = false
        val oldest = LocalDate.now().toEpochDay() - DAYS
        days.keys.removeAll { it <= oldest }
        val edit = stored.edit().clear()
        for ((day, uses) in days) for ((name, use) in uses) {
            edit.putString("$day/$name", "${use.ms} ${use.joules}")
        }
        edit.apply()
    }
}

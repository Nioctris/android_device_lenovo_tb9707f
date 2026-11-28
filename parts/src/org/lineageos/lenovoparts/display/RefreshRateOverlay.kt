/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.display

import android.content.Context
import android.os.Parcel
import android.os.RemoteException
import android.os.ServiceManager
import android.provider.Settings

/**
 * SurfaceFlinger's refresh rate counter, the same switch as in the
 * developer options. SurfaceFlinger forgets it on reboot, so the choice
 * is kept in a setting and applied again at boot.
 */
object RefreshRateOverlay {
    private const val SETTING = "lenovo_show_refresh_rate"
    private const val INTERFACE = "android.ui.ISurfaceComposer"
    private const val CODE = 1034
    private const val OFF = 0
    private const val ON = 1
    private const val QUERY = 2

    /** Whether the counter is on screen now. */
    fun isShown(): Boolean {
        val flinger = ServiceManager.getService("SurfaceFlinger") ?: return false
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(INTERFACE)
            data.writeInt(QUERY)
            flinger.transact(CODE, data, reply, 0)
            reply.readBoolean()
        } catch (e: RemoteException) {
            false
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    fun set(context: Context, show: Boolean) {
        Settings.System.putInt(context.contentResolver, SETTING, if (show) 1 else 0)
        apply(show)
    }

    @JvmStatic
    fun restore(context: Context) {
        if (Settings.System.getInt(context.contentResolver, SETTING, 0) == 1) {
            apply(true)
        }
    }

    private fun apply(show: Boolean) {
        val flinger = ServiceManager.getService("SurfaceFlinger") ?: return
        val data = Parcel.obtain()
        try {
            data.writeInterfaceToken(INTERFACE)
            data.writeInt(if (show) ON else OFF)
            flinger.transact(CODE, data, null, 0)
        } catch (e: RemoteException) {
            // SurfaceFlinger is gone; nothing to show the counter on
        } finally {
            data.recycle()
        }
    }
}

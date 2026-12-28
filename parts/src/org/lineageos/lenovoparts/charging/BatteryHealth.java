/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.charging;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The full battery capacity: the charge at which charging last completed.
 *
 * The kernel measures it and derives the battery level from it, because the
 * full capacity of the BQ27541 itself is wrong with a charger connected. The
 * kernel forgets the value on a reboot, so it is stored here and restored.
 */
public final class BatteryHealth {

    private static final String NODE = "/sys/class/power_supply/battery/charge_full_measured";

    private static final String PREFS = "battery_health";
    private static final String KEY_FULL = "full_uah";

    private BatteryHealth() {}

    /** Keeps the value over reboots; called once, from the persistent process. */
    public static void start(Context context) {
        Context app = context.getApplicationContext();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        // Sticky: the first broadcast comes at once and restores the value.
        app.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                executor.execute(() -> sync(app));
            }
        }, new IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_NOT_EXPORTED);
    }

    /** The full capacity in µAh, or 0 before the first completed charge. */
    public static long getFullUah(Context context) {
        return prefs(context).getLong(KEY_FULL, 0);
    }

    private static void sync(Context context) {
        long measured = org.lineageos.lenovoparts.Sysfs.readLong(NODE);
        if (measured < 0) {
            return; // a kernel without the node
        }
        long stored = getFullUah(context);
        if (measured == 0 && stored > 0) {
            Sysfs.write(NODE, Long.toString(stored));
        } else if (measured > 0 && measured != stored) {
            // Earlier versions kept other readings in the same file.
            prefs(context).edit().clear().putLong(KEY_FULL, measured).apply();
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.createDeviceProtectedStorageContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}

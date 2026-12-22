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

import org.lineageos.lenovoparts.Sysfs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class BatteryHealth {

    private static final String GAUGE = "/sys/class/power_supply/bq27541-0/";
    private static final Sysfs.Node FULL_AVAILABLE =
            new Sysfs.Node(GAUGE + "charge_full_available");
    private static final Sysfs.Node CYCLES = new Sysfs.Node(GAUGE + "cycle_count");
    private static final Sysfs.Node DESIGN = new Sysfs.Node(GAUGE + "charge_full_design");

    private static final String PREFS = "battery_health";
    private static final String KEY_SNAPSHOTS = "snapshots";
    private static final int CYCLE_STEP = 2;
    private static final int AVERAGED = 3;
    private static final int KEPT = 5;

    public static final class Estimate {
        public final long uah;
        public final long designUah;
        public final int percent;
        public final int cycle;

        Estimate(long uah, long designUah, int percent, int cycle) {
            this.uah = uah;
            this.designUah = designUah;
            this.percent = percent;
            this.cycle = cycle;
        }
    }

    private BatteryHealth() {}

    public static void start(Context context) {
        Context app = context.getApplicationContext();
        app.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                PendingResult result = goAsync();
                new Thread(() -> {
                    snapshot(app, false);
                    result.finish();
                }).start();
            }
        }, new IntentFilter(Intent.ACTION_POWER_DISCONNECTED), Context.RECEIVER_NOT_EXPORTED);
        new Thread(() -> snapshot(app, true)).start();
    }

    public static Estimate get(Context context) {
        long[][] snapshots = load(prefs(context));
        long designUah = DESIGN.readLong();
        if (snapshots.length == 0 || designUah <= 0) {
            return null;
        }
        long[] values;
        if (snapshots.length >= KEPT) {
            long[] last = new long[KEPT];
            for (int i = 0; i < KEPT; i++) {
                last[i] = snapshots[snapshots.length - KEPT + i][1];
            }
            Arrays.sort(last);
            values = Arrays.copyOfRange(last, 1, KEPT - 1);
        } else {
            int n = Math.min(AVERAGED, snapshots.length);
            values = new long[n];
            for (int i = 0; i < n; i++) {
                values[i] = snapshots[snapshots.length - n + i][1];
            }
        }
        long sum = 0;
        for (long v : values) {
            sum += v;
        }
        long uah = sum / values.length;
        int percent = (int) Math.min(100, Math.round(100.0 * uah / designUah));
        return new Estimate(uah, designUah, percent, (int) snapshots[snapshots.length - 1][0]);
    }

    private static synchronized void snapshot(Context context, boolean onlyIfEmpty) {
        long uah = FULL_AVAILABLE.readLong();
        long cycle = CYCLES.readLong();
        long designUah = DESIGN.readLong();
        if (cycle < 0 || designUah <= 0
                || uah < designUah * 3 / 10 || uah > designUah * 13 / 10) {
            return;
        }
        SharedPreferences prefs = prefs(context);
        long[][] snapshots = load(prefs);
        if (snapshots.length > 0 && cycle < snapshots[snapshots.length - 1][0]) {
            snapshots = new long[0][];
        }
        if (snapshots.length > 0) {
            if (onlyIfEmpty || cycle < snapshots[snapshots.length - 1][0] + CYCLE_STEP) {
                return;
            }
        }
        List<String> kept = new ArrayList<>();
        for (int i = Math.max(0, snapshots.length - KEPT + 1); i < snapshots.length; i++) {
            kept.add(snapshots[i][0] + ":" + snapshots[i][1]);
        }
        kept.add(cycle + ":" + uah);
        prefs.edit().putString(KEY_SNAPSHOTS, String.join(",", kept)).apply();
    }

    private static long[][] load(SharedPreferences prefs) {
        String value = prefs.getString(KEY_SNAPSHOTS, "");
        if (value.isEmpty()) {
            return new long[0][];
        }
        List<long[]> snapshots = new ArrayList<>();
        for (String entry : value.split(",")) {
            String[] parts = entry.split(":");
            try {
                snapshots.add(new long[] {Long.parseLong(parts[0]), Long.parseLong(parts[1])});
            } catch (RuntimeException e) {
                return new long[0][];
            }
        }
        return snapshots.toArray(new long[0][]);
    }

    private static SharedPreferences prefs(Context context) {
        return context.createDeviceProtectedStorageContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}

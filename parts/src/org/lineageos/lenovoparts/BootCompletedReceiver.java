/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import org.lineageos.lenovoparts.charging.BypassCharging;
import org.lineageos.lenovoparts.charging.ChargingPower;
import org.lineageos.lenovoparts.display.RefreshRate;
import org.lineageos.lenovoparts.display.RefreshRateOverlay;
import org.lineageos.lenovoparts.perf.PerfProfile;

public class BootCompletedReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        PendingResult result = goAsync();
        new Thread(() -> {
            BypassCharging.restore(context);
            ChargingPower.restore(context);
            PerfProfile.restore(context);
            RefreshRate.restore(context);
            RefreshRateOverlay.restore(context);
            result.finish();
        }).start();
    }
}

/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.sideswitch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** The side switch position, sent by the key handler in system_server. */
class SideSwitchReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != SideSwitch.INTENT_SWITCH) return
        SideSwitchActions.apply(context, intent.getBooleanExtra(SideSwitch.EXTRA_ON, false))
    }
}

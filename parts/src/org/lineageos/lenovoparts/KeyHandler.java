/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts;

import android.content.Context;
import android.content.Intent;
import android.os.UserHandle;
import android.util.Log;
import android.view.InputDevice;
import android.view.KeyEvent;

import com.android.internal.os.DeviceKeyHandler;

import org.lineageos.lenovoparts.sideswitch.SideSwitch;

/**
 * Loaded into system_server (config_deviceKeyHandlerClasses). Turns the side
 * switch taps of the game_mode_switcher input device into the action picked
 * in the side switch settings.
 */
public class KeyHandler implements DeviceKeyHandler {

    private static final String TAG = "LenovoPartsKeyHandler";
    private static final String PARTS = "org.lineageos.lenovoparts";

    private static final String SWITCH_DEVICE = "game_mode_switcher";
    private static final int SCANCODE_ON = 183;  // KEY_F13, line high
    private static final int SCANCODE_OFF = 184; // KEY_F14, line low

    private final Context mContext;

    public KeyHandler(Context context) {
        mContext = context;
    }

    @Override
    public KeyEvent handleKeyEvent(KeyEvent event) {
        int scanCode = event.getScanCode();
        if (scanCode != SCANCODE_ON && scanCode != SCANCODE_OFF) {
            return event;
        }
        InputDevice device = event.getDevice();
        if (device == null || !SWITCH_DEVICE.equals(device.getName())) {
            return event;
        }
        if (event.getAction() == KeyEvent.ACTION_UP) {
            apply(scanCode == SCANCODE_ON);
        }
        return null;
    }

    /*
     * The actions run in the LenovoParts process: game mode drives the
     * overlay window and the power HAL extension, which live there.
     */
    private void apply(boolean on) {
        Log.d(TAG, "side switch " + (on ? "on" : "off"));
        Intent intent = new Intent(SideSwitch.INTENT_SWITCH)
                .setClassName(PARTS,
                        PARTS + ".sideswitch.SideSwitchReceiver")
                .putExtra(SideSwitch.EXTRA_ON, on)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        mContext.sendBroadcastAsUser(intent, UserHandle.SYSTEM);
    }
}

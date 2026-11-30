/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.sideswitch;

import android.content.ContentResolver;
import android.provider.Settings;

/** Side switch action, kept in Settings.System so system_server can read it. */
public final class SideSwitch {

    public static final String SETTING = "lenovo_side_switch_action";

    public static final String ACTION_NONE = "none";
    public static final String ACTION_ROTATION_LOCK = "rotation_lock";
    public static final String ACTION_DND = "dnd";
    public static final String ACTION_RINGER = "ringer";
    public static final String ACTION_PERF = "perf";
    public static final String ACTION_GAME = "game";
    public static final String ACTION_MIC = "mic";

    /** Ringer action: vibrate (1, default) or silent (0). */
    public static final String SETTING_RINGER_VIBRATE = "lenovo_side_switch_ringer_vibrate";
    /** Performance action: the profile to switch to. */
    public static final String SETTING_PERF = "lenovo_side_switch_perf";
    /** Game mode: what it turns on (SideSwitchActions.GAME_* bits). */
    public static final String SETTING_GAME = "lenovo_side_switch_game";

    /** Broadcast from the key handler to the LenovoParts process. */
    public static final String INTENT_SWITCH = "org.lineageos.lenovoparts.SIDE_SWITCH";
    public static final String EXTRA_ON = "on";

    private SideSwitch() {}

    public static String getAction(ContentResolver cr) {
        String action = Settings.System.getString(cr, SETTING);
        return action != null ? action : ACTION_NONE;
    }

    public static void setAction(ContentResolver cr, String action) {
        Settings.System.putString(cr, SETTING, action);
    }

    public static boolean ringerVibrate(ContentResolver cr) {
        return Settings.System.getInt(cr, SETTING_RINGER_VIBRATE, 1) != 0;
    }

    public static String perfProfile(ContentResolver cr) {
        String profile = Settings.System.getString(cr, SETTING_PERF);
        return org.lineageos.lenovoparts.perf.PerfProfile.POWERSAVE.equals(profile)
                ? profile : org.lineageos.lenovoparts.perf.PerfProfile.PERFORMANCE;
    }

    public static int gameParts(ContentResolver cr) {
        return Settings.System.getInt(cr, SETTING_GAME, SideSwitchActions.GAME_DEFAULT);
    }
}

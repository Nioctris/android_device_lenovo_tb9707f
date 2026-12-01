/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.charging;

import org.lineageos.lenovoparts.Sysfs;

/** One reading of the charger, charge pumps and battery gauges. */
public final class PowerStats {

    private static final String PSY = "/sys/class/power_supply/";
    private static final Sysfs.Node CURRENT = new Sysfs.Node(PSY + "battery/current_now");
    private static final Sysfs.Node VOLTAGE = new Sysfs.Node(PSY + "battery/voltage_now");
    private static final Sysfs.Node USB_PRESENT = new Sysfs.Node(PSY + "usb/present");
    private static final Sysfs.Node VBUS = new Sysfs.Node(PSY + "usb/voltage_now");
    private static final Sysfs.Node MAIN_INPUT = new Sysfs.Node(PSY + "usb/input_current_now");
    private static final Sysfs.Node PUMP_ENABLED =
            new Sysfs.Node(PSY + "charge_pump_master/cp_enable");
    private static final Sysfs.Node PUMP_MASTER =
            new Sysfs.Node(PSY + "charge_pump_master/cp_isns");
    private static final Sysfs.Node PUMP_SLAVE =
            new Sysfs.Node(PSY + "charge_pump_master/cp_isns_slave");

    /* Battery (FG Gen4 through the PMIC charger) */
    String status;
    int capacity;
    long batteryUa;
    long batteryUv;
    int batteryTemp;

    /* Charger input */
    boolean usbPresent;
    String usbType;
    int pdActive;
    long vbusUv;
    long mainInputUa;

    /* Charge pumps */
    boolean pumpEnabled;
    long pumpMasterUa;
    long pumpSlaveUa;
    int pumpTemp;

    /* BQ27541 gauge */
    String health;
    int cycles;
    long chargeFullUah;
    long chargeDesignUah;

    /* Modes */
    boolean bypass;
    boolean limitBypass;

    public static PowerStats read() {
        PowerStats s = new PowerStats();
        s.status = str("battery/status");
        s.capacity = (int) num("battery/capacity");
        s.batteryUa = num("battery/current_now");
        s.batteryUv = num("battery/voltage_now");
        s.batteryTemp = (int) num("battery/temp");
        s.bypass = num("battery/bypass_charging") == 1;
        s.limitBypass = num("battery/battery_charging_enabled") == 0;

        s.usbPresent = num("usb/present") == 1;
        s.usbType = str("usb/real_type");
        s.pdActive = (int) num("usb/pd_active");
        s.vbusUv = num("usb/voltage_now");
        s.mainInputUa = num("usb/input_current_now");

        s.pumpEnabled = num("charge_pump_master/cp_enable") == 1;
        s.pumpMasterUa = num("charge_pump_master/cp_isns");
        s.pumpSlaveUa = num("charge_pump_master/cp_isns_slave");
        s.pumpTemp = (int) num("charge_pump_master/cp_die_temp");

        s.health = str("bq27541-0/health");
        s.cycles = (int) num("bq27541-0/cycle_count");
        s.chargeFullUah = fullChargeUah(num("bq27541-0/charge_now"),
                num("bq27541-0/capacity"), num("bq27541-0/charge_full"));
        s.chargeDesignUah = num("bq27541-0/charge_full_design");
        return s;
    }

    /* The last full charge estimate from a reliable reading (see below). */
    private static volatile long sFullChargeUah = -1;

    /*
     * The BQ27541 full charge capacity register jumps (5340 -> 4340 mAh while
     * charging, below the remaining charge), while its state of charge stays
     * consistent with its remaining charge. Estimate the full capacity the way
     * the gauge itself defines its state of charge: remaining / SOC. Only at
     * 30% and above, where the rounding of the SOC is small; below, keep the
     * last estimate, or the register if there is none yet.
     */
    private static long fullChargeUah(long nowUah, long soc, long registerUah) {
        if (valid(nowUah) && soc >= 30 && soc <= 100) {
            sFullChargeUah = nowUah * 100 / soc;
        }
        return sFullChargeUah > 0 ? sFullChargeUah : registerUah;
    }

    /** Battery power alone, for the background chart. */
    public static double readBatteryWatts() {
        long ua = CURRENT.readLong();
        long uv = VOLTAGE.readLong();
        return watts(ua, uv);
    }

    /** One rule for both readings: a failed node gives NaN, not a spike. */
    private static double watts(long ua, long uv) {
        return valid(ua) && valid(uv) ? ua * (double) uv / 1e12 : Double.NaN;
    }

    /**
     * Charger output power alone (what the tablet takes from the adapter,
     * including what runs the system), 0 without a charger.
     */
    public static double readInputWatts() {
        if (USB_PRESENT.readLong() != 1) {
            return 0;
        }
        long vbus = VBUS.readLong();
        long main = MAIN_INPUT.readLong();
        if (!valid(vbus) || !valid(main)) {
            return Double.NaN;
        }
        long pumps = 0;
        if (PUMP_ENABLED.readLong() == 1) {
            long master = PUMP_MASTER.readLong();
            long slave = PUMP_SLAVE.readLong();
            pumps = (valid(master) ? Math.max(master, 0) : 0)
                    + (valid(slave) ? Math.max(slave, 0) : 0);
        }
        return vbus * (double) (Math.max(main, 0) + pumps) / 1e12;
    }

    /** Battery power in watts, positive while charging; NaN if unreadable. */
    public double batteryWatts() {
        return watts(batteryUa, batteryUv);
    }

    /** Charge pump input current, both chips. */
    long pumpInputUa() {
        if (!pumpEnabled) {
            return 0;
        }
        return (valid(pumpMasterUa) ? Math.max(pumpMasterUa, 0) : 0) + (valid(pumpSlaveUa) ? Math.max(pumpSlaveUa, 0) : 0);
    }

    /** Charger output power in watts: VBUS times the main and pump inputs. */
    double inputWatts() {
        if (!valid(vbusUv) || !valid(mainInputUa)) {
            return Double.NaN;
        }
        return vbusUv * (double) (Math.max(mainInputUa, 0) + pumpInputUa()) / 1e12;
    }

    private static String str(String node) {
        return Sysfs.readString(PSY + node);
    }

    private static long num(String node) {
        return Sysfs.readLong(PSY + node);
    }

    static boolean valid(long v) {
        return v != Long.MIN_VALUE;
    }
}

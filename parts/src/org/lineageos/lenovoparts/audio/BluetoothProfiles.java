/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.lenovoparts.audio;

import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothCodecConfig;
import android.bluetooth.BluetoothCodecStatus;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemProperties;
import android.util.Log;

/**
 * Per-headphones audio settings, stored by device address and applied when
 * the device connects: codec, sample rate, LDAC quality, SBC XQ and its
 * bitrate.
 */
public final class BluetoothProfiles {

    public static final String CODEC_AUTO = "auto";
    public static final String DEFAULT_XQ_BITRATE = "552";
    /* LDAC quality values for codec specific 1, -1 for the stack default. */
    public static final long LDAC_DEFAULT = -1;
    /* Leaves the sample rate to the stack. */
    public static final int RATE_AUTO = BluetoothCodecConfig.SAMPLE_RATE_NONE;

    /* Read by the Bluetooth stack when it configures an SBC stream. */
    static final String PROP_SBC_XQ = "persist.bluetooth.sbc_xq";
    static final String PROP_SBC_XQ_BITRATE = "persist.bluetooth.sbc_xq_bitrate";

    private static final String TAG = "BluetoothProfiles";
    private static final String PREFS = "bluetooth_profiles";

    private BluetoothProfiles() {}

    public static final class Profile {
        public String codec = CODEC_AUTO;
        public int sampleRate = RATE_AUTO;
        public long ldacQuality = LDAC_DEFAULT;
        public boolean sbcXq;
        public String sbcXqBitrate = DEFAULT_XQ_BITRATE;
    }

    private static SharedPreferences prefs(Context context) {
        return context.createDeviceProtectedStorageContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static Profile load(Context context, BluetoothDevice device) {
        SharedPreferences p = prefs(context);
        String key = device.getAddress();
        Profile profile = new Profile();
        profile.codec = p.getString(key + ".codec", CODEC_AUTO);
        // Profiles saved before the setting existed have no rate: automatic.
        profile.sampleRate = p.getInt(key + ".rate", RATE_AUTO);
        profile.ldacQuality = p.getLong(key + ".ldac", LDAC_DEFAULT);
        profile.sbcXq = p.getBoolean(key + ".sbc_xq", false);
        profile.sbcXqBitrate = p.getString(key + ".sbc_xq_bitrate", DEFAULT_XQ_BITRATE);
        return profile;
    }

    public static void save(Context context, BluetoothDevice device, Profile profile) {
        String key = device.getAddress();
        prefs(context).edit()
                .putString(key + ".codec", profile.codec)
                .putInt(key + ".rate", profile.sampleRate)
                .putLong(key + ".ldac", profile.ldacQuality)
                .putBoolean(key + ".sbc_xq", profile.sbcXq)
                .putString(key + ".sbc_xq_bitrate", profile.sbcXqBitrate)
                .apply();
    }

    /* Sets the SBC XQ properties the stack reads for the next SBC stream. */
    public static void applySbc(Profile profile) {
        SystemProperties.set(PROP_SBC_XQ, profile.sbcXq ? "true" : "false");
        SystemProperties.set(PROP_SBC_XQ_BITRATE, profile.sbcXqBitrate);
    }

    /* The rate the stack picks for a codec when there is no preference. */
    private static int defaultRate(int codecType) {
        return switch (codecType) {
            case BluetoothCodecConfig.SOURCE_CODEC_TYPE_SBC,
                    BluetoothCodecConfig.SOURCE_CODEC_TYPE_AAC ->
                    BluetoothCodecConfig.SAMPLE_RATE_44100;
            default -> BluetoothCodecConfig.SAMPLE_RATE_48000;
        };
    }

    /**
     * The rate to request for a codec with the given capabilities: the one from
     * the profile, or RATE_AUTO if the headphones do not support it.
     */
    private static int requestRate(BluetoothCodecConfig capability, Profile profile,
            boolean resetRate) {
        int rate = profile.sampleRate;
        if (rate == RATE_AUTO && resetRate) {
            rate = defaultRate(capability.getCodecType());
        }
        if (rate != RATE_AUTO && (capability.getSampleRate() & rate) == 0) {
            Log.i(TAG, "Sample rate " + rate + " is not supported by codec "
                    + capability.getCodecType() + ", using the default");
            return RATE_AUTO;
        }
        return rate;
    }

    private static BluetoothCodecConfig findCodec(BluetoothCodecStatus status, int type) {
        for (BluetoothCodecConfig c : status.getCodecsSelectableCapabilities()) {
            if (c.getCodecType() == type) {
                return c;
            }
        }
        return null;
    }

    private static BluetoothCodecConfig withRate(BluetoothCodecConfig current, int rate) {
        return new BluetoothCodecConfig.Builder()
                .setCodecType(current.getCodecType())
                .setCodecPriority(current.getCodecPriority())
                .setSampleRate(rate)
                .setBitsPerSample(current.getBitsPerSample())
                .setChannelMode(current.getChannelMode())
                .setCodecSpecific1(current.getCodecSpecific1())
                .build();
    }

    /** Whether the headphones support the rate with the codec. */
    static boolean supportsRate(BluetoothCodecStatus status, int codecType, int rate) {
        BluetoothCodecConfig capability = findCodec(status, codecType);
        return capability != null && (capability.getSampleRate() & rate) != 0;
    }

    /** Changes the rate of the current stream only: the codec and its quality stay. */
    static void setRate(BluetoothA2dp a2dp, BluetoothDevice device, int rate) {
        BluetoothCodecStatus status = a2dp.getCodecStatus(device);
        BluetoothCodecConfig current = status != null ? status.getCodecConfig() : null;
        if (current != null) {
            a2dp.setCodecConfigPreference(device, withRate(current, rate));
        }
    }

    /** Applies the profile to a device that has just connected. */
    public static void apply(BluetoothA2dp a2dp, BluetoothDevice device, Profile profile) {
        apply(a2dp, device, profile, hasHighLdacRate(a2dp.getCodecStatus(device)));
    }

    /*
     * Headphones that start the connection themselves choose the rate, for LDAC
     * often 96 kHz. The mixer runs at 48 kHz, so that only adds a resampling step.
     */
    private static boolean hasHighLdacRate(BluetoothCodecStatus status) {
        BluetoothCodecConfig current = status != null ? status.getCodecConfig() : null;
        return current != null
                && current.getCodecType() == BluetoothCodecConfig.SOURCE_CODEC_TYPE_LDAC
                && current.getSampleRate() != BluetoothCodecConfig.SAMPLE_RATE_44100
                && current.getSampleRate() != BluetoothCodecConfig.SAMPLE_RATE_48000;
    }

    /**
     * Applies the profile to the connected device: SBC XQ, then the codec
     * preference, which also makes the stack reconfigure the stream.
     *
     * @param resetRate an automatic rate has to be brought back to the default: it
     *         was fixed until now, or the headphones chose it. The stack ignores a
     *         request that only drops the rate, so the default one is requested by
     *         value. It forgets the request on disconnection.
     */
    public static void apply(BluetoothA2dp a2dp, BluetoothDevice device, Profile profile,
            boolean resetRate) {
        applySbc(profile);
        BluetoothCodecStatus status = a2dp.getCodecStatus(device);
        if (status == null) {
            return;
        }
        BluetoothCodecConfig target = null;
        if (CODEC_AUTO.equals(profile.codec)) {
            BluetoothCodecConfig current = status.getCodecConfig();
            BluetoothCodecConfig capability =
                    current != null ? findCodec(status, current.getCodecType()) : null;
            int rate = capability != null
                    ? requestRate(capability, profile, resetRate) : RATE_AUTO;
            if (rate != RATE_AUTO && rate != current.getSampleRate()) {
                // Only the rate changes: keep the codec and its quality.
                target = withRate(current, rate);
            } else if (current != null && profile.sbcXq
                    && current.getCodecType() == BluetoothCodecConfig.SOURCE_CODEC_TYPE_SBC) {
                // Reconfigure the SBC stream so that SBC XQ takes effect.
                target = new BluetoothCodecConfig.Builder()
                        .setCodecType(current.getCodecType())
                        .setCodecPriority(BluetoothCodecConfig.CODEC_PRIORITY_DEFAULT)
                        .build();
            }
        } else {
            int type = Integer.parseInt(profile.codec);
            BluetoothCodecConfig c = findCodec(status, type);
            if (c != null) {
                BluetoothCodecConfig.Builder b = new BluetoothCodecConfig.Builder()
                        .setCodecType(type)
                        .setCodecPriority(BluetoothCodecConfig.CODEC_PRIORITY_HIGHEST)
                        .setSampleRate(requestRate(c, profile, resetRate))
                        .setBitsPerSample(Integer.highestOneBit(c.getBitsPerSample()))
                        .setChannelMode(Integer.highestOneBit(c.getChannelMode()));
                if (type == BluetoothCodecConfig.SOURCE_CODEC_TYPE_LDAC
                        && profile.ldacQuality != LDAC_DEFAULT) {
                    b.setCodecSpecific1(profile.ldacQuality);
                }
                target = b.build();
            }
        }
        if (target != null) {
            a2dp.setCodecConfigPreference(device, target);
        }
    }
}

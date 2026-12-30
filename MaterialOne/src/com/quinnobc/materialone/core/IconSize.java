package com.quinnobc.materialone.core;

import java.util.function.ToIntFunction;

/** How much taller or shorter than designed each status bar icon is drawn, in tenths of a dp. {@link #ALL} counts for every icon, on top of its own. */
public final class IconSize {
    public static final int ALL = 0, SIGNAL = 1, WIFI = 2, LABEL = 3, BATTERY = 4, RINGER = 5, BLUETOOTH = 6, ALARM = 7, DND = 8, LOCATION = 9,
            AIRPLANE = 10, HOTSPOT = 11, VPN = 12, SAVER = 13, HEADSET = 14;
    /** For the app, in the order of the numbers above. */
    public static final String[] NAMES = {"All icons", "Mobile signal", "Wi-Fi", "5G and LTE", "Battery", "Vibrate and mute", "Bluetooth", "Alarm", "Do not disturb", "Location",
            "Airplane mode", "Hotspot", "VPN", "Data saver", "Headset"};
    private static final String[] KEYS = {"all", "signal", "wifi", "label", "battery", "ringer", "bluetooth", "alarm", "dnd", "location",
            "airplane", "hotspot", "vpn", "saver", "headset"};
    /** The furthest an icon goes either way. */
    public static final int MOST = 50;

    private static volatile int[] now = new int[KEYS.length];

    private IconSize() {}

    /** The setting's name. */
    public static String key(int icon) { return "icon_size_" + KEYS[icon]; }

    /** @return whether anything is different now */
    public static boolean load(ToIntFunction<String> settings) {
        int[] fresh = new int[KEYS.length];
        for (int i = 0; i < fresh.length; i++) fresh[i] = Math.max(-MOST, Math.min(MOST, settings.applyAsInt(key(i))));
        if (java.util.Arrays.equals(fresh, now)) return false;
        now = fresh;
        return true;
    }

    /** What to draw an icon at, when it was made this tall. Both in pixels. */
    public static float fit(int icon, float tall, float dp) {
        int[] sizes = now;
        return Math.max(tall * 0.4f, Math.min(tall * 2, tall + (sizes[ALL] + (icon == ALL ? 0 : sizes[icon])) * dp / 10));
    }
}

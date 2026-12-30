package com.quinnobc.materialone.draw;

import android.annotation.SuppressLint;
import android.content.res.Resources;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;

import com.quinnobc.materialone.core.IconSize;

import java.util.LinkedHashMap;
import java.util.Map;

import de.robv.android.xposed.XposedHelpers;

/**
 * Pixel's status bar icons under One UI's names.
 *
 * Signal, Wi-Fi and the network label use Google's own artwork, which One UI's SystemUI still carries but never shows.
 * The bells for vibrate and mute are One UI's own, from its volume panel.
 * The rest are Material Symbols (Rounded, filled, weight 600 and 700; Apache 2.0).
 */
public final class StatusIcons {
    /** One UI's icon -> the Google drawable in the same APK. */
    private static final Map<String, String> TWINS = new LinkedHashMap<>();
    /** One UI's icon -> a path on a 960 unit grid whose top edge is -960. */
    private static final Map<String, String> GLYPHS = new LinkedHashMap<>();
    /** The little arrows for traffic. A Pixel doesn't show them, and they'd land on top of the new icons. */
    private static final Map<String, String> ARROWS = new LinkedHashMap<>();

    /** Google draws Wi-Fi with three steps and One UI counts five; this is the table SystemUI keeps for Google's icons. */
    private static final int[] WIFI = {0, 1, 2, 2, 3};
    /** All of One UI's status icons are this tall. */
    private static final float HEIGHT = 14;
    /** The grid of the bells. Their ink ends up 12dp tall. */
    private static final float BELL = 16;
    /** The tallest a network label gets. */
    private static final float LABEL = 13.4f;
    /** The Wi-Fi icon is 17dp across 16.21 units. */
    private static final float WIFI_UNIT = 17 / 16.21f;

    static {
        for (int level = 0; level <= 5; level++) TWINS.put("stat_sys_signal_5level_" + level, "ic_mobile_" + level + "_5_bar");
        for (int level = 0; level <= 4; level++) TWINS.put("stat_sys_signal_" + level, "ic_mobile_" + level + "_4_bar");
        // no service
        TWINS.put("stat_sys_signal_null_5", "ic_mobile_0_5_bar_error");
        TWINS.put("stat_sys_signal_null_4", "ic_mobile_0_4_bar_error");
        for (int level = 0; level <= 4; level++) {
            for (String kind : new String[]{"wifi_signal_", "wifi_signal_pure_", "wifi_signal_wifi_calling_", "wifi5_signal_", "wifi6_signal_", "6ewifi_signal_", "wifi7_signal_"}) {
                TWINS.put("stat_sys_" + kind + level, "ic_wifi_" + WIFI[level]);
            }
            // connected, but no internet
            TWINS.put("stat_sys_wifi_captive_" + level, "ic_wifi_" + WIFI[level] + "_error");
        }
        label("ic_5g_plus_mobiledata_updated", "5g_plus", "5g_plus_att", "5g_plus_enlarged", "5g_plus_one_shaped", "5g_plus_uscc");
        label("ic_5g_e_mobiledata_updated", "5ge_att");
        label("ic_5g_mobiledata_updated", "5g", "5g_att", "5g_available", "5g_one_shaped", "5g_tmo", "5g_uscc", "5g_vzw");
        label("ic_4g_plus_mobiledata_updated", "4g_plus");
        label("ic_4g_mobiledata_updated", "4g", "4g_att", "4g_tmo", "4g_uscc", "4g_vzw");
        label("ic_lte_plus_mobiledata_updated", "lte_plus");
        label("ic_lte_mobiledata_updated", "lte", "lte_att", "lte_tmo");
        label("ic_3g_mobiledata_updated", "3g", "3g_tmo", "3g_vzw");
        label("ic_h_plus_mobiledata_updated", "h_plus", "h_plus_vzw");
        label("ic_h_mobiledata_updated", "h", "h_vzw");
        label("ic_e_mobiledata_updated", "e", "e_vzw");
        label("ic_g_mobiledata_updated", "g", "g_vzw");
        label("ic_1x_mobiledata_updated", "1x", "1x_vzw");
        for (String way : new String[]{"in", "out", "inout", "no_inout"}) {
            ARROWS.put("stat_sys_wifi_signal_" + way, "");
            ARROWS.put("stat_sys_data_" + way, "");
            for (String slot : new String[]{"w11", "w14", "w17"}) ARROWS.put("stat_sys_data_" + slot + "_" + way, "");
        }
        for (String way : new String[]{"in", "out", "inout"}) {
            ARROWS.put("stat_sys_data_" + way + "_anim_att", "");
            ARROWS.put("stat_sys_data_" + way + "_anim_5g_att", "");
        }
        glyph("M515.39-451.13v-155.48q0-14.21-9.35-23.8Q496.7-640 482-640t-24.04 9.35q-9.35 9.35-9.35 24.15v167.93q0 8.44 2.85 15.05 2.84 6.61 8.97 12.17l112.92 112.92q10.25 10.69 23.54 10.41 13.29-.28 23.77-10.76 10.47-10.47 10.47-23.76 0-13.3-10.7-23.55L515.39-451.13ZM334.13-97q-68.04-29.13-118.8-79.83-50.77-50.69-80.11-118.65-29.35-67.95-29.35-145.52 0-76.83 29.35-144.87 29.34-68.04 80.11-119.02 50.76-50.98 118.8-80.39Q402.17-814.7 479-814.7t144.87 29.42q68.04 29.41 119.02 80.39 50.98 50.98 80.39 119.02Q852.7-517.83 852.7-441q0 77.83-29.42 145.65-29.41 67.83-80.39 118.52-50.98 50.7-119.02 79.83Q555.83-67.87 479-67.87T334.13-97ZM55.37-691.96q-10.33-10.28-9.54-23.33.78-13.06 10.91-23.75l127.78-123.79q10.13-9.13 23.76-8.63t22.76 9.83q10.7 10.32 10.2 23.44-.5 13.13-11.2 23.45L102.26-690.96q-10.32 9.7-23.95 9.2-13.62-.5-22.94-10.2Zm847.26 0q-9.32 9.7-22.94 10.2-13.63.5-23.95-9.2L727.96-814.74q-10.7-9.32-11.2-22.95-.5-13.62 10.2-23.94 9.13-9.33 22.76-9.83t24.12 9l127.99 123.98q10.13 9.42 10.63 22.91.5 13.48-9.83 23.61Z",
                "stat_sys_alarm", "sec_stat_sys_alarm");
        glyph("M313.44-105.3q-33.49 0-56.64-23.28t-23.15-55.94v-590.39q0-33.49 23.15-56.64t56.64-23.15h334.69q33.49 0 56.64 23.15 23.14 23.15 23.14 56.64v590.39q0 32.66-23.14 55.94-23.15 23.28-56.64 23.28H313.44Zm189.1-532.68q9.85-9.85 9.85-23.54 0-13.7-9.85-23.54-9.84-9.85-23.54-9.85t-23.54 9.85q-9.85 9.84-9.85 23.54 0 13.69 9.85 23.54 9.84 9.85 23.54 9.85t23.54-9.85ZM-20.91-398.61v-163q0-13.96 9.86-23.68Q-1.19-595 12.99-595t23.53 9.47q9.35 9.48 9.35 24.14v163q0 13.96-9.52 23.68Q26.82-365 12.64-365q-14.18 0-23.87-9.47-9.68-9.48-9.68-24.14Zm126.78 88.1v-339.1q0-13.96 9.86-23.68 9.86-9.71 24.04-9.71 14.19 0 23.53 9.47 9.35 9.48 9.35 24.04v339.1q0 13.96-9.52 23.68-9.52 9.71-23.71 9.71-14.18 0-23.87-9.47-9.68-9.48-9.68-24.04Zm808.83-88.1v-163q0-13.96 9.52-23.68 9.52-9.71 23.71-9.71 14.18 0 23.86 9.47 9.69 9.48 9.69 24.14v163q0 13.96-9.86 23.68-9.86 9.71-24.04 9.71-14.19 0-23.54-9.47-9.34-9.48-9.34-24.14Zm-126.79 88.1v-339.1q0-13.96 9.53-23.68 9.52-9.71 23.7-9.71 14.19 0 23.87 9.47 9.69 9.48 9.69 24.04v339.1q0 13.96-9.86 23.68-9.86 9.71-24.05 9.71-14.18 0-23.53-9.47-9.35-9.48-9.35-24.04Z",
                "stat_sys_ringer_vibrate", "sec_stat_sys_ringer_vibrate");
        glyph("M685.22-185.87H185.48q-16.96 0-28.28-11.33-11.33-11.32-11.33-28.28 0-16.95 11.33-28.28 11.32-11.33 28.28-11.33h35.3v-289.87q0-38.65 9.98-75.74 9.98-37.08 31.5-70.6l6.82 146.34h47.49L86.96-784q-10.13-10.13-9.85-23.26.28-13.13 10.41-23.26 10.13-9.57 23.26-9.57t23.26 9.57L833.3-129.7q10.14 10.14 10.14 23.27 0 13.13-10.14 23.26-10.13 10.13-23.26 10.13t-23.26-10.13l-101.56-102.7ZM739.78-414q0 12.39-7.19 21.65-7.2 9.26-18.02 14.39-10.83 5.13-22.44 3.07-11.61-2.07-20.3-11.33l-328.74-328.3q-5.57-5.57-9.42-13.2-3.84-7.63-3.84-16.76 0-10.82 5.47-20.02 5.48-9.2 15.31-14.2 13.48-10.74 28.67-17.32 15.2-6.59 31.11-9.89v-18.61q0-29.52 20.33-49.85Q451.04-894.7 480-894.7t49.28 20.33q20.33 20.33 20.33 49.85v18.61q86.65 17.56 138.41 89.43 51.76 71.87 51.76 161.52V-414ZM480.57-60.78q-32.14 0-57.05-18-24.91-18-24.91-48.13 0-8.13 5.91-13.55 5.91-5.41 14.61-5.41h122.3q8.7 0 14.61 5.41 5.92 5.42 5.92 13.55 0 30.13-24.92 48.13-24.91 18-56.47 18Z",
                "stat_sys_ringer_silent", "sec_stat_sys_ringer_silent");
        glyph("M444-163v-232L281-231q-11 11-24.5 11T231-231q-11-12-11-25.5t11-25.5l199-198-199-199q-11-11-11-25t11-25q11-11 25-11t25 11l163 163v-231q0-22 15-34.5t32-12.5q8 0 17.5 3.5T525-829l144 143q6 7 10.5 16t4.5 18q0 9-4.5 18T669-618L530-480l139 138q6 7 10.5 16t4.5 18q0 9-4.5 18T669-274L525-131q-7 8-16.5 11t-17.5 3q-17 0-32-12t-15-34Zm72-403 86-86-86-85v171Zm0 342 86-84-86-87v171Z",
                "stat_sys_data_bluetooth", "sec_stat_sys_data_bluetooth");
        glyph("M150-441.5Q134-457 134-480t16-39.5q16-16.5 39-16.5t38.5 16.5Q243-503 243-480t-15.5 38.5Q212-426 189-426t-39-15.5Zm582.5 0Q717-457 717-480t15.5-39.5Q748-536 771-536t39 16.5q16 16.5 16 39.5t-16 38.5Q794-426 771-426t-38.5-15.5ZM444-163v-232L281-231q-11 11-24.5 11T231-231q-11-12-11-25.5t11-25.5l199-198-199-199q-11-11-11-25t11-25q11-11 25-11t25 11l163 163v-231q0-22 15-34.5t32-12.5q8 0 17.5 3.5T525-829l144 143q6 7 10.5 16t4.5 18q0 9-4.5 18T669-618L530-480l139 138q6 7 10.5 16t4.5 18q0 9-4.5 18T669-274L525-131q-7 8-16.5 11t-17.5 3q-17 0-32-12t-15-34Zm72-403 86-86-86-85v171Zm0 342 86-84-86-87v171Z",
                "stat_sys_data_bluetooth_connected", "sec_stat_sys_data_bluetooth_connected");
        glyph("M398.83-408.56 133.61-301.39q-24.52 9.69-46.13-4.85-21.61-14.54-21.61-41.5v-21.39q0-12.7 5.56-22.89 5.57-10.2 15.83-17.89l311.57-219v-184.61q0-32.96 23.82-57.07Q446.48-894.7 480-894.7t57.35 24.11q23.82 24.11 23.82 57.07v184.61l312.13 219q9.7 7.69 15.55 17.89 5.85 10.19 5.85 22.89v21.39q0 26.96-21.9 41.5-21.89 14.54-46.41 4.85L561.17-408.56v155.04l106.74 74.3q8.7 5.57 13.83 15.05 5.13 9.47 5.13 19.74v22.39q0 21.52-16.61 34t-37 6.34L480-128.26 326.74-81.7q-20.39 6.14-37-6.34t-16.61-34v-22.39q0-10.27 5.13-19.74 5.13-9.48 13.83-15.05l106.74-74.3v-155.04Z",
                "stat_sys_airplane_mode");
        glyph("M280-227q-104.9 0-178.95-74.09Q27-375.18 27-480.13q0-104.96 74.05-178.91Q175.1-733 280-733q91.65 0 153.85 50.7 62.19 50.69 86.89 119.69h342.65q29.52 0 49.57 20.04Q933-522.52 933-493v26q0 25.37-16.37 45.23-16.37 19.86-43.63 23.25h-46V-300q0 28.39-19.2 47.3-19.19 18.92-47.58 18.92h-6q-28.39 0-47.31-18.92Q688-271.61 688-300v-97.39H520.74q-24.7 69-86.89 119.69Q371.65-227 280-227Zm-.14-178.78q31.97 0 53.16-21.34 21.2-21.34 21.2-52.74 0-31.97-21.06-53.16-21.05-21.2-53.02-21.2-31.4 0-52.88 21.06-21.48 21.05-21.48 53.02 0 31.4 21.34 52.88 21.34 21.48 52.74 21.48Z",
                "stat_sys_vpn_ic", "stat_sys_branded_vpn");
        glyph("M279.86-405.78q31.97 0 53.16-21.34 21.2-21.34 21.2-52.74 0-31.97-21.06-53.16-21.05-21.2-53.02-21.2-31.4 0-52.88 21.06-21.48 21.05-21.48 53.02 0 31.4 21.34 52.88 21.34 21.48 52.74 21.48ZM280-227q-104.9 0-178.95-74.09Q27-375.18 27-480.13q0-104.96 74.05-178.91Q175.1-733 280-733q91.65 0 153.85 50.7 62.19 50.69 86.89 119.69h193.65q16.71 0 28.16 11.45T754-523v256.22q0 14.02-9.48 23.51-9.48 9.49-23.5 9.49t-23.52-9.49q-9.5-9.49-9.5-23.51v-130.61H520.74q-24.7 69-86.89 119.69Q371.65-227 280-227Zm580.48-17.32Q850-254.85 850-270.06q0-15.2 10.65-25.68t26.02-10.48q15.37 0 25.85 10.54Q923-285.15 923-269.94q0 15.2-10.65 25.68t-26.02 10.48q-15.37 0-25.85-10.54Zm0-126.2Q850-381.04 850-396.22V-553q0-15.18 10.65-25.7t26.02-10.52q15.37 0 25.85 10.52Q923-568.18 923-553v156.78q0 15.18-10.65 25.7T886.33-360q-15.37 0-25.85-10.52Z",
                "stat_sys_no_internet_vpn_ic", "stat_sys_no_internet_branded_vpn");
        glyph("M319.61-443.39h320.78q16.71 0 28.16-11.5T680-483.18q0-16.78-11.45-28.1-11.45-11.33-28.16-11.33H319.61q-16.71 0-28.16 11.5T280-482.82q0 16.78 11.45 28.1 11.45 11.33 28.16 11.33ZM480.34-65.87q-86.2 0-161.5-32.39-75.3-32.4-131.74-88.84-56.44-56.44-88.84-131.73-32.39-75.3-32.39-161.59t32.39-161.67q32.4-75.37 88.75-131.34t131.69-88.62q75.34-32.65 161.67-32.65 86.34 0 161.78 32.61 75.45 32.6 131.37 88.5 55.93 55.89 88.55 131.45 32.63 75.56 32.63 161.87 0 86.29-32.65 161.58t-88.62 131.48q-55.97 56.18-131.42 88.76-75.46 32.58-161.67 32.58Z",
                "stat_sys_do_not_disturb_mode", "stat_sys_dnd");
        glyph("M455.67-92.2q-12.19-4.06-21.32-12.63-45.39-39.13-96.09-89.19-50.7-50.07-93.54-107.91-42.85-57.85-70.85-121.83-28-63.98-28-129.94 0-155.65 101.02-248.32Q347.91-894.7 480-894.7q132.09 0 233.39 92.68Q814.7-709.35 814.7-553.7q0 65.96-28.29 129.94-28.28 63.98-71.13 121.83-42.84 57.84-93.54 107.91-50.7 50.06-95.52 89.19-9.7 8.57-21.89 12.63-12.2 4.07-24.33 4.07-12.13 0-24.33-4.07Zm77.22-415.19q21.63-21.35 21.63-52.61 0-31.26-21.63-52.89T480-634.52q-31.26 0-52.61 21.63-21.35 21.63-21.35 52.89t21.35 52.61q21.35 21.35 52.61 21.35 31.26 0 52.89-21.35Z",
                "stat_sys_location");
        glyph("M211.87-157.87q-10.7 10.7-27.02 10.13-16.33-.56-26.03-12.82-49.69-56.27-77.26-127.16Q54-358.61 54-440q0-88.09 33.48-165.89 33.48-77.81 91.15-135.48 57.67-57.67 135.48-91.15Q391.91-866 480-866q88.09 0 165.89 33.48 77.81 33.48 135.48 91.15 57.67 57.67 91.15 135.48Q906-528.09 906-440q0 81.39-27.56 152.28-27.57 70.89-77.26 127.16-9.7 12.26-26.31 13.04-16.61.78-27.3-9.91-10.7-10.7-9.98-26.24.71-15.55 11.41-28.37 39.44-46.13 61.72-103.98T833-440q0-147.09-102.96-250.04Q627.09-793 480-793q-147.09 0-250.04 102.96Q127-587.09 127-440q0 66.13 22 124.26 22 58.13 62 104.26 10.7 12.83 11.13 27.87.43 15.05-10.26 25.74Zm118.09-118.09q-11.26 11.26-26.53 10.98-15.26-.28-24.95-11.98-27.13-33.69-42.42-74.74-15.28-41.04-15.28-88.3 0-108.48 75.37-184.13 75.37-75.65 183.85-75.65 108.48 0 184.13 75.65 75.65 75.65 75.65 184.13 0 47.26-15.56 88.02-15.57 40.76-42.7 75.02-9.69 12.26-24.45 12.48-14.77.22-25.46-10.48-11.26-11.26-11.26-26.52t8.56-27.52q17.44-23 27.37-51 9.94-28 9.94-60 0-77.83-54.2-132.02-54.19-54.2-132.02-54.2-77.83 0-132.02 54.2-54.2 54.19-54.2 132.02 0 32 9.94 60 9.93 28 27.37 51 8.56 12.26 9.06 27.3.5 15.05-10.19 25.74Zm84.21-98.21Q387-401.35 387-440t27.17-65.83Q441.35-533 480-533t65.83 27.17Q573-478.65 573-440t-27.17 65.83Q518.65-347 480-347t-65.83-27.17Z",
                "stat_sys_hotspot", "sec_stat_sys_hotspot");
        glyph("M481-65.87q-85.83 0-161.65-32.63-75.83-32.63-132.02-88.83-56.2-56.19-88.83-131.52Q65.87-394.17 65.87-479q0-139.26 84.22-251.02 84.21-111.76 217.78-148.72 29.96-8.26 53.69 9.07 23.74 17.32 23.74 47.84 0 21.96-11.69 38.57-11.7 16.61-30.96 20.74-91.35 16.87-153.45 98.67-62.11 81.81-62.11 184.85 0 120.17 85.87 206.04 85.87 85.87 208.04 85.87 57.74 0 110.35-22.02 52.61-22.02 96.91-64.63 15.96-14.26 36.91-16.83 20.96-2.56 35.66 8.57 23.95 18.39 25.67 48.33 1.72 29.93-19.8 52.19-53.83 57-126.48 86.31-72.65 29.3-159.22 29.3ZM773.91-480q0-99.48-59.32-177.93-59.33-78.46-152.68-102.59-19.82-5.7-32.02-22.81-12.19-17.1-12.19-37.5 0-29.52 23.95-46.78 23.96-17.26 54.48-10.13Q726-846.3 810.85-734.41 895.7-622.52 895.7-484q0 25.17-3.79 50.7-3.78 25.52-10.65 50.82-7.56 28.52-31.96 40.5-24.39 11.98-51.91-.15-20.39-8.57-29.87-26.89-9.48-18.33-3.91-36.85 5.43-14.17 7.87-31.85 2.43-17.67 2.43-42.28Zm-329.13 34.22H360q-15.26 0-25.74-10.48-10.48-10.48-10.48-25.74 0-15.26 10.48-25.74 10.48-10.48 25.74-10.48h84.78V-603q0-15.26 10.48-25.74 10.48-10.48 25.74-10.48 15.26 0 25.74 10.48 10.48 10.48 10.48 25.74v84.78H601q15.26 0 25.74 10.48 10.48 10.48 10.48 25.74 0 15.26-10.48 25.74-10.48 10.48-25.74 10.48h-83.78V-361q0 15.26-10.48 25.74-10.48 10.48-25.74 10.48-15.26 0-25.74-10.48-10.48-10.48-10.48-25.74v-84.78Z",
                "stat_sys_data_saver", "sec_stat_sys_data_saver");
        glyph("M260.65-107h-75.56q-32.48 0-55.85-23.37-23.37-23.37-23.37-55.85V-480q0-77.83 29.35-145.87 29.34-68.04 80.11-118.8 50.76-50.77 118.8-80.4Q402.17-854.7 480-854.7t145.87 29.63q68.04 29.63 118.8 80.4 50.77 50.76 80.4 118.8Q854.7-557.83 854.7-480v293.78q0 32.48-23.66 55.85Q807.39-107 774.91-107h-75q-33.48 0-56.63-23.15-23.15-23.15-23.15-56.07v-163.56q0-32.92 23.15-56.07T699.91-429h75v-51q0-122.74-86.08-208.83-86.09-86.08-208.83-86.08-122.74 0-208.83 86.08-86.08 86.09-86.08 208.83v51h75.56q32.92 0 56.07 23.15t23.15 56.07v163.56q0 32.92-23.15 56.07T260.65-107Z",
                "stat_sys_headset");
        glyph("M185.09-159.09q-32.51 0-55.87-23.52-23.35-23.52-23.35-56.26v-291q0-77.67 29.63-146.31 29.63-68.63 80.72-120.13 51.09-51.49 119.71-81.09Q404.54-907 482.18-907q77.65 0 145.69 29.63 68.04 29.63 118.39 80.93 50.34 51.29 79.39 119.86 29.05 68.56 29.05 146.71V-113q0 32.51-23.53 55.86-23.52 23.36-56.26 23.36H517.65q-14.85 0-25.25-10.37Q482-54.51 482-69.89q0-15.37 10.4-25.28 10.4-9.92 25.82-9.92h256.69v-54h-75q-33.49 0-56.63-23.14-23.15-23.15-23.15-56.64v-156.22q0-33.49 23.15-56.63 23.14-23.15 56.63-23.15h75v-55q0-121.74-85.58-209.54-85.59-87.81-207.61-87.81-120.89 0-208.76 87.81-87.87 87.8-87.87 209.54v55h75.56q32.67 0 55.94 23.15 23.28 23.14 23.28 56.63v156.22q0 33.49-23.28 56.64-23.27 23.14-55.94 23.14h-75.56Z",
                "stat_sys_headset_mic");
    }

    private StatusIcons() {}

    private static void label(String google, String... networks) {
        for (String network : networks) TWINS.put("stat_sys_data_connected_" + network, google);
    }

    private static void glyph(String path, String... names) {
        for (String name : names) GLYPHS.put(name, path);
    }

    public static Iterable<String> twins() { return TWINS.keySet(); }

    public static Iterable<String> glyphs() { return GLYPHS.keySet(); }

    public static Iterable<String> arrows() { return ARROWS.keySet(); }

    /** Google's drawable, with One UI's height and a little room beside it. Null when this SystemUI doesn't have it. */
    @SuppressLint("DiscouragedApi")
    public static Drawable twin(Resources res, String name, String packageName) {
        String google = TWINS.get(name);
        int id = res.getIdentifier(google, "drawable", packageName);
        if (id == 0) return null;
        Drawable art = res.getDrawable(id, null);
        if (art == null || art.getIntrinsicWidth() <= 0) return null;
        Outline outline = Outline.of(res, id);
        // Room on the left and right in dp, so neighbours end up about 4dp apart, as on a Pixel.
        if (google.startsWith("ic_mobile_")) return new Framed(res, art.mutate(), outline, 1.5f, 2, HEIGHT).sized(IconSize.SIGNAL);
        // The label's own slot already adds 2dp after it.
        if (!google.startsWith("ic_wifi_")) {
            // Google keeps these for 12sp of height and lets the view shrink the taller ones; One UI's view doesn't.
            float dp = res.getDisplayMetrics().density, w = art.getIntrinsicWidth() / dp, h = art.getIntrinsicHeight() / dp;
            float fit = Math.min(1, LABEL / h);
            return new Framed(res, art.mutate(), outline, 2, 0, HEIGHT, w * fit, h * fit, -1).sized(IconSize.LABEL);
        }
        if (!google.endsWith("_error")) return new Framed(res, art.mutate(), outline, 2, 1, HEIGHT).sized(IconSize.WIFI);
        // Google made this one bigger, to fit the exclamation mark. Draw it so the arcs match the plain icon's.
        return new Framed(res, art.mutate(), outline, 2, 0, HEIGHT, WIFI_UNIT * 18.1f, WIFI_UNIT * 13.5f, (HEIGHT - WIFI_UNIT * 12) / 2).sized(IconSize.WIFI);
    }

    /** A Material Symbol at Google's 15dp, trimmed to its ink so narrow ones don't leave a hole in the row. */
    public static Drawable glyph(Resources res, String name) {
        Path path = parse(GLYPHS.get(name));
        RectF ink = new RectF();
        path.computeBounds(ink, true);
        return new Framed(res, path, ink, 15 / 960f, 2, HEIGHT).sized(size(name));
    }

    /** Parts of One UI's names, and whose size they follow. */
    private static final Object[][] SIZES = {{"ringer", IconSize.RINGER}, {"bluetooth", IconSize.BLUETOOTH}, {"alarm", IconSize.ALARM}, {"disturb", IconSize.DND}, {"dnd", IconSize.DND},
            {"location", IconSize.LOCATION}, {"airplane", IconSize.AIRPLANE}, {"hotspot", IconSize.HOTSPOT}, {"vpn", IconSize.VPN}, {"saver", IconSize.SAVER}, {"headset", IconSize.HEADSET}};

    private static int size(String name) {
        for (Object[] each : SIZES) if (name.contains((String) each[0])) return (Integer) each[1];
        return IconSize.ALL;
    }

    /** Puts new sizes and places to work on the icons that are already there. */
    public static void resize() { Framed.resize(); }

    /** What a bell looks like, by the end of its name in One UI's volume panel. */
    public static final String RINGS = "mtrl", VIBRATES = "vibrate_mtrl", MUTED = "mute_mtrl";

    /** One UI's bell on its 24 unit grid, this many dp across. Null when this SystemUI doesn't have it. */
    public static Drawable bell(Resources res, String which, String packageName, float size) { return bell(res, which, packageName, size, 0, 0, size); }

    @SuppressLint("DiscouragedApi")
    private static Framed bell(Resources res, String which, String packageName, float size, float left, float right, float height) {
        int id = res.getIdentifier("tw_ic_audio_noti_" + which, "drawable", packageName);
        Drawable art = id == 0 ? null : res.getDrawable(id, null);
        Outline outline = art == null ? null : Outline.of(res, id);
        if (outline == null) return null;
        Framed bell = new Framed(res, art.mutate(), outline, left, right, height, size, size, -1);
        // One UI's volume panel lays the line over the muted bell itself, so it can move.
        return MUTED.equals(which) ? bell.slash(4.9f, 19.1f, 1.5f) : bell;
    }

    /** The same at the size of the others, trimmed to its ink. */
    public static Drawable ringer(Resources res, String name, String packageName) {
        boolean muted = name.endsWith("silent");
        float unit = BELL / 24, left = muted ? 4 : 2.15f, right = muted ? 19.86f : 21.8f;
        Framed bell = bell(res, muted ? MUTED : VIBRATES, packageName, BELL, 2 - left * unit, 2 - (24 - right) * unit, HEIGHT);
        return bell != null ? bell.ink(left, right, 18).sized(IconSize.RINGER) : glyph(res, name);
    }

    /** A pixel wide and empty, so the icon it used to sit on decides the size. */
    public static Drawable nothing(Resources res) { return new Framed(res, HEIGHT); }

    /** Whether an icon is one of these, also when One UI has scaled it. */
    public static boolean ours(Object icon) {
        while (icon instanceof DrawableWrapper) icon = ((DrawableWrapper) icon).getDrawable();
        return icon instanceof Framed;
    }

    /** Lets an icon that's been moved up or down stick out of this view. */
    public static void loosen(android.view.View view) { Framed.loosen(view); }

    private static final Map<String, Path> PARSED = new java.util.concurrent.ConcurrentHashMap<>();

    /** A copy, because some of the callers move it. Reading the text is the slow part, and each icon is made many times. */
    static Path parse(String data) {
        return new Path(PARSED.computeIfAbsent(data, d -> (Path) XposedHelpers.callStaticMethod(XposedHelpers.findClass("android.util.PathParser", null), "createPathFromPathData", d)));
    }
}

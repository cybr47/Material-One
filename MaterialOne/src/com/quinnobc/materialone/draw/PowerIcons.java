package com.quinnobc.materialone.draw;

import android.content.res.Resources;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;

import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;

import java.util.LinkedHashMap;
import java.util.Map;

import de.robv.android.xposed.XposedHelpers;

/**
 * The power menu's buttons: Google's icons (Material Icons, Apache 2.0) on one accent colour, with only emergency in
 * red. They follow light and dark mode along with the card behind them.
 */
public final class PowerIcons {
    /** One UI's 64dp icons sit in a 70dp view. Google's buttons are bigger than One UI's, so ours fill it. */
    private static final int SIZE = 70, ICON = 30;
    /** SystemUI's own colours for Google's emergency button, dark and light. */
    private static final int EMERGENCY = 0xFFF55E57, ON_EMERGENCY = 0xFF3A0907, EMERGENCY_DAY = 0xFFD8372D, ON_EMERGENCY_DAY = 0xFFFFFFFF;

    private static final Map<String, String> GLYPHS = new LinkedHashMap<>();
    static {
        GLYPHS.put("tw_ic_do_poweroff", "M13,3h-2v10h2V3zM17.83,5.17l-1.42,1.42C17.99,7.86 19,9.81 19,12c0,3.87 -3.13,7 -7,7s-7,-3.13 -7,-7c0,-2.19 1.01,-4.14 2.58,-5.42L6.17,5.17C4.23,6.82 3,9.26 3,12c0,4.97 4.03,9 9,9s9,-4.03 9,-9c0,-2.74 -1.23,-5.18 -3.17,-6.83z");
        GLYPHS.put("tw_ic_do_restart", "M12,5V2L8,6l4,4V7c3.31,0 6,2.69 6,6c0,2.97 -2.17,5.43 -5,5.91v2.02c3.95,-0.49 7,-3.85 7,-7.93C20,8.58 16.42,5 12,5zM6,13c0,-1.65 0.67,-3.15 1.76,-4.24L6.34,7.34C4.9,8.79 4,10.79 4,13c0,4.08 3.05,7.44 7,7.93v-2.02C8.17,18.43 6,15.97 6,13z");
        GLYPHS.put("tw_ic_do_lockdown", "M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6v2H6c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V10c0,-1.1 -0.9,-2 -2,-2zM12,17c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2zM15.1,8H8.9V6c0,-1.71 1.39,-3.1 3.1,-3.1 1.71,0 3.1,1.39 3.1,3.1v2z");
        GLYPHS.put("tw_ic_do_emergencysos", "M20.79,9.23l-2,-3.46L14,8.54V3h-4v5.54L5.21,5.77l-2,3.46L8,12l-4.79,2.77l2,3.46L10,15.46V21h4v-5.54l4.79,2.77l2,-3.46L16,12L20.79,9.23z");
        GLYPHS.put("tw_ic_do_emergencymode", "M1,21h22L12,2L1,21zM13,18h-2v-2h2v2zM13,14h-2v-4h2v4z");
        GLYPHS.put("tw_ic_do_medicalinfo", "M20,6h-4V4c0,-1.11 -0.89,-2 -2,-2h-4C8.89,2 8,2.89 8,4v2H4C2.89,6 2,6.89 2,8v12c0,1.11 0.89,2 2,2h16c1.11,0 2,-0.89 2,-2V8C22,6.89 21.11,6 20,6zM10,4h4v2h-4V4zM16,15h-3v3h-2v-3H8v-2h3v-3h2v3h3V15z");
        GLYPHS.put("tw_ic_do_safemode", "M12,1L3,5v6c0,5.55 3.84,10.74 9,12 5.16,-1.26 9,-6.45 9,-12V5L12,1zM10,17l-4,-4 1.41,-1.41L10,14.17l6.59,-6.59L18,9l-8,8z");
        GLYPHS.put("tw_ic_do_end_session", "M17,7l-1.41,1.41L18.17,11H8v2h10.17l-2.58,2.58L17,17l5,-5zM4,5h8V3H4c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h8v-2H4V5z");
        GLYPHS.put("tw_ic_do_mobiledata", "M16,17.01V10h-2v7.01h-3L15,21l4,-3.99h-3zM9,3L5,6.99h3V14h2V6.99h3L9,3z");
    }

    private PowerIcons() {}

    public static Iterable<String> names() { return GLYPHS.keySet(); }

    public static Drawable button(Resources res, String name, boolean night) {
        boolean urgent = name.contains("emergency");
        Path glyph = (Path) XposedHelpers.callStaticMethod(XposedHelpers.findClass("android.util.PathParser", null), "createPathFromPathData", GLYPHS.get(name));
        return new RoundButton(res, urgent ? night ? EMERGENCY : EMERGENCY_DAY : Palette.color(res, Role.PRIMARY, night),
                urgent ? night ? ON_EMERGENCY : ON_EMERGENCY_DAY : Palette.color(res, Role.ON_PRIMARY, night), SIZE, ICON, glyph, null);
    }

    /** The shape of One UI's press layer, so a press darkens the button and nothing around it. */
    public static Drawable mask(Resources res) { return new RoundButton(res, 0xFF000000, 0, SIZE, ICON, null, null); }

    /** "Side button settings". The label on it is white in dark mode and black in light mode. */
    public static Drawable pill(Resources res, boolean night) {
        float dp = res.getDisplayMetrics().density;
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(night ? Palette.blend(Palette.color(res, Role.CONTAINER_HIGH, true), Palette.color(res, Role.PRIMARY_CONTAINER, true), 0.4f)
                : Palette.color(res, Role.PRIMARY_CONTAINER, false));
        shape.setCornerRadius(26 * dp);
        shape.setSize(-1, Math.round(52 * dp));
        return shape;
    }
}

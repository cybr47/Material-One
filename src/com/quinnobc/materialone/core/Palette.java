package com.quinnobc.materialone.core;

import android.R;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.os.SystemClock;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;

/** Picks where role colours come from, and reads them. */
public final class Palette {
    /** One UI's built-in value for system_primary_light when no palette has been applied. */
    private static final int STOCK_PRIMARY = 0xFF387AFF;
    /** ...and for system_accent1_600. */
    private static final int STOCK_ACCENT_600 = 0xFF4B5D8B;

    private static volatile boolean tones;

    private Palette() {}

    /** Falls back to raw palette steps if the palette moved but the role colours didn't follow. */
    public static void probe(Resources res) {
        known = new Shades[4];
        int role = res.getColor(R.color.system_primary_light, null);
        int step = res.getColor(R.color.system_accent1_600, null);
        tones = role == STOCK_PRIMARY && step != STOCK_ACCENT_600 && step != role;
    }

    public static boolean usesTones() { return tones; }

    public static int id(Role role, boolean night) { return role.id(night, tones); }

    public static int color(Resources res, Role role, boolean night) {
        Shades shades = shades(res);
        return shades == null ? res.getColor(role.id(night, tones), null) : shades.colors[role.ordinal() * 2 + (night ? 1 : 0)];
    }

    /** Two raw palette steps, for the dark panel. */
    public static int accent800(Resources res) {
        Shades shades = shades(res);
        return shades == null ? res.getColor(R.color.system_accent1_800, null) : shades.accent800;
    }

    public static int neutral900(Resources res) {
        Shades shades = shades(res);
        return shades == null ? res.getColor(R.color.system_neutral1_900, null) : shades.neutral900;
    }

    /**
     * What a Pixel mixes for itself, each as strong as it is there: the sheet behind the shade, four see-through layers for what's on it (the second one is
     * for tiles and cards), and a folder's preview and its open card.
     */
    public static final int PANEL = 0, LAYER_0 = 1, LAYER = 2, LAYER_2 = 3, LAYER_3 = 4, PREVIEW = 5, FOLDER = 6, MIXES = 7;

    public static int mix(Resources res, int which, boolean night) {
        Shades shades = shades(res);
        return shades == null ? mixed(res, which, night) : shades.mixes[which * 2 + (night ? 1 : 0)];
    }

    private static int mixed(Resources res, int which, boolean night) {
        int grey = res.getColor(R.color.system_neutral1_500, null);
        switch (which) {
            case PANEL: {
                // Three layers. The one at the bottom is the same dark grey in both modes.
                int top = alpha(res.getColor(night ? R.color.system_accent1_800 : R.color.system_accent1_100, null), night ? 0.32f : 0.4f);
                return over(over(top, alpha(tone(grey, night ? 4 : 98), night ? 0.32f : 0.4f)), alpha(0xFF404040, 0.4f));
            }
            case LAYER_0: return alpha(res.getColor(night ? R.color.system_accent1_800 : R.color.system_accent1_100, null), 0.5f);
            case LAYER: return alpha(tone(grey, night ? 6 : 98), 0.54f);
            case LAYER_2: return night ? alpha(res.getColor(R.color.system_accent1_100, null), 0.15f) : alpha(Color.WHITE, 0.32f);
            case LAYER_3: return alpha(res.getColor(night ? R.color.system_accent1_100 : R.color.system_accent1_600, null), night ? 0.1f : 0.15f);
            case PREVIEW: return night ? tone(res.getColor(R.color.system_neutral1_900, null), 12) : res.getColor(R.color.system_accent2_200, null);
            case FOLDER: return tone(res.getColor(night ? R.color.system_neutral2_900 : R.color.system_neutral1_50, null), night ? 12 : 94);
            default: throw new IllegalArgumentException();
        }
    }

    /** The same color, this light: 0 is black and 100 white. */
    public static int tone(int color, float light) { return ColorStateList.valueOf(color).withLStar(light).getDefaultColor(); }

    /** One see-through color painted over another. */
    public static int over(int top, int below) {
        float a = Color.alpha(top) / 255f, b = Color.alpha(below) / 255f * (1 - a), all = a + b;
        if (all <= 0) return 0;
        return Color.argb(Math.round(all * 255), Math.round((Color.red(top) * a + Color.red(below) * b) / all), Math.round((Color.green(top) * a + Color.green(below) * b) / all),
                Math.round((Color.blue(top) * a + Color.blue(below) * b) / all));
    }

    // ---- Colors are read while drawing, many times a frame, so they're kept.

    /** The object behind a Resources. Android makes a new one when the palette changes. */
    private static volatile Field inner;
    private static volatile Shades[] known = new Shades[4];
    private static int next;

    /** Turns the keeping on. The module's own app can't look inside Resources, and doesn't draw enough to need it. */
    public static void remember(Field implementation) { inner = implementation; }

    private static final class Shades {
        /** How long before two of them are compared with the real ones again, in case Android ever changes them in place. */
        private static final long TRUST = 1000;

        final WeakReference<Object> from;
        final int[] colors = new int[Role.values().length * 2], mixes = new int[MIXES * 2];
        final int accent800, neutral900;
        final boolean tones;
        volatile long checked;

        Shades(Object from, Resources res, boolean tones) {
            this.from = new WeakReference<>(from);
            this.tones = tones;
            for (Role role : Role.values()) {
                colors[role.ordinal() * 2] = res.getColor(role.id(false, tones), null);
                colors[role.ordinal() * 2 + 1] = res.getColor(role.id(true, tones), null);
            }
            accent800 = res.getColor(R.color.system_accent1_800, null);
            neutral900 = res.getColor(R.color.system_neutral1_900, null);
            for (int i = 0; i < mixes.length; i++) mixes[i] = mixed(res, i / 2, i % 2 == 1);
            checked = SystemClock.uptimeMillis();
        }

        boolean holds(Resources res) {
            return colors[Role.PRIMARY.ordinal() * 2] == res.getColor(Role.PRIMARY.id(false, tones), null) && accent800 == res.getColor(R.color.system_accent1_800, null);
        }
    }

    private static Shades shades(Resources res) {
        Field field = inner;
        if (field == null) return null;
        Object now;
        try {
            now = field.get(res);
        } catch (IllegalAccessException | IllegalArgumentException e) {
            return null;
        }
        Shades[] all = known;
        int at = -1;
        for (int i = 0; i < all.length; i++) {
            Shades each = all[i];
            if (each == null || each.from.get() != now || each.tones != tones) continue;
            long time = SystemClock.uptimeMillis();
            if (time - each.checked < Shades.TRUST) return each;
            if (each.holds(res)) {
                each.checked = time;
                return each;
            }
            at = i;
        }
        Shades fresh = new Shades(now, res, tones);
        all[at >= 0 ? at : (next++ & 0x7fffffff) % all.length] = fresh;
        return fresh;
    }

    /** Changes when any role does. */
    public static int print(Resources res) {
        int print = tones ? 1 : 0;
        for (Role role : Role.values()) print = (print * 31 + color(res, role, false)) * 31 + color(res, role, true);
        for (int i = 0; i < MIXES * 2; i++) print = print * 31 + mix(res, i / 2, i % 2 == 1);
        return (print * 31 + accent800(res)) * 31 + neutral900(res);
    }

    public static boolean isNight(Resources res) {
        return (res.getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    public static int alpha(int color, float a) {
        return Color.argb(Math.round(Color.alpha(color) * a), Color.red(color), Color.green(color), Color.blue(color));
    }

    public static int blend(int from, int to, float t) {
        t = Math.max(0f, Math.min(1f, t));
        return Color.argb(
                Math.round(Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t),
                Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * t),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * t),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t));
    }
}

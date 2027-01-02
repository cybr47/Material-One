package com.quinnobc.materialone.draw;

import android.content.res.Resources;

import com.quinnobc.materialone.core.ClockLook;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Prefs;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.core.Tone;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The clock's colors: the one it's in, a second one that goes with it, and one that can be read on top of these two. */
public final class Ink {
    /**
     * The hues to choose from, by their number after {@link Prefs#CLOCK_HUE}: the hue, how light it is on a dark wallpaper and how strong. Neighbors
     * would look alike if they were all as light as each other. New ones go to the end, since that number is what's stored.
     */
    private static final int[][] HUES = {{0xFFE5484D, 80, 58}, {0xFFF76B15, 80, 58}, {0xFFF5B800, 80, 58}, {0xFF46A758, 80, 58}, {0xFF12A594, 80, 58}, {0xFF0090FF, 80, 58}, {0xFF8E4EC6, 80, 58}, {0xFFE93D82, 80, 58},
            {0xFFFF6F61, 70, 62}, {0xFFFFA01E, 82, 78}, {0xFFA8C81A, 87, 74}, {0xFF1FC99A, 89, 46}, {0xFF00A8C6, 84, 52}, {0xFF4FB3FF, 72, 54}, {0xFF4757E0, 66, 62}, {0xFF6E56CF, 74, 58}, {0xFFC63CC9, 68, 78}, {0xFFD6336C, 67, 72},
            {0xFFA0643C, 62, 40}};
    /** All the choices in the order they're shown: the wallpaper's, then once around the color wheel, and somebody's own. */
    public static final int[] CHOICES = {Prefs.CLOCK_AUTO, Prefs.CLOCK_SECOND, Prefs.CLOCK_THIRD, Prefs.CLOCK_PLAIN, hue(0), hue(8), hue(1), hue(9), hue(2), hue(10), hue(3), hue(11), hue(4), hue(12), hue(13), hue(5), hue(14), hue(15), hue(6), hue(16),
            hue(7), hue(17), hue(18), Prefs.CLOCK_OWN};
    /** They're asked for before every frame, and it's always the same few. */
    private static final Map<List<Object>, Ink> KNOWN = new LinkedHashMap<>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<List<Object>, Ink> eldest) { return size() > 12; }
    };

    public final int main, soft, deep;

    public Ink(int main, int soft, int deep) {
        this.main = main;
        this.soft = soft;
        this.deep = deep;
    }

    private static int hue(int i) { return Prefs.CLOCK_HUE + i; }

    /**
     * @param light whether the wallpaper is
     * @param doze 0 on the lock screen, 1 on Always On Display
     */
    public static Ink of(Resources res, ClockLook look, boolean light, float doze) {
        Ink on = known(res, look, light, false);
        if (doze <= 0) return on;
        // Always On Display is black. Paler colors are easier on the eyes there.
        Ink dark = known(res, look, false, true);
        return new Ink(Palette.blend(on.main, dark.main, doze), Palette.blend(on.soft, dark.soft, doze), Palette.blend(on.deep, dark.deep, doze));
    }

    private static synchronized Ink known(Resources res, ClockLook look, boolean light, boolean dark) {
        // The wallpaper's colors can change at any time.
        List<Object> key = Arrays.asList(look, light, dark, Palette.color(res, Role.PRIMARY, true), res.getColor(android.R.color.system_accent3_200, null));
        Ink ink = KNOWN.get(key);
        if (ink == null) KNOWN.put(key, ink = tinted(dark ? pale(res, look) : usual(res, look, light), look, light, dark));
        return ink;
    }

    private static Ink usual(Resources res, ClockLook look, boolean light) {
        int first = Palette.color(res, Role.PRIMARY, !light), second = res.getColor(light ? android.R.color.system_accent2_600 : android.R.color.system_accent2_200, null);
        int third = res.getColor(light ? android.R.color.system_accent3_600 : android.R.color.system_accent3_200, null);
        int on = light ? 0xFFFFFFFF : Palette.color(res, Role.ON_PRIMARY, true);
        if (look.color == Prefs.CLOCK_PLAIN) return new Ink(light ? 0xFF1B1B1F : 0xFFFFFFFF, first, light ? 0xFFFFFFFF : 0xFF1B1B1F);
        if (look.color == Prefs.CLOCK_THIRD) return new Ink(third, first, light ? 0xFFFFFFFF : res.getColor(android.R.color.system_accent3_800, null));
        if (look.color == Prefs.CLOCK_SECOND) return new Ink(second, first, light ? 0xFFFFFFFF : res.getColor(android.R.color.system_accent2_800, null));
        if (look.color == Prefs.CLOCK_OWN) return with(look.own);
        if (!has(look)) return new Ink(first, third, on);
        int[] it = HUES[look.color - Prefs.CLOCK_HUE];
        float more = (it[1] - 80) * 0.5f;
        if (light) return new Ink(Tone.of(it[0], 42 + more, it[2]), Tone.of(it[0], 60 + more, it[2]), 0xFFFFFFFF);
        return new Ink(Tone.of(it[0], it[1], it[2]), it[1] > 82 ? Tone.of(it[0], it[1] - 18, it[2]) : Tone.of(it[0], it[1] + 12, 26), Tone.of(it[0], it[1] < 65 ? 10 : 18, 30));
    }

    private static Ink pale(Resources res, ClockLook look) {
        int first = Palette.color(res, Role.PRIMARY_CONTAINER, false), second = res.getColor(android.R.color.system_accent2_100, null), third = res.getColor(android.R.color.system_accent3_100, null);
        if (look.color == Prefs.CLOCK_PLAIN) return new Ink(0xFFFFFFFF, first, 0xFF000000);
        if (look.color == Prefs.CLOCK_THIRD) return new Ink(third, first, 0xFF000000);
        if (look.color == Prefs.CLOCK_SECOND) return new Ink(second, first, 0xFF000000);
        // A dark one couldn't be seen anymore.
        if (look.color == Prefs.CLOCK_OWN) return with(Tone.tone(look.own) < 62 ? Tone.exactly(look.own, 62, Tone.strength(look.own)) : look.own);
        if (!has(look)) return new Ink(first, third, 0xFF000000);
        int[] it = HUES[look.color - Prefs.CLOCK_HUE];
        float more = (it[1] - 80) * 0.6f;
        return new Ink(Tone.of(it[0], 90 + more, it[2] * 0.52f), Tone.of(it[0], 80 + more, it[2]), 0xFF000000);
    }

    private static boolean has(ClockLook look) { return look.color >= Prefs.CLOCK_HUE && look.color < Prefs.CLOCK_HUE + HUES.length; }

    /** One color, exactly as it is, and two that go with it. */
    private static Ink with(int main) {
        float tone = Tone.tone(main);
        return new Ink(main, Tone.of(main, tone < 82 ? tone + 16 : tone - 20, 0.8f * Tone.strength(main)), over(main));
    }

    private static int over(int main) { return Tone.tone(main) < 58 ? 0xFFFFFFFF : Tone.of(main, 14, 30); }

    /** The two sliders. */
    private static Ink tinted(Ink ink, ClockLook look, boolean light, boolean dark) {
        if (!look.tints() || look.strength == 0 && look.shade == 0) return ink;
        float strength = look.strength / 100f, shade = look.shade / 100f;
        // For what a hue can be at its best there has to be more of it than there is in a pale one.
        int hue = has(look) ? HUES[look.color - Prefs.CLOCK_HUE][0] : ink.main;
        int main = tint(ink.main, hue, strength, shade, light, dark), soft = tint(ink.soft, has(look) ? hue : ink.soft, strength, shade, light, dark);
        // At either end they'd be the same.
        if (has(look) && Math.abs(Tone.tone(main) - Tone.tone(soft)) < 10) soft = Tone.of(soft, Tone.tone(main) > 60 ? Tone.tone(main) - 16 : Tone.tone(main) + 16, 100);
        return new Ink(main, soft, dark ? 0xFF000000 : over(main));
    }

    private static int tint(int color, int hue, float strength, float shade, boolean light, boolean dark) {
        float tone = Tone.tone(color), much = Tone.strength(color);
        if (strength > 0) {
            // The strongest blue isn't a light one. It still has to stand out from what's behind it.
            float best = light ? Math.min(55, Tone.vivid(hue)) : Math.max(dark ? 62 : 52, Tone.vivid(hue));
            tone += (best - tone) * strength;
            much += (Math.max(much, 110) - much) * strength;
        } else much *= 1 + 0.88f * strength;
        float end = light ? shade < 0 ? 10 : 66 : shade < 0 ? dark ? 50 : 38 : 97;
        // A step to where it already is, or past that, wouldn't do anything.
        if (shade < 0 ? end < tone : end > tone) tone += (end - tone) * Math.abs(shade);
        return Tone.exactly(much > Tone.strength(color) ? hue : color, tone, much);
    }

    /** A light one needs a little help on a light part of the picture. */
    static boolean bright(int color) { return (color >> 16 & 255) * 3 + (color >> 8 & 255) * 6 + (color & 255) > 1280; }

    @Override public boolean equals(Object other) { return other instanceof Ink && ((Ink) other).main == main && ((Ink) other).soft == soft && ((Ink) other).deep == deep; }

    @Override public int hashCode() { return main * 31 * 31 + soft * 31 + deep; }
}

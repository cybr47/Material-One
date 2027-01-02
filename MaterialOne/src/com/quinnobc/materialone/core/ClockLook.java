package com.quinnobc.materialone.core;

import java.util.Map;

/** Everything there is to set about the lock screen's clock, the way it's stored. */
public final class ClockLook {
    /** See the numbers in {@link Prefs}. */
    public final int style, color;
    /** From -100 to 100: thinner or thicker, stronger or paler, and darker or lighter than usual. */
    public final int weight, strength, shade;
    /** The color for {@link Prefs#CLOCK_OWN}. */
    public final int own;
    /** Large when there's room for it. */
    public final boolean large;

    public ClockLook(int style, int weight, int color, int own, int strength, int shade, boolean large) {
        this.style = style;
        this.weight = weight;
        this.color = color;
        this.own = own;
        this.strength = strength;
        this.shade = shade;
        this.large = large;
    }

    public static ClockLook of(Map<String, ?> all) {
        int style = number(all, Prefs.CLOCK_STYLE, Prefs.CLOCK_ROUND), weight = number(all, Prefs.CLOCK_WEIGHT, 0);
        // Up to 0.37 two more styles were the first one in another weight.
        if (style == 1) weight = heft(800 + (weight < 0 ? 700 : 100) * weight / 100);
        if (style == 2) weight = heft(210 + (weight < 0 ? 110 : 690) * weight / 100);
        if (style == 1 || style == 2) style = Prefs.CLOCK_ROUND;
        return new ClockLook(style, weight, number(all, Prefs.CLOCK_COLOR, Prefs.CLOCK_AUTO), number(all, Prefs.CLOCK_OWN_COLOR, 0xFF6750A4) | 0xFF000000, number(all, Prefs.CLOCK_STRENGTH, 0), number(all, Prefs.CLOCK_SHADE, 0),
                !(all.get(Prefs.CLOCK_LARGE) instanceof Boolean) || (Boolean) all.get(Prefs.CLOCK_LARGE));
    }

    /** What the slider has to be at for one of the font's weights, from 100 to 900. The first style has 490 in the middle. */
    private static int heft(int weight) { return Math.round((weight < 490 ? (weight - 490) / 390f : (weight - 490) / 410f) * 20) * 5; }

    private static int number(Map<String, ?> all, String key, int or) { return all.get(key) instanceof Integer ? (Integer) all.get(key) : or; }

    public ClockLook style(int style, int weight) { return new ClockLook(style, weight, color, own, strength, shade, large); }

    public ClockLook color(int color, int own) { return new ClockLook(style, weight, color, own, strength, shade, large); }

    public ClockLook tint(int strength, int shade) { return new ClockLook(style, weight, color, own, strength, shade, large); }

    /** White and a color that somebody has picked stay just like that. */
    public boolean tints() { return color != Prefs.CLOCK_PLAIN && color != Prefs.CLOCK_OWN; }

    @Override public boolean equals(Object other) {
        if (!(other instanceof ClockLook)) return false;
        ClockLook it = (ClockLook) other;
        return it.style == style && it.weight == weight && it.color == color && it.own == own && it.strength == strength && it.shade == shade && it.large == large;
    }

    @Override public int hashCode() { return ((((style * 31 + weight) * 31 + color) * 31 + own) * 31 + strength) * 31 + shade; }
}

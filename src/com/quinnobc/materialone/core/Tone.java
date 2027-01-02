package com.quinnobc.materialone.core;

import android.graphics.Color;

/** Turns any colour into a Material-style tone: same hue, chosen lightness, limited strength. Works in CIE Lab. */
public final class Tone {
    private Tone() {}

    /** @param tone 0 is black, 100 white. @param strength the most chroma to keep. */
    public static int of(int color, float tone, float strength) {
        double[] lab = lab(color);
        double chroma = Math.hypot(lab[1], lab[2]);
        return fit(tone, lab[1], lab[2], chroma == 0 ? 0 : Math.min(1, strength / chroma));
    }

    /** As strong as asked for, also when the color itself is paler than that. Grays stay gray. */
    public static int exactly(int color, float tone, float strength) {
        double[] lab = lab(color);
        double chroma = Math.hypot(lab[1], lab[2]);
        return fit(tone, lab[1], lab[2], chroma < 2 ? 0 : strength / chroma);
    }

    public static float tone(int color) { return (float) lab(color)[0]; }

    public static float strength(int color) {
        double[] lab = lab(color);
        return (float) Math.hypot(lab[1], lab[2]);
    }

    /** Where a hue can be at its strongest. That's light for a yellow and dark for a blue. */
    public static float vivid(int color) {
        float best = 50, most = 0;
        for (int tone = 30; tone <= 90; tone += 3) {
            float strength = strength(exactly(color, tone, 130));
            if (strength <= most) continue;
            most = strength;
            best = tone;
        }
        return best;
    }

    private static int fit(float tone, double u, double v, double keep) {
        // If the screen can't show it that strong at this lightness, fade it rather than change its hue.
        for (int i = 0; i < 20; i++, keep *= 0.9) {
            int out = rgb(tone, u * keep, v * keep);
            if (out != 0) return out;
        }
        return rgb(tone, 0, 0);
    }

    private static double[] lab(int color) {
        double r = linear(Color.red(color)), g = linear(Color.green(color)), b = linear(Color.blue(color));
        double x = f((0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / 0.95047);
        double y = f(0.2126729 * r + 0.7151522 * g + 0.0721750 * b);
        double z = f((0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / 1.08883);
        return new double[]{116 * y - 16, 500 * (x - y), 200 * (y - z)};
    }

    /** Zero if the colour doesn't exist in sRGB. */
    private static int rgb(double l, double a, double b) {
        double fy = (l + 16) / 116, x = 0.95047 * back(fy + a / 500), y = back(fy), z = 1.08883 * back(fy - b / 200);
        double r = 3.2404542 * x - 1.5371385 * y - 0.4985314 * z, g = -0.9692660 * x + 1.8760108 * y + 0.0415560 * z, c = 0.0556434 * x - 0.2040259 * y + 1.0572252 * z;
        double slack = 0.002;
        if ((a != 0 || b != 0) && (Math.min(r, Math.min(g, c)) < -slack || Math.max(r, Math.max(g, c)) > 1 + slack)) return 0;
        return Color.rgb(gamma(r), gamma(g), gamma(c));
    }

    private static double linear(int channel) {
        double v = channel / 255.0;
        return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    private static int gamma(double v) {
        v = Math.max(0, Math.min(1, v));
        return (int) Math.round(255 * (v <= 0.0031308 ? v * 12.92 : 1.055 * Math.pow(v, 1 / 2.4) - 0.055));
    }

    private static double f(double t) { return t > 216.0 / 24389 ? Math.cbrt(t) : (24389.0 / 27 * t + 16) / 116; }

    private static double back(double t) { return t * t * t > 216.0 / 24389 ? t * t * t : (116 * t - 16) * 27 / 24389; }
}

package com.quinnobc.materialone.draw;

import android.R;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import com.quinnobc.materialone.core.Palette;

/** Gives a picture in red, yellow, green and blue the same four parts in palette colors, as on a Pixel's search bar. */
public final class LogoTint {
    private static final float[] HUES = {5, 45, 135, 217, 365};

    private LogoTint() {}

    /** Null when the picture isn't in those colors. {@code dark} is what it's on. */
    public static Drawable of(Resources res, Drawable logo, int width, int height, boolean dark) {
        int w = logo.getIntrinsicWidth() > 0 ? logo.getIntrinsicWidth() : width, h = logo.getIntrinsicHeight() > 0 ? logo.getIntrinsicHeight() : height;
        if (w < 12 || h < 12 || w > 400 || h > 400) return null;
        Bitmap b = Bitmap.createBitmap(w * 2, h * 2, Bitmap.Config.ARGB_8888);
        Rect before = logo.copyBounds();
        logo.setBounds(0, 0, w * 2, h * 2);
        logo.draw(new Canvas(b));
        logo.setBounds(before);
        int[] p = new int[w * h * 4];
        b.getPixels(p, 0, w * 2, 0, 0, w * 2, h * 2);
        if (!colorful(p)) return null;
        int[] to = colors(res, dark);
        float[] hsv = new float[3];
        for (int i = 0; i < p.length; i++) {
            if (p[i] >>> 24 == 0) continue;
            Color.colorToHSV(p[i], hsv);
            // White and gray parts stay.
            p[i] = p[i] & 0xFF000000 | Palette.blend(p[i], turn(hsv[0], to), Math.min(1, hsv[1] / 0.35f)) & 0xFFFFFF;
        }
        b.setPixels(p, 0, w * 2, 0, 0, w * 2, h * 2);
        b.setDensity(res.getDisplayMetrics().densityDpi * 2);
        return new BitmapDrawable(res, b);
    }

    private static boolean colorful(int[] p) {
        int[] parts = new int[4];
        int seen = 0, colored = 0;
        float[] hsv = new float[3];
        for (int c : p) {
            if (c >>> 24 < 0x80) continue;
            seen++;
            Color.colorToHSV(c, hsv);
            if (hsv[1] < 0.4f || hsv[2] < 0.3f) continue;
            colored++;
            parts[hsv[0] < 25 || hsv[0] > 330 ? 0 : hsv[0] < 75 ? 1 : hsv[0] < 175 ? 2 : hsv[0] < 250 ? 3 : 0]++;
        }
        if (seen < p.length / 20 || colored < seen * 0.6f) return false;
        for (int part : parts) if (part < colored * 0.04f) return false;
        return true;
    }

    /** For red, yellow, green and blue. */
    private static int[] colors(Resources res, boolean night) {
        int[] ids = night ? new int[]{R.color.system_accent1_200, R.color.system_accent2_500, R.color.system_accent1_300, R.color.system_accent3_300}
                : new int[]{R.color.system_accent1_600, R.color.system_accent2_300, R.color.system_accent1_500, R.color.system_accent3_400};
        int[] out = new int[ids.length];
        for (int i = 0; i < ids.length; i++) out[i] = res.getColor(ids[i], null);
        return out;
    }

    private static int turn(float hue, int[] to) {
        if (hue < HUES[0]) hue += 360;
        int i = 0;
        while (i < 3 && hue > HUES[i + 1]) i++;
        return Palette.blend(to[i], to[(i + 1) % 4], (hue - HUES[i]) / (HUES[i + 1] - HUES[i]));
    }
}

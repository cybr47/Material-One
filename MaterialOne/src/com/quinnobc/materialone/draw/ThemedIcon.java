package com.quinnobc.materialone.draw;

import android.R;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;

import java.util.Arrays;

/**
 * App icons in two palette colors, like a Pixel's themed icons.
 *
 * Many apps bring a one-color version of their logo, and that's used when there is one. For the rest it's worked out
 * from the normal icon: find the background's color, see how far every other pixel is from it, and keep what stands out.
 * What's lighter and what's darker than the background don't mix, or a clock's hands would vanish into its face.
 */
public final class ThemedIcon {
    /** Pixels across a finished icon, and across a whole layer, which is half as big again. */
    private static final int SIZE = 192, LAYER = 288;
    /** An icon's radius, on One UI's grid. */
    private static final float PLATE = SIZE * 0.49f;

    private ThemedIcon() {}

    /** Pixel's themed icon colors, straight from the palette's steps. */
    public static int back(Resources res, boolean night) { return res.getColor(night ? R.color.system_accent2_800 : R.color.system_accent1_100, null); }

    public static int ink(Resources res, boolean night) { return res.getColor(night ? R.color.system_accent1_200 : R.color.system_accent1_700, null); }

    /** Whether an app brings its own one-color logo. */
    public static boolean ready(Drawable raw) { return raw instanceof AdaptiveIconDrawable && ((AdaptiveIconDrawable) raw).getMonochrome() != null; }

    /** The app's own logo, or one made from the icon's layers. Null when it isn't that kind of icon. */
    public static Drawable of(Resources res, Drawable raw, boolean night) {
        if (!(raw instanceof AdaptiveIconDrawable)) return null;
        AdaptiveIconDrawable icon = (AdaptiveIconDrawable) raw;
        Drawable own = icon.getMonochrome();
        if (own != null) {
            Drawable logo = own.getConstantState() == null ? own.mutate() : own.getConstantState().newDrawable(res).mutate();
            logo.setTint(ink(res, night));
            return put(res, logo, night);
        }
        int[] behind = layer(icon.getBackground(), null), whole = layer(icon.getBackground(), icon.getForeground());
        float[] back = lab(behind), all = lab(whole);
        float[] mask = covered(back, all) ? null : keep(minus(all, back), 1);
        if (mask == null) mask = flat(all, 1);
        return put(res, new Ink(alpha(mask, SIZE, LAYER), ink(res, night)), night);
    }

    /** For icons that only exist as a finished picture: old ones on a plate, and Samsung's clock and calendar. */
    public static Drawable picture(Resources res, Drawable icon, boolean night) {
        // One UI shades the rim of a finished icon.
        float[] mask = flat(lab(pixels(icon)), 0.95f);
        return put(res, new Ink(alpha(mask, SIZE, LAYER), ink(res, night)), night);
    }

    private static Drawable put(Resources res, Drawable logo, boolean night) {
        GradientDrawable plate = new GradientDrawable();
        plate.setColor(back(res, night));
        // The icon takes its size from here when the logo hasn't got one.
        plate.setSize(LAYER, LAYER);
        return new AdaptiveIconDrawable(plate, logo);
    }

    // ---- From an icon to pixels

    /** The middle of a layer, which is the part that shows. */
    private static int[] layer(Drawable below, Drawable above) {
        Bitmap b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(0xFFFFFFFF);
        int out = (LAYER - SIZE) / 2;
        for (Drawable d : new Drawable[]{below, above}) if (d != null) paint(d, c, -out, SIZE + out);
        return read(b);
    }

    private static int[] pixels(Drawable icon) {
        Bitmap b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        paint(icon, new Canvas(b), 0, SIZE);
        int[] p = read(b);
        // A logo without a plate: put it on whichever of black and white it shows up on.
        long light = 0, seen = 0;
        for (int each : p) {
            if (each >>> 24 < 0x80) continue;
            seen++;
            light += (each >> 16 & 0xFF) * 3 + (each >> 8 & 0xFF) * 6 + (each & 0xFF);
        }
        int plate = seen > 0 && light / seen > 2300 ? 0xFF202020 : 0xFFFFFFFF;
        for (int i = 0; i < p.length; i++) p[i] = over(p[i], plate);
        return p;
    }

    private static void paint(Drawable d, Canvas c, int from, int to) {
        Rect before = d.copyBounds();
        d.setBounds(from, from, to, to);
        d.draw(c);
        d.setBounds(before);
    }

    private static int[] read(Bitmap b) {
        int[] p = new int[SIZE * SIZE];
        b.getPixels(p, 0, SIZE, 0, 0, SIZE, SIZE);
        b.recycle();
        return p;
    }

    private static int over(int top, int below) {
        int a = top >>> 24, out = 0xFF000000;
        if (a == 0xFF) return top;
        for (int s = 0; s <= 16; s += 8) out |= ((top >> s & 0xFF) * a + (below >> s & 0xFF) * (255 - a)) / 255 << s;
        return out;
    }

    // ---- Colors as the eye sees them (Oklab, with color counting a bit more than lightness)

    private static final float[] LINEAR = new float[256];
    static {
        for (int i = 0; i < 256; i++) {
            float c = i / 255f;
            LINEAR[i] = c <= 0.04045f ? c / 12.92f : (float) Math.pow((c + 0.055) / 1.055, 2.4);
        }
    }

    private static float[] lab(int[] p) {
        float[] out = new float[p.length * 3];
        int last = 0;
        boolean any = false;
        for (int i = 0; i < p.length; i++) {
            if (any && p[i] == last) {
                System.arraycopy(out, i * 3 - 3, out, i * 3, 3);
                continue;
            }
            any = true;
            last = p[i];
            float r = LINEAR[last >> 16 & 0xFF], g = LINEAR[last >> 8 & 0xFF], b = LINEAR[last & 0xFF];
            double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b), m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b),
                    s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
            out[i * 3] = (float) (0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s);
            out[i * 3 + 1] = (float) (1.3 * (1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s));
            out[i * 3 + 2] = (float) (1.3 * (0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s));
        }
        return out;
    }

    private static float[] minus(float[] a, float[] b) {
        float[] out = new float[a.length];
        for (int i = 0; i < a.length; i++) out[i] = a[i] - b[i];
        return out;
    }

    private static float far(float[] v, int i) { return (float) Math.sqrt(v[i * 3] * v[i * 3] + v[i * 3 + 1] * v[i * 3 + 1] + v[i * 3 + 2] * v[i * 3 + 2]); }

    /** From the middle, 1 at the icon's edge. */
    private static float away(int i) {
        float x = i % SIZE + 0.5f - SIZE / 2f, y = i / SIZE + 0.5f - SIZE / 2f;
        return (float) Math.sqrt(x * x + y * y) / PLATE;
    }

    private static boolean ring(int i) {
        float r = away(i);
        return r > 0.85f && r < 0.94f;
    }

    /** Whether the front layer has a background of its own, so the real one never shows. */
    private static boolean covered(float[] back, float[] all) {
        float[] v = minus(all, back);
        int ring = 0, changed = 0;
        for (int i = 0; i < SIZE * SIZE; i++) {
            if (!ring(i)) continue;
            ring++;
            if (far(v, i) > 0.06f) changed++;
        }
        return changed > ring * 0.55f;
    }

    // ---- Finding the logo

    /**
     * No layers to go by, so the background is whatever runs around the edge. It may be a gradient: fit a plane through
     * those pixels, leaving out the ones that belong to the logo.
     */
    private static float[] flat(float[] lab, float reach) {
        int[] ring = new int[SIZE * SIZE];
        int n = 0;
        for (int i = 0; i < SIZE * SIZE; i++) if (ring(i)) ring[n++] = i;
        double[][] plane = new double[3][3];
        for (int k = 0; k < 3; k++) {
            float[] one = new float[n];
            for (int i = 0; i < n; i++) one[i] = lab[ring[i] * 3 + k];
            Arrays.sort(one);
            plane[k][0] = one[n / 2];
        }
        float limit = 0.16f;
        boolean steady = true;
        for (int round = 0; round < 4; round++) {
            boolean[] in = new boolean[n];
            int kept = 0;
            float[] off = new float[n];
            for (int i = 0; i < n; i++) {
                off[i] = miss(lab, plane, ring[i]);
                in[i] = off[i] < limit;
                if (in[i]) kept++;
            }
            if (kept < n * 0.35f) {
                steady = round > 0;
                break;
            }
            plane = fit(lab, ring, n, in);
            float[] good = new float[kept];
            for (int i = 0, j = 0; i < n; i++) if (in[i]) good[j++] = miss(lab, plane, ring[i]);
            Arrays.sort(good);
            limit = Math.max(0.03f, good[kept / 2] * 2.5f);
        }
        if (!steady) return shades(lab, reach);
        float[] v = new float[lab.length];
        for (int i = 0; i < SIZE * SIZE; i++) for (int k = 0; k < 3; k++) v[i * 3 + k] = lab[i * 3 + k] - at(plane[k], i);
        float[] mask = keep(v, reach);
        return mask == null ? shades(lab, reach) : mask;
    }

    private static float at(double[] p, int i) { return (float) (p[0] + p[1] * ((i % SIZE) / (SIZE / 2f) - 1) + p[2] * ((i / SIZE) / (SIZE / 2f) - 1)); }

    private static float miss(float[] lab, double[][] plane, int i) {
        float sum = 0;
        for (int k = 0; k < 3; k++) {
            float d = lab[i * 3 + k] - at(plane[k], i);
            sum += d * d;
        }
        return (float) Math.sqrt(sum);
    }

    /** Least squares for value = a + b x + c y, each of the three channels. */
    private static double[][] fit(float[] lab, int[] ring, int n, boolean[] in) {
        double s = 0, sx = 0, sy = 0, sxx = 0, sxy = 0, syy = 0;
        double[] v = new double[3], vx = new double[3], vy = new double[3];
        for (int i = 0; i < n; i++) {
            if (!in[i]) continue;
            double x = (ring[i] % SIZE) / (SIZE / 2f) - 1, y = (ring[i] / SIZE) / (SIZE / 2f) - 1;
            s++;
            sx += x;
            sy += y;
            sxx += x * x;
            sxy += x * y;
            syy += y * y;
            for (int k = 0; k < 3; k++) {
                double c = lab[ring[i] * 3 + k];
                v[k] += c;
                vx[k] += c * x;
                vy[k] += c * y;
            }
        }
        double c00 = sxx * syy - sxy * sxy, c01 = sxy * sy - sx * syy, c02 = sx * sxy - sxx * sy, det = s * c00 + sx * c01 + sy * c02;
        double c11 = s * syy - sy * sy, c12 = sx * sy - s * sxy, c22 = s * sxx - sx * sx;
        double[][] out = new double[3][3];
        for (int k = 0; k < 3; k++) {
            if (Math.abs(det) < 1e-6) {
                out[k][0] = v[k] / s;
                continue;
            }
            out[k][0] = (v[k] * c00 + vx[k] * c01 + vy[k] * c02) / det;
            out[k][1] = (v[k] * c01 + vx[k] * c11 + vy[k] * c12) / det;
            out[k][2] = (v[k] * c02 + vx[k] * c12 + vy[k] * c22) / det;
        }
        return out;
    }

    /** How strongly each pixel belongs to the logo, 0 to 1. Null if nothing stands out. */
    private static float[] keep(float[] v, float reach) {
        int n = SIZE * SIZE;
        double[] up = new double[3], down = new double[3];
        double ups = 0, downs = 0;
        for (int i = 0; i < n; i++) {
            if (away(i) > reach) continue;
            float d = far(v, i);
            if (d < 0.035f) continue;
            // A big pale shape counts for more than a small black one.
            float w = Math.min(d / 0.15f, 1);
            boolean lighter = v[i * 3] > 0;
            for (int k = 0; k < 3; k++) (lighter ? up : down)[k] += v[i * 3 + k] * w;
            if (lighter) ups += w;
            else downs += w;
        }
        double[] axis = ups > downs ? up : down;
        double length = Math.sqrt(axis[0] * axis[0] + axis[1] * axis[1] + axis[2] * axis[2]);
        if (length == 0) return null;
        float[] e = new float[n], ink = new float[n];
        int inked = 0;
        for (int i = 0; i < n; i++) {
            if (away(i) > reach) continue;
            float d = far(v, i);
            if (d < 0.01f) continue;
            float same = (float) ((v[i * 3] * axis[0] + v[i * 3 + 1] * axis[1] + v[i * 3 + 2] * axis[2]) / (length * d));
            e[i] = d * clamp((same + 0.1f) / 0.35f);
            if (e[i] > 0.05f) ink[inked++] = e[i];
        }
        if (inked < n * 0.004f) return null;
        Arrays.sort(ink, 0, inked);
        float full = ink[(int) (inked * 0.8f)], top = ink[(int) (inked * 0.97f)];
        // A bright sign on a paler shape: keep the two apart, with the shape still easy to see.
        boolean two = top > full * 1.6f;
        if (two) full = top;
        float sum = 0;
        for (int i = 0; i < n; i++) {
            e[i] = clamp((e[i] / full - 0.14f) / 0.6f);
            if (two) e[i] = (float) Math.pow(e[i], 0.6);
            sum += e[i];
        }
        // Nearly all of it stands out, so that wasn't the background.
        return sum > n * 0.7f ? null : e;
    }

    /** For photos and the like: the whole picture, in shades of the logo's color. */
    private static float[] shades(float[] lab, float reach) {
        int n = SIZE * SIZE, m = 0;
        float[] all = new float[n];
        for (int i = 0; i < n; i++) if (away(i) <= reach) all[m++] = lab[i * 3];
        Arrays.sort(all, 0, m);
        float low = all[(int) (m * 0.04f)], high = all[(int) (m * 0.96f)];
        float[] out = new float[n];
        // One plain color, so there's nothing to show.
        if (high - low < 0.03f) return out;
        for (int i = 0; i < n; i++) if (away(i) <= reach) out[i] = clamp((high - lab[i * 3]) / (high - low));
        return out;
    }

    private static float clamp(float f) { return f < 0 ? 0 : f > 1 ? 1 : f; }

    private static Bitmap alpha(float[] mask, int size, int box) {
        int[] p = new int[mask.length];
        for (int i = 0; i < p.length; i++) p[i] = Math.round(mask[i] * 255) << 24 | 0xFFFFFF;
        Bitmap out = Bitmap.createBitmap(box, box, Bitmap.Config.ARGB_8888);
        out.setPixels(p, 0, size, (box - size) / 2, (box - size) / 2, size, size);
        return out;
    }

    /** A logo as a picture, in any color. */
    private static final class Ink extends Drawable {
        private final Bitmap logo;
        private final int color;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        Ink(Bitmap logo, int color) {
            this.logo = logo;
            this.color = color;
            paint.setColorFilter(new android.graphics.BlendModeColorFilter(color, android.graphics.BlendMode.SRC_IN));
        }

        @Override public void draw(Canvas canvas) { canvas.drawBitmap(logo, null, getBounds(), paint); }

        @Override public int getIntrinsicWidth() { return LAYER; }

        @Override public int getIntrinsicHeight() { return LAYER; }

        @Override public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override public void setColorFilter(ColorFilter filter) {
            paint.setColorFilter(filter != null ? filter : new android.graphics.BlendModeColorFilter(color, android.graphics.BlendMode.SRC_IN));
            invalidateSelf();
        }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

        @Override public ConstantState getConstantState() {
            return new ConstantState() {
                @Override public Drawable newDrawable() { return new Ink(logo, color); }

                @Override public int getChangingConfigurations() { return 0; }
            };
        }
    }
}

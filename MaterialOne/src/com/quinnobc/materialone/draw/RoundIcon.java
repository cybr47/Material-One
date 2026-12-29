package com.quinnobc.materialone.draw;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Turns a finished app icon into a circle, whoever made it: One UI, a Theme Park theme or an icon pack.
 *
 * Only an icon that fills a plate gets cut, down to the largest circle that fits in it. A logo without a plate has a
 * shape of its own, and a circle would slice bits off it.
 */
public final class RoundIcon {
    /** Android's icon grid is 100 units wide. One UI's shape runs from 1 to 99 on it, so this does too. */
    public static final float GRID = 100;
    private static final float RADIUS = 49;
    private static final int SOLID = 0xC0, FAINT = 0x18;

    /** The same picture comes by many times, and a null answer means it was fine as it is. */
    private static final Map<Bitmap, WeakReference<Bitmap>> seen = new WeakHashMap<>();

    private RoundIcon() {}

    public static Path mask() {
        Path circle = new Path();
        circle.addCircle(GRID / 2, GRID / 2, RADIUS, Path.Direction.CW);
        return circle;
    }

    /** The same drawable with a round picture in it, or untouched. */
    public static Drawable of(Drawable icon) {
        if (icon == null || icon instanceof AdaptiveIconDrawable || icon instanceof Animatable) return icon;
        if (!(icon instanceof BitmapDrawable)) return flat(icon);
        Bitmap stock = ((BitmapDrawable) icon).getBitmap();
        Bitmap round = of(stock);
        if (round == stock) return icon;
        BitmapDrawable out = (BitmapDrawable) icon.mutate();
        out.setBitmap(round);
        return out;
    }

    /** Any other kind of drawable, as a picture, if a circle suits it. */
    public static Drawable flat(Drawable icon) {
        int w = icon.getIntrinsicWidth(), h = icon.getIntrinsicHeight();
        if (w < 24 || w != h || w > 1024) return icon;
        Bitmap picture = Bitmap.createBitmap(w, w, Bitmap.Config.ARGB_8888);
        Rect before = icon.copyBounds();
        icon.setBounds(0, 0, w, w);
        icon.draw(new Canvas(picture));
        icon.setBounds(before);
        Bitmap round = cut(picture);
        if (round == picture) return icon;
        BitmapDrawable out = new BitmapDrawable((Resources) null, round);
        // One pixel stays one pixel, whatever the screen.
        out.setTargetDensity(round.getDensity());
        return out;
    }

    /** The picture itself when there's nothing to do. */
    public static Bitmap of(Bitmap stock) {
        if (stock == null || stock.isRecycled()) return stock;
        Bitmap round;
        synchronized (seen) {
            WeakReference<Bitmap> known = seen.get(stock);
            if (known == null || known.get() == null) {
                round = cut(stock);
                seen.put(stock, new WeakReference<>(round));
                // What comes out may come back in.
                if (round != stock) seen.put(round, new WeakReference<>(round));
            } else {
                round = known.get();
            }
        }
        return round;
    }

    private static Bitmap cut(Bitmap stock) {
        int w = stock.getWidth(), h = stock.getHeight();
        if (w < 24 || w != h || w > 1024) return stock;
        Bitmap soft = stock.getConfig() == Bitmap.Config.HARDWARE ? stock.copy(Bitmap.Config.ARGB_8888, false) : stock;
        if (soft == null) return stock;
        int[] p = new int[w * w];
        soft.getPixels(p, 0, w, 0, 0, w, w);
        int left = w, top = w, right = -1, bottom = -1;
        for (int y = 0; y < w; y++) {
            for (int x = 0; x < w; x++) {
                if (p[y * w + x] >>> 24 < 0x80) continue;
                if (x < left) left = x;
                if (x > right) right = x;
                if (y < top) top = y;
                if (y > bottom) bottom = y;
            }
        }
        float across = right - left + 1, down = bottom - top + 1;
        // Small, or not as wide as it's tall: not a plate.
        if (across < 0.6f * w || Math.abs(across - down) > 0.04f * w) return stock;
        float cx = (left + right + 1) / 2f, cy = (top + bottom + 1) / 2f, r = Math.min(across, down) / 2;
        for (int i = 0; i < 32; i++) if (alpha(p, w, cx, cy, r * 0.94f, i * 11.25f) < SOLID) return stock;
        int corners = 0;
        for (int i = 0; i < 4; i++) if (alpha(p, w, cx, cy, r * 1.08f, 45 + 90 * i) > FAINT) corners++;
        // None and it's round already. One is a badge on a round icon.
        if (corners < 3) return stock;

        Bitmap out = Bitmap.createBitmap(w, w, Bitmap.Config.ARGB_8888);
        out.setDensity(stock.getDensity());
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        paint.setShader(new BitmapShader(soft, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        // A hair inside, so none of the plate's own soft edge shows.
        new Canvas(out).drawCircle(cx, cy, r - w / 384f, paint);
        Bitmap fast = stock.getConfig() == Bitmap.Config.HARDWARE ? out.copy(Bitmap.Config.HARDWARE, false) : null;
        return fast == null ? out : fast;
    }

    private static int alpha(int[] p, int w, float cx, float cy, float r, float degrees) {
        double a = Math.toRadians(degrees);
        int x = (int) (cx + r * Math.cos(a)), y = (int) (cy + r * Math.sin(a));
        return x < 0 || y < 0 || x >= w || y >= w ? 0 : p[y * w + x] >>> 24;
    }
}

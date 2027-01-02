package com.quinnobc.materialone.draw;

import android.content.res.AssetManager;
import android.graphics.Canvas;
import android.graphics.Paint;

import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Prefs;

import java.io.IOException;

/** One look for the lock screen's clock: small in a corner, large in the middle, and everything on the way from one to the other. */
public abstract class Face {
    /** What it says. */
    public static final class Time {
        /** Like "9:30", and the same as "0930". */
        final String text, four;
        final int hour, minute;

        public Time(int hour, int minute) {
            this.hour = hour;
            this.minute = minute;
            text = hour + ":" + minute / 10 + minute % 10;
            four = (hour < 10 ? "0" : "") + hour + minute / 10 + minute % 10;
        }

        @Override public boolean equals(Object other) { return other instanceof Time && ((Time) other).four.equals(four); }

        @Override public int hashCode() { return four.hashCode(); }

        @Override public String toString() { return text; }
    }

    /** Where it goes, in pixels. */
    public static final class Spot {
        /** The small one's left, top and size. */
        float x, y, small;
        /** The large one's middle, top and size. */
        float middle, top, large;
        /** 0 is small, 1 is large. */
        float t;

        public Spot small(float x, float y, float size) {
            this.x = x;
            this.y = y;
            small = size;
            return this;
        }

        public Spot large(float middle, float top, float size) {
            this.middle = middle;
            this.top = top;
            large = size;
            return this;
        }

        public Spot at(float t) {
            this.t = Math.max(0, Math.min(1, t));
            return this;
        }

        float mix(float small, float large) { return small + (large - small) * t; }
    }

    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float shown = 1, shade, dp;

    /**
     * @param assets the module's own
     * @param style see {@link Prefs#CLOCK_STYLE}
     * @param heft 0 for the style's own weight, -1 for as thin as it gets and 1 for as thick
     */
    public static Face of(AssetManager assets, int style, float heft) throws IOException {
        switch (style) {
            case Prefs.CLOCK_WIDE: return new FontFace(new Outlines(assets, "clock.bin", 2, 480, 260, heft), 56, 114, 1.11f);
            case Prefs.CLOCK_SERIF: return new FontFace(new Outlines(assets, "clock_serif.bin", 0, 480, 230, heft), 62, 120, 1.1f);
            case Prefs.CLOCK_POSTER: return new FontFace(new Outlines(assets, "clock_poster.bin", 0, 780, 420, heft), 74, 148, 1.07f);
            case Prefs.CLOCK_CASUAL: return new FontFace(new Outlines(assets, "clock_casual.bin", 0, 720, 420, heft), 62, 118, 1.1f).tilted();
            case Prefs.CLOCK_STRIPES: return new StripeFace(new Outlines(assets, "clock.bin", 1, 860, 860, heft < 0 ? heft * 0.6f : heft));
            case Prefs.CLOCK_DOTS: return new DotFace(heft);
            case Prefs.CLOCK_SHAPES: return new ShapeFace(new Outlines(assets, "clock.bin", 1, 760, 560, heft));
            case Prefs.CLOCK_DIAL: return new DialFace(heft);
            case Prefs.CLOCK_WORDS: return new WordFace(assets, heft);
            default: return new FontFace(new Outlines(assets, "clock.bin", 0, 490, 270, heft), 62, 114, 1.09f);
        }
    }

    /** How large the small one and the large one are on a cover screen, in dp. */
    public abstract float small();

    public abstract float large();

    /** How wide the small one is, in its size. It's always as high as that. */
    public abstract float width(Time time);

    /** The large one, in its size. */
    public abstract float wide(Time time);

    public abstract float high();

    abstract void draw(Canvas canvas, Time time, Spot spot, float doze, Ink ink);

    /**
     * @param doze 0 on the lock screen, 1 on Always On Display
     * @param shown how much of it
     * @param dp for the shadow
     */
    public final void draw(Canvas canvas, Time time, Spot spot, float doze, Ink ink, float shown, float dp) {
        this.shown = shown;
        this.dp = dp;
        shade = 0.28f * (1 - doze) * shown;
        draw(canvas, time, spot, doze, ink);
    }

    /** Gets the paint ready. */
    final Paint ink(int color, float part) {
        paint.setStyle(Paint.Style.FILL);
        if (shade > 0.01f && dp > 0 && Ink.bright(color)) paint.setShadowLayer(9 * dp, 0, dp, Palette.alpha(0xFF000000, shade * part));
        else paint.clearShadowLayer();
        paint.setColor(Palette.alpha(color, shown * Math.max(0, Math.min(1, part))));
        return paint;
    }

    /** What's on top of something else needs none. */
    final Paint flat(int color, float part) {
        Paint out = ink(color, part);
        out.clearShadowLayer();
        return out;
    }
}

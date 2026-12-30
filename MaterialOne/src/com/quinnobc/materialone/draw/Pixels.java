package com.quinnobc.materialone.draw;

import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.List;

/** Puts the edges of a small icon on whole pixels. An edge that's halfway one is drawn as a grey line, which looks like blur. */
final class Pixels {
    private Pixels() {}

    /** Exactly what a shape covers. Android's own answer includes the handles of its curves. */
    static RectF ink(Path path) {
        // (how far along, x, y) again and again
        float[] at = path.approximate(0.05f);
        RectF ink = new RectF();
        for (int i = 0; i + 2 < at.length; i += 3) {
            if (i == 0) ink.set(at[1], at[2], at[1], at[2]);
            else ink.union(at[i + 1], at[i + 2]);
        }
        return ink;
    }

    /** What to do with each part of an icon that's {@code up} pixels higher than where it's now. */
    static List<Matrix> snap(List<RectF> inks, float up) {
        RectF all = new RectF();
        for (RectF ink : inks) all.union(ink);
        List<Matrix> out = new ArrayList<>();
        float pitch = pitch(inks), high = whole(all.height()), top = Math.round(all.centerY() - up - high / 2);
        if (pitch == 0) {
            float wide = whole(all.width()), left = Math.round(all.centerX() - wide / 2);
            RectF to = new RectF(left, top, left + wide, top + high);
            for (int i = 0; i < inks.size(); i++) out.add(move(all, to));
            return out;
        }
        // Signal bars: all as wide and as far apart.
        float wide = whole(inks.get(0).width()), step = Math.max(wide + 1, Math.round(pitch)), left = Math.round(all.centerX() - (step * (inks.size() - 1) + wide) / 2);
        for (int i = 0; i < inks.size(); i++) {
            RectF ink = inks.get(i);
            float x = left + step * i;
            out.add(move(ink, new RectF(x, top + high - whole(ink.height()), x + wide, top + high)));
        }
        return out;
    }

    private static float whole(float size) { return Math.max(1, Math.round(size)); }

    private static Matrix move(RectF from, RectF to) {
        Matrix m = new Matrix();
        if (!from.isEmpty()) m.setRectToRect(from, to, Matrix.ScaleToFit.FILL);
        return m;
    }

    /** From one bar to the next, or 0 when these aren't bars of one width standing on one line. */
    private static float pitch(List<RectF> inks) {
        if (inks.size() < 4) return 0;
        RectF first = inks.get(0);
        float pitch = inks.get(1).left - first.left;
        for (int i = 0; i < inks.size(); i++) {
            RectF ink = inks.get(i);
            if (Math.abs(ink.width() - first.width()) > 0.2f || Math.abs(ink.bottom - first.bottom) > 0.2f || Math.abs(ink.left - first.left - i * pitch) > 0.3f) return 0;
        }
        return pitch > first.width() ? pitch : 0;
    }
}

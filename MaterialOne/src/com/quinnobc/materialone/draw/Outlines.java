package com.quinnobc.materialone.draw;

import android.content.res.AssetManager;
import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.RectF;

import java.io.DataInputStream;
import java.io.IOException;

/**
 * The digits of a font. Each one is an outline at three weights, and everything in between is a mix of two of them. The outlines are in
 * assets/clock*.bin, made by tools/clock.py: a font would have to be loaded again for every step on the way to Always On Display. Sizes are in heights
 * of a digit.
 */
final class Outlines {
    static final int COUNT = 11, COLON = 10;
    /** As far as the slider goes. */
    private static final int LIGHTEST = 100, HEAVIEST = 900;

    /** The weights in the file. */
    private final int[] font = new int[3];
    /** Per character: where each contour ends, and which points are on it. The others pull at the curve. */
    private final int[][] ends = new int[COUNT][];
    private final boolean[][] on = new boolean[COUNT][];
    /** Per weight and character: x, y, x, y… */
    private final float[][][] outlines = new float[3][COUNT][];
    private final float strong, thin;
    final float[] advance = new float[COUNT], left = new float[COUNT], right = new float[COUNT];
    private final Path[] now = new Path[COUNT];
    private final Matrix place = new Matrix();
    private float mixed = Float.NaN;
    /** The two weights that are being mixed. */
    private float[][] from, to;

    /**
     * @param assets the module's own
     * @param style which one in the file
     * @param usual the style's own weight on the lock screen
     * @param dark and on Always On Display
     * @param heft 0 for the style's own weight, -1 for the lightest one there is and 1 for the heaviest
     */
    Outlines(AssetManager assets, String file, int style, int usual, int dark, float heft) throws IOException {
        float[][] advances = new float[3][COUNT];
        try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(assets.open(file)))) {
            float high = in.readShort();
            int styles = in.readByte(), points = 0;
            if (style < 0 || style >= styles) throw new IOException(file + " has no style " + style);
            for (int i = 0; i < 3; i++) font[i] = in.readUnsignedShort();
            for (int i = 0; i < COUNT; i++) {
                ends[i] = new int[in.readUnsignedByte()];
                on[i] = new boolean[in.readUnsignedByte()];
                for (int k = 0; k < ends[i].length; k++) ends[i][k] = in.readUnsignedByte();
                for (int k = 0; k < on[i].length; k++) on[i][k] = in.readBoolean();
                points += on[i].length;
            }
            for (long skip = 3L * style * (COUNT * 2L + points * 4L); skip > 0; ) skip -= in.skip(skip);
            for (int i = 0; i < 3; i++) outlines(in, high, outlines[i], advances[i]);
        }
        strong = usual + (heft < 0 ? usual - LIGHTEST : HEAVIEST - usual) * Math.max(-1, Math.min(1, heft));
        thin = Math.max(LIGHTEST, strong * dark / usual);
        int less = less(strong);
        for (int i = 0; i < COUNT; i++) advance[i] = advances[less][i] + (advances[less + 1][i] - advances[less][i]) * between(strong, less);
        RectF box = new RectF();
        for (int i = 0; i < COUNT; i++) now[i] = new Path();
        mix(0);
        for (int i = 0; i < COUNT; i++) {
            now[i].computeBounds(box, true);
            left[i] = box.left;
            right[i] = box.right;
        }
    }

    /** The top of a digit is 0 and its foot is 1. */
    private void outlines(DataInputStream in, float high, float[][] to, float[] advance) throws IOException {
        for (int i = 0; i < COUNT; i++) {
            advance[i] = in.readShort() / high;
            float[] all = to[i] = new float[on[i].length * 2];
            float low = Float.MAX_VALUE, top = -Float.MAX_VALUE;
            for (int k = 0; k < all.length; k += 2) {
                all[k] = in.readShort() / high;
                float y = in.readShort() / high;
                all[k + 1] = 1 - y;
                low = Math.min(low, y);
                top = Math.max(top, y);
            }
            // Between the digits' middles, not on their feet.
            if (i == COLON) for (int k = 1; k < all.length; k += 2) all[k] += (low + top) / 2 - 0.5f;
        }
    }

    /** Which two of the font's weights this one is between: the lighter one, and how far it is from there to the next. */
    private int less(float weight) { return weight < font[1] ? 0 : 1; }

    private float between(float weight, int less) { return (weight - font[less]) / (font[less + 1] - font[less]); }

    /** @param thinness 0 on the lock screen, 1 on Always On Display */
    void mix(float thinness) {
        if (thinness == mixed) return;
        mixed = thinness;
        float weight = strong + (thin - strong) * thinness;
        from = outlines[less(weight)];
        to = outlines[less(weight) + 1];
        float t = between(weight, less(weight));
        for (int i = 0; i < COUNT; i++) {
            now[i].rewind();
            for (int k = 0, first = 0; k < ends[i].length; first = ends[i][k++] + 1) contour(now[i], i, first, ends[i][k] - first + 1, t);
        }
    }

    private float at(int i, int point, int axis, float t) {
        float a = from[i][point * 2 + axis];
        return a + (to[i][point * 2 + axis] - a) * t;
    }

    /** Between two points that aren't on the line there's always one that is, halfway. Fonts leave it out. */
    private void contour(Path path, int i, int start, int count, float t) {
        int first = 0;
        while (first < count && !on[i][start + first]) first++;
        float x, y;
        if (first == count) {
            x = (at(i, start, 0, t) + at(i, start + count - 1, 0, t)) / 2;
            y = (at(i, start, 1, t) + at(i, start + count - 1, 1, t)) / 2;
            first = -1;
        } else {
            x = at(i, start + first, 0, t);
            y = at(i, start + first, 1, t);
        }
        path.moveTo(x, y);
        float pullX = 0, pullY = 0;
        boolean pulled = false;
        for (int k = 1; k <= count; k++) {
            int p = start + (first + k + count) % count;
            float px = at(i, p, 0, t), py = at(i, p, 1, t);
            if (on[i][p]) {
                if (pulled) path.quadTo(pullX, pullY, px, py);
                else path.lineTo(px, py);
                pulled = false;
            } else {
                if (pulled) path.quadTo(pullX, pullY, (pullX + px) / 2, (pullY + py) / 2);
                pullX = px;
                pullY = py;
                pulled = true;
            }
        }
        if (pulled) path.quadTo(pullX, pullY, x, y);
        path.close();
    }

    static int index(char c) { return c == ':' ? COLON : Math.max(0, Math.min(9, c - '0')); }

    /** One of them, one high, with its top at 0. */
    Path path(int c) { return now[c]; }

    void add(Path to, int c, float x, float y, float size) {
        place.setScale(size, size);
        place.postTranslate(x, y);
        to.addPath(now[c], place);
    }
}

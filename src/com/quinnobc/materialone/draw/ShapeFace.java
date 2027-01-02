package com.quinnobc.materialone.draw;

import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;

import com.quinnobc.materialone.core.Palette;

/** Every digit sits on one of Material's shapes. */
final class ShapeFace extends Digits {
    /** Which of {@link Loading}'s, and how far it's turned. */
    private static final int[] SHAPES = {1, 5, 2, 0};
    private static final float[] TURNED = {0, 45, -90, 9};
    /** How high the digit is on it. */
    private static final float DIGIT = 0.5f, GAP = 0.05f;

    private final Outlines font;
    private final Path[] shapes = new Path[4];
    private final Path path = new Path();
    private final Matrix place = new Matrix();

    ShapeFace(Outlines font) {
        this.font = font;
        for (int i = 0; i < 4; i++) {
            shapes[i] = Loading.shape(SHAPES[i]);
            place.setRotate(TURNED[i]);
            place.postScale(0.5f, 0.5f);
            shapes[i].transform(place);
        }
    }

    @Override public float small() { return 52; }

    @Override public float large() { return 108; }

    @Override boolean plain() { return true; }

    @Override float line() { return 1 + GAP; }

    @Override float advance(int c) { return 1 + GAP; }

    @Override float left(int c) { return 0; }

    @Override float right(int c) { return 1; }

    @Override void before(float doze) { font.mix(doze); }

    @Override void digit(Canvas canvas, int c, int at, float x, float y, float size, float doze, Ink ink, float shown) {
        int color = at == 1 || at == 2 ? ink.soft : ink.main;
        place.setScale(size, size);
        place.postTranslate(x + size / 2, y + size / 2);
        path.rewind();
        path.addPath(shapes[at], place);
        if (doze < 1) canvas.drawPath(path, ink(color, shown * (1 - doze)));
        if (doze > 0) {
            // Always On Display only gets the outline.
            Paint line = flat(color, shown * doze);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(size * 0.03f);
            canvas.drawPath(path, line);
        }
        path.rewind();
        float high = size * DIGIT;
        font.add(path, c, x + size / 2 - (font.left[c] + font.right[c]) / 2 * high, y + (size - high) / 2, high);
        canvas.drawPath(path, flat(Palette.blend(ink.deep, color, doze), shown));
    }
}

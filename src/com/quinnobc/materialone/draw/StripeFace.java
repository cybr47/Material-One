package com.quinnobc.materialone.draw;

import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Path;

/** Heavy digits with cuts across them that get wider on the way down. */
final class StripeFace extends Digits {
    /** The middle of each cut, and how high it is. */
    private static final float[] AT = {0.3f, 0.44f, 0.57f, 0.69f, 0.8f, 0.905f}, HIGH = {0.012f, 0.02f, 0.029f, 0.038f, 0.047f, 0.056f};

    private final Outlines font;
    private final Path[] cut = new Path[Outlines.COUNT];
    private final Path path = new Path();
    private final Matrix place = new Matrix();

    StripeFace(Outlines font) {
        this.font = font;
        Path lines = new Path();
        for (int i = 0; i < AT.length; i++) lines.addRect(-1, AT[i] - HIGH[i] / 2, 3, AT[i] + HIGH[i] / 2, Path.Direction.CW);
        for (int i = 0; i < cut.length; i++) {
            cut[i] = new Path();
            if (i == Outlines.COLON || !cut[i].op(font.path(i), lines, Path.Op.DIFFERENCE)) cut[i].set(font.path(i));
        }
    }

    @Override public float small() { return 62; }

    @Override public float large() { return 118; }

    @Override float line() { return 1.1f; }

    @Override float advance(int c) { return font.advance[c]; }

    @Override float left(int c) { return font.left[c]; }

    @Override float right(int c) { return font.right[c]; }

    @Override void digit(Canvas canvas, int c, int at, float x, float y, float size, float doze, Ink ink, float shown) {
        place.setScale(size, size);
        place.postTranslate(x, y);
        path.rewind();
        path.addPath(cut[c], place);
        canvas.drawPath(path, ink(ink.main, shown * (1 - 0.25f * doze)));
    }
}

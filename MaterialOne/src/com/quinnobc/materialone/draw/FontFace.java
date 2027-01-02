package com.quinnobc.materialone.draw;

import android.graphics.Canvas;
import android.graphics.Path;

/** Digits as they are in a font. */
final class FontFace extends Digits {
    private static final float[] TILT = {-3.5f, 2.5f, 3, -2.5f};

    private final Outlines font;
    private final float small, large, line;
    private final Path path = new Path();
    private boolean tilted;

    FontFace(Outlines font, float small, float large, float line) {
        this.font = font;
        this.small = small;
        this.large = large;
        this.line = line;
    }

    /** As if somebody had stuck them on by hand. */
    FontFace tilted() {
        tilted = true;
        return this;
    }

    @Override public float small() { return small; }

    @Override public float large() { return large; }

    @Override float line() { return line; }

    @Override float advance(int c) { return font.advance[c]; }

    @Override float left(int c) { return font.left[c]; }

    @Override float right(int c) { return font.right[c]; }

    @Override void before(float doze) { font.mix(doze); }

    @Override void digit(Canvas canvas, int c, int place, float x, float y, float size, float doze, Ink ink, float shown) {
        path.rewind();
        font.add(path, c, x, y, size);
        boolean turn = tilted && place < 4;
        if (turn) {
            canvas.save();
            canvas.rotate(TILT[place], x + (left(c) + right(c)) / 2 * size, y + size / 2);
        }
        canvas.drawPath(path, ink(ink.main, shown));
        if (turn) canvas.restore();
    }
}

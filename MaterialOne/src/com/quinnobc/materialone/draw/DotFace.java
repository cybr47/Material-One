package com.quinnobc.materialone.draw;

import android.graphics.Canvas;
import android.graphics.Path;

/** Digits out of round dots, five by seven of them. */
final class DotFace extends Digits {
    /** Row by row, the highest bit is on the left. */
    private static final int[][] DOTS = {
            {14, 17, 17, 17, 17, 17, 14}, {4, 12, 4, 4, 4, 4, 14}, {14, 17, 1, 2, 4, 8, 31}, {31, 2, 4, 2, 1, 17, 14}, {2, 6, 10, 18, 31, 2, 2},
            {31, 16, 30, 1, 1, 17, 14}, {6, 8, 16, 30, 17, 17, 14}, {31, 1, 2, 4, 8, 8, 8}, {14, 17, 17, 14, 17, 17, 14}, {14, 17, 17, 15, 1, 2, 12}};
    private static final float CELL = 1 / 7f;
    /** Which of the five columns each one starts and ends in. */
    private static final int[] FROM = new int[Outlines.COUNT], TO = new int[Outlines.COUNT];
    static {
        for (int c = 0; c < DOTS.length; c++) {
            int all = 0;
            for (int row : DOTS[c]) all |= row;
            FROM[c] = Integer.numberOfLeadingZeros(all) - 27;
            TO[c] = 5 - Integer.numberOfTrailingZeros(all);
        }
        TO[Outlines.COLON] = 1;
    }

    private final Path path = new Path();
    private final float thick;

    /** @param heft from the smallest dots, -1, to ones that touch, 1 */
    DotFace(float heft) { thick = 0.44f + (heft < 0 ? 0.2f : 0.07f) * Math.max(-1, Math.min(1, heft)); }

    @Override public float small() { return 62; }

    @Override public float large() { return 120; }

    @Override float line() { return 1 + 1.6f * CELL; }

    @Override float advance(int c) { return (c == Outlines.COLON ? 2.2f : 6.2f) * CELL; }

    @Override float left(int c) { return (FROM[c] + 0.06f) * CELL; }

    @Override float right(int c) { return (TO[c] - 0.06f) * CELL; }

    @Override float cell() { return 6.6f * CELL; }

    @Override void digit(Canvas canvas, int c, int place, float x, float y, float size, float doze, Ink ink, float shown) {
        path.rewind();
        float cell = size * CELL, r = cell * thick * (1 - 0.27f * doze);
        if (c == Outlines.COLON) {
            for (int row = 2; row <= 4; row += 2) path.addCircle(x + cell / 2, y + (row + 0.5f) * cell, r, Path.Direction.CW);
        } else {
            for (int row = 0; row < 7; row++) for (int i = 0; i < 5; i++) if ((DOTS[c][row] >> 4 - i & 1) != 0) path.addCircle(x + (i + 0.5f) * cell, y + (row + 0.5f) * cell, r, Path.Direction.CW);
        }
        canvas.drawPath(path, ink(place == 2 || place == 3 ? ink.soft : ink.main, shown));
    }
}

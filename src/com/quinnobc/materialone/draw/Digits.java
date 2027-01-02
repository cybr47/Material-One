package com.quinnobc.materialone.draw;

import android.graphics.Canvas;

/** The time in digits. The small one has them in a row, the large one has the hour above the minutes, and each digit finds its own way between the two. */
abstract class Digits extends Face {
    /** How much later the next one starts. */
    private static final float LATER = 0.08f;

    /** One digit. Its shape starts at x, as {@link #left} says, and its top is at y. */
    abstract void digit(Canvas canvas, int c, int place, float x, float y, float size, float doze, Ink ink, float shown);

    abstract float advance(int c);

    /** Where the shape starts and ends. */
    abstract float left(int c);

    abstract float right(int c);

    /** From one row to the next. */
    abstract float line();

    /** As much room as one digit gets in the large one, so the two rows line up. */
    float cell() { return advance(0); }

    /** Without the colon, and with a zero in front, for shapes that would look odd otherwise. */
    boolean plain() { return false; }

    void before(float doze) {}

    private String small(Time time) { return plain() ? time.four : time.text; }

    @Override public float width(Time time) {
        String text = small(time);
        float w = 0;
        for (int i = 0; i < text.length(); i++) w += advance(Outlines.index(text.charAt(i)));
        // Without the empty space at both ends, so it lines up with what's under it.
        int last = Outlines.index(text.charAt(text.length() - 1));
        return w - left(Outlines.index(text.charAt(0))) - (advance(last) - right(last));
    }

    @Override public float wide(Time time) { return 2 * cell(); }

    @Override public float high() { return 1 + line(); }

    @Override void draw(Canvas canvas, Time time, Spot spot, float doze, Ink ink) {
        before(doze);
        String text = small(time);
        float x = spot.x - left(Outlines.index(text.charAt(0))) * spot.small;
        // The hour may have one digit only. The zero that's in front of it in the large one comes out of nothing.
        int place = text.length() - (plain() ? 4 : 5);
        if (place < 0) one(canvas, 0, 0, x - advance(0) * spot.small * 0.6f, spot, doze, ink, spot.t);
        place = place < 0 ? 1 : 0;
        for (int i = 0; i < text.length(); i++) {
            int c = Outlines.index(text.charAt(i));
            if (c == Outlines.COLON) {
                if (spot.t < 0.5f) digit(canvas, c, 4, x, spot.y, spot.small, doze, ink, 1 - 2 * spot.t);
            } else {
                one(canvas, c, place++, x, spot, doze, ink, 1);
            }
            x += advance(c) * spot.small;
        }
    }

    private void one(Canvas canvas, int c, int place, float x, Spot spot, float doze, Ink ink, float shown) {
        // They don't all leave at once, but they all arrive.
        float late = LATER * place, t = Math.max(0, Math.min(1, (spot.t * (1 + 3 * LATER) - late)));
        float middle = spot.middle + (place % 2 == 0 ? -0.5f : 0.5f) * cell() * spot.large;
        float toX = middle - (left(c) + right(c)) / 2 * spot.large, toY = spot.top + place / 2 * line() * spot.large;
        float size = spot.small + (spot.large - spot.small) * t;
        digit(canvas, c, place, x + (toX - x) * t, spot.y + (toY - spot.y) * t, size, doze, ink, shown);
    }
}

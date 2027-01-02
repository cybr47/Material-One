package com.quinnobc.materialone.draw;

import android.graphics.Canvas;
import android.graphics.Paint;

/** Two hands and twelve marks. */
final class DialFace extends Face {
    private final float thick;

    /** @param heft from hands like needles, -1, to ones like fingers, 1 */
    DialFace(float heft) { thick = 1 + (heft < 0 ? 0.72f : 0.6f) * Math.max(-1, Math.min(1, heft)); }

    @Override public float small() { return 84; }

    @Override public float large() { return 232; }

    @Override public float width(Time time) { return 1; }

    @Override public float wide(Time time) { return 1; }

    @Override public float high() { return 1; }

    @Override void draw(Canvas canvas, Time time, Spot spot, float doze, Ink ink) {
        float size = spot.mix(spot.small, spot.large), x = spot.mix(spot.x + spot.small / 2, spot.middle), y = spot.mix(spot.y + spot.small / 2, spot.top + spot.large / 2);
        for (int i = 0; i < 12; i++) {
            boolean quarter = i % 3 == 0;
            float wide = (quarter ? 0.042f : 0.026f) * thick * (1 - 0.35f * doze);
            hand(canvas, i * 30, x, y, size, quarter ? 0.365f : 0.42f, 0.5f - wide / 2, wide, ink(quarter ? ink.main : ink.soft, quarter ? 1 : 0.85f));
        }
        hand(canvas, (time.hour % 12) * 30 + time.minute / 2f, x, y, size, 0, 0.21f, 0.078f * thick * (1 - 0.3f * doze), ink(ink.main, 1));
        hand(canvas, time.minute * 6, x, y, size, 0, 0.34f, 0.046f * thick * (1 - 0.3f * doze), ink(ink.soft, 1));
        canvas.drawCircle(x, y, 0.013f * Math.min(1, thick) * size, flat(ink.deep, 1));
    }

    /** From one distance to the other, with round ends that go past both. */
    private void hand(Canvas canvas, float degrees, float x, float y, float size, float from, float to, float wide, Paint paint) {
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(wide * size);
        double a = Math.toRadians(degrees);
        float dx = (float) Math.sin(a) * size, dy = (float) -Math.cos(a) * size;
        canvas.drawLine(x + dx * from, y + dy * from, x + dx * to, y + dy * to, paint);
    }
}

package com.quinnobc.materialone.draw;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.Rect;

import com.quinnobc.materialone.core.Palette;

/** A button as tall as its view and as round as it can be, with a symbol in the middle or nothing. It lights up under a finger. */
public final class Pill extends M3Drawable {
    /** Material Symbols (Rounded; Apache 2.0). */
    public static final String SETTINGS = "M480.24-71.87q-33.96 0-58.06-24.1-24.09-24.1-24.09-58.05h164.06q0 33.95-24.1 58.05-24.09 24.1-57.81 24.1ZM188.09-194.02q-14.68 0-24.37-9.7-9.7-9.69-9.7-24.37 0-14.67 9.7-24.37 9.69-9.69 24.37-9.69h43.78v-298.02q0-77.2 41.62-141.01 41.62-63.82 111.1-90.02 21.67-9.43 39.68 7.59 18.01 17.02 11.49 44.85-2.76 12-4.26 27.74-1.5 15.74-1.5 28.74 0 109.24 77.91 184.62 77.92 75.38 186.16 75.14 13.67 0 23.98 8.95 10.32 8.96 10.32 22.4v129.02h43.54q14.68 0 24.49 9.69 9.82 9.7 9.82 24.37 0 14.68-9.82 24.37-9.81 9.7-24.49 9.7H188.09Zm502.26-292.46q-11.72 0-20.94-8.36-9.21-8.36-11.21-20.31l-1.77-20.28q-20.52-5.77-39.04-16.53-18.52-10.76-34.04-25.52l-16.05 8q-11.71 5.24-23.55 1.38-11.84-3.86-19.08-14.57l-4.47-6.72q-7.24-11.48-5.12-23.94 2.12-12.45 12.83-20.93l14.29-11.28q-6.24-19.53-6.24-40.43t6.24-40.42l-14.29-11.52q-10.71-8.24-12.83-21.08-2.12-12.84 5.12-24.55l4.47-6.72q7.24-11.48 19.46-14.96 12.22-3.48 23.94 2l15.28 7.76q16.52-13.76 34.54-24.4 18.02-10.64 38.54-16.4l1.77-21.04q2-11.96 11.21-20.44 9.22-8.48 20.94-8.48h8.19q11.72 0 20.44 7.98t10.72 19.7l2.76 22.28q20.52 5.76 38.54 16.4 18.02 10.64 34.54 24.4l15.05-7.76q11.71-5.24 23.81-1.88 12.1 3.36 19.58 14.84l4.48 6.72q7.47 11.71 5.24 24.55-2.24 12.84-12.72 21.32l-14.28 11.28q6 19.52 6 40.42 0 20.9-6 40.43l14.28 11.28q10.48 8.48 12.72 21.05 2.23 12.58-5.24 24.06l-4.24 7.48q-7.24 10.71-19.2 13.95-11.95 3.24-23.67-2l-15.81-7.76q-15.52 14.76-34.04 25.52t-39.04 16.53l-2.76 21.04q-2 11.96-10.72 19.93-8.72 7.98-20.44 7.98h-8.19Zm74.64-128.82q29.64-29.53 29.64-71.05 0-41.52-29.64-71.04-29.64-29.52-71.04-29.52-41.41 0-71.05 29.52t-29.64 71.04q0 41.52 29.64 71.05 29.64 29.52 71.05 29.52 41.4 0 71.04-29.52Z",
            HISTORY = "M476.79-114.02q-143.21 0-246.03-95.86-102.83-95.86-115.02-236.58-1.72-13.46 7.86-23.64 9.57-10.18 24.23-10.42 13.69-.24 23.63 8.98 9.93 9.21 12.65 23.65 11.72 112.61 94.44 189.17 82.71 76.57 198.21 76.57 125.81 0 213.33-88.36 87.52-88.36 87.52-214.45 0-123.08-88.37-207.99-88.38-84.9-212.48-84.9-66.09 0-124.15 29.45-58.07 29.44-101.35 78.29h68.54q13.52 0 22.48 9t8.96 22.58q0 13.57-8.96 22.55T319.8-607H171.52q-14.67 0-24.37-9.7-9.69-9.69-9.69-24.37v-147.28q0-13.51 8.86-22.35 8.85-8.84 22.43-8.84 13.57 0 22.46 8.84 8.88 8.84 8.88 22.35v72.18q52.71-60.53 124.45-95.29 71.74-34.76 152.22-34.76 76.2 0 143.27 28.6 67.08 28.6 117.47 77.94 50.4 49.34 79.32 115.41Q845.74-558.2 845.74-482q0 76.2-28.92 143.27-28.92 67.07-79.32 116.91-50.39 49.84-117.47 78.82-67.07 28.98-143.24 28.98Zm35.64-379.92 113.28 110.99q9.77 9.75 9.77 22.7t-9.6 22.49q-9.6 9.72-22.14 9.72-12.53 0-22.13-9.72L459.76-457.61q-5.48-5.24-7.72-11.42-2.24-6.18-2.24-13.21V-651.8q0-13.52 8.96-22.36 8.95-8.84 22.45-8.84 13.51 0 22.37 8.84 8.85 8.84 8.85 22.36v157.86Z";

    private final int fill, ink, size;
    private final String symbol;
    /** On Material Symbols' 960 grid. */
    private final Path glyph;
    private final Path scaled = new Path();
    private final Matrix matrix = new Matrix();
    private final Motion press = new Motion(0, 1400, 0.9f);

    /** {@code size} is the symbol's, in dp. */
    public Pill(Resources res, int fill, int ink, String symbol, int size) {
        super(res, Palette.isNight(res));
        this.fill = fill;
        this.ink = ink;
        this.symbol = symbol;
        this.size = size;
        glyph = symbol == null ? null : StatusIcons.parse(symbol);
    }

    /** Whether a view already wears this. */
    public boolean looksLike(Object other) {
        return other instanceof Pill && ((Pill) other).fill == fill && ((Pill) other).ink == ink && ((Pill) other).symbol == symbol;
    }

    @Override protected M3Drawable copy() { return new Pill(res, fill, ink, symbol, size); }

    @Override protected void onStateUpdated(boolean animate) {
        if (animate) press.to(pressed ? 1 : 0);
        else press.snap(pressed ? 1 : 0);
    }

    @Override public void draw(Canvas canvas) {
        boolean more = press.step();
        Rect b = getBounds();
        float r = Math.min(b.width(), b.height()) / 2f;
        ink(Palette.over(Palette.alpha(0xFF000000 | ink, 0.12f * Math.max(0, Math.min(1, press.value()))), fill));
        canvas.drawRoundRect(b.left, b.top, b.right, b.bottom, r, r, paint);
        if (glyph != null) {
            float k = size * dp / 960;
            matrix.setScale(k, k);
            matrix.postTranslate(b.exactCenterX() - 480 * k, b.exactCenterY() + 480 * k);
            glyph.transform(matrix, scaled);
            ink(ink);
            canvas.drawPath(scaled, paint);
        }
        if (more) invalidateSelf();
    }
}

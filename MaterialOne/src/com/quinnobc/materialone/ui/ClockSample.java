package com.quinnobc.materialone.ui;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.RectF;

import com.quinnobc.materialone.core.ClockLook;
import com.quinnobc.materialone.draw.Face;
import com.quinnobc.materialone.draw.Ink;

import java.io.IOException;
import java.util.function.Supplier;

/** One choice for the lock screen's clock. The large one, in the color and as thick as it's set. */
final class ClockSample extends Sample {
    static final Face.Time TIME = new Face.Time(9, 30);

    private final Face.Spot spot = new Face.Spot();
    private final Supplier<ClockLook> now;
    private final int style;
    private Face face;
    private int weight;

    ClockSample(Resources res, boolean night, Supplier<ClockLook> now, int style) {
        super(res, night);
        this.now = now;
        this.style = style;
    }

    /** @return null when it can't be read. But it's in this very app */
    static Face face(Resources res, int style, int weight) {
        try {
            return Face.of(res.getAssets(), style, weight / 100f);
        } catch (IOException e) {
            return null;
        }
    }

    @Override void picture(Canvas canvas, RectF box) {
        ClockLook look = now.get();
        if (face == null || look.weight != weight) face = face(res, style, weight = look.weight);
        if (face == null) return;
        // As large as they are next to each other, as far as they fit.
        float size = Math.min(face.large() / 360 * box.height(), Math.min(box.height() * 0.76f / face.high(), box.width() * 0.8f / face.wide(TIME)));
        face.draw(canvas, TIME, spot.large(box.centerX(), box.centerY() - face.high() * size / 2, size).at(1), 0, Ink.of(res, look, false, 0), 1, 0);
    }
}

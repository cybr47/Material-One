package com.quinnobc.materialone.draw;

import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.SystemClock;
import android.view.animation.PathInterpolator;

import com.quinnobc.materialone.core.Role;

/** Wavy linear progress. Level-driven, or self-running when indeterminate. */
public final class Wave extends M3Drawable implements Animatable {
    private static final PathInterpolator EASE = new PathInterpolator(0.3f, 0f, 0.2f, 1f);
    private static final int CYCLE = 1800;

    private final boolean indeterminate;
    private final Path path = new Path();
    private ColorStateList tint;
    private long changedAt = -10000, startedAt;
    private boolean running;
    private float phase;
    private long lastFrame;

    public Wave(Resources res, boolean night, boolean indeterminate) {
        super(res, night);
        this.indeterminate = indeterminate;
    }

    /** What a determinate bar expects: background, secondary and progress layers. */
    public static Drawable determinate(Resources res, boolean night) {
        LayerDrawable layers = new LayerDrawable(new Drawable[]{
                new ColorDrawable(0), new ColorDrawable(0), new Wave(res, night, false)});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.secondaryProgress);
        layers.setId(2, android.R.id.progress);
        return layers;
    }

    @Override protected M3Drawable copy() { return new Wave(res, night, indeterminate); }

    @Override public int getIntrinsicHeight() { return Math.round(10 * dp); }

    @Override protected boolean onLevelChange(int level) {
        changedAt = SystemClock.uptimeMillis();
        invalidateSelf();
        return true;
    }

    @Override public void setTintList(ColorStateList list) {
        tint = list;
        invalidateSelf();
    }

    @Override public void start() {
        if (!indeterminate || running) return;
        running = true;
        startedAt = SystemClock.uptimeMillis();
        invalidateSelf();
    }

    @Override public void stop() { running = false; }

    @Override public boolean isRunning() { return running; }

    @Override public boolean setVisible(boolean visible, boolean restart) {
        boolean changed = super.setVisible(visible, restart);
        if (visible && running) invalidateSelf();
        return changed;
    }

    @Override public void draw(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        float stroke = Math.min(4 * dp, getBounds().height());
        float room = (getBounds().height() - stroke) / 2;
        float amplitude = Math.max(0, Math.min(3 * dp, room));
        float cy = getBounds().exactCenterY();
        float left = getBounds().left + stroke / 2, right = getBounds().right - stroke / 2;
        float width = right - left;
        if (width <= stroke) return;

        int active = tint != null ? tint.getColorForState(getState(), tint.getDefaultColor()) : color(Role.PRIMARY);
        int rest = color(Role.SECONDARY_CONTAINER);
        if (!enabled) {
            active = color(Role.ON_SURFACE, 0.38f);
            rest = color(Role.ON_SURFACE, 0.12f);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(stroke);

        boolean mirror = getLayoutDirection() == 1 && indeterminate;
        int save = canvas.save();
        if (mirror) canvas.scale(-1, 1, getBounds().exactCenterX(), cy);

        boolean moving = indeterminate ? running : now - changedAt < 2500;
        if (moving && lastFrame != 0) phase += Math.min(64, now - lastFrame) / 1000f;
        lastFrame = moving ? now : 0;

        float gap = stroke + 4 * dp;
        if (indeterminate) {
            float t = running ? (now - startedAt) % CYCLE : 700;
            float head1 = left + width * ease(t, 0, 1000), tail1 = left + width * ease(t, 333, 1183);
            float head2 = left + width * ease(t, 1000, 1567), tail2 = left + width * ease(t, 1267, 1800);
            // Track fills whatever the two moving segments leave free.
            ink(rest);
            float cursor = left;
            if (head2 > tail2) {
                line(canvas, cursor, tail2 - gap, cy);
                cursor = head2 + gap;
            }
            if (head1 > tail1) {
                line(canvas, cursor, tail1 - gap, cy);
                cursor = head1 + gap;
            }
            line(canvas, cursor, right, cy);
            ink(active);
            float wavelength = 20 * dp;
            wave(canvas, tail1, head1, cy, Math.min(amplitude, 3 * dp), wavelength);
            wave(canvas, tail2, head2, cy, Math.min(amplitude, 3 * dp), wavelength);
        } else {
            float f = getLevel() / 10000f;
            float end = left + width * f;
            ink(rest);
            line(canvas, f <= 0 ? left : end + gap, right, cy);
            if (f < 1) {
                paint.setStyle(Paint.Style.FILL);
                ink(active);
                canvas.drawCircle(right, cy, stroke / 2, paint);
                paint.setStyle(Paint.Style.STROKE);
            }
            if (f > 0) {
                // Flat at both ends of the range, like the spec.
                float full = Math.min(1, Math.min((f - 0.1f) / 0.08f, (0.95f - f) / 0.05f));
                ink(active);
                wave(canvas, left, end, cy, amplitude * Math.max(0, full), 40 * dp);
            }
        }
        canvas.restoreToCount(save);
        if (moving) invalidateSelf();
    }

    private static float ease(float t, float from, float to) {
        return EASE.getInterpolation(Math.max(0, Math.min(1, (t - from) / (to - from))));
    }

    private void line(Canvas canvas, float from, float to, float y) {
        if (to > from) canvas.drawLine(from, y, to, y, paint);
    }

    private void wave(Canvas canvas, float from, float to, float y, float amplitude, float wavelength) {
        if (to <= from) {
            return;
        }
        if (amplitude < 0.5f) {
            canvas.drawLine(from, y, to, y, paint);
            return;
        }
        float k = (float) (2 * Math.PI) / wavelength, shift = phase * (float) (2 * Math.PI);
        float step = Math.max(1, dp);
        path.rewind();
        path.moveTo(from, y + amplitude * (float) Math.sin(from * k - shift));
        for (float x = from + step; x < to; x += step) path.lineTo(x, y + amplitude * (float) Math.sin(x * k - shift));
        path.lineTo(to, y + amplitude * (float) Math.sin(to * k - shift));
        canvas.drawPath(path, paint);
    }
}

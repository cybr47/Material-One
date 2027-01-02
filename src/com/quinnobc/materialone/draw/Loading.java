package com.quinnobc.materialone.draw;

import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Animatable;
import android.os.SystemClock;

import com.quinnobc.materialone.core.Role;

/** Shape-shifting loading indicator that replaces the spinning ring. */
public final class Loading extends M3Drawable implements Animatable {
    private static final int POINTS = 120, SHAPES = 7, MORPH = 650;
    /** Radius of every shape at every angle, largest radius = 1. */
    private static final float[][] RADII = shapes();

    private final Path path = new Path();
    private ColorStateList tint;
    private boolean running;
    private long startedAt;

    public Loading(Resources res, boolean night) { super(res, night); }

    @Override protected M3Drawable copy() { return new Loading(res, night); }

    @Override public int getIntrinsicWidth() { return Math.round(48 * dp); }

    @Override public int getIntrinsicHeight() { return Math.round(48 * dp); }

    @Override public void setTintList(ColorStateList list) {
        tint = list;
        invalidateSelf();
    }

    @Override public void start() {
        if (running) return;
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
        long t = running ? SystemClock.uptimeMillis() - startedAt : 0;
        int index = (int) (t / MORPH);
        float p = settle((t % MORPH) / (float) MORPH);
        float[] from = RADII[index % SHAPES], to = RADII[(index + 1) % SHAPES];
        // 38dp shape inside a 48dp box, scaled to whatever size the app asked for.
        float radius = Math.min(getBounds().width(), getBounds().height()) / 2f * (38 / 48f);
        float cx = getBounds().exactCenterX(), cy = getBounds().exactCenterY();
        double turn = Math.toRadians(90 * (index + p) + 360 * (t % 4666) / 4666.0);
        path.rewind();
        for (int i = 0; i < POINTS; i++) {
            float r = radius * (from[i] + (to[i] - from[i]) * p);
            double a = 2 * Math.PI * i / POINTS + turn;
            float x = cx + r * (float) Math.cos(a), y = cy + r * (float) Math.sin(a);
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        path.close();
        paint.setStyle(Paint.Style.FILL);
        ink(tint != null ? tint.getDefaultColor() : color(Role.PRIMARY));
        canvas.drawPath(path, paint);
        if (running) invalidateSelf();
    }

    /** One of the shapes on its own, centered on 0,0 with a radius of 1. */
    static Path shape(int index) {
        Path p = new Path();
        for (int i = 0; i < POINTS; i++) {
            double a = 2 * Math.PI * i / POINTS;
            float x = RADII[index][i] * (float) Math.cos(a), y = RADII[index][i] * (float) Math.sin(a);
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.close();
        return p;
    }

    /** Damped spring (stiffness 200, ratio 0.6) from 0 to 1 over one morph, with a little overshoot. */
    private static float settle(float p) {
        double seconds = p * MORPH / 1000.0, w = Math.sqrt(200), z = 0.6, d = w * Math.sqrt(1 - z * z);
        double decay = Math.exp(-z * w * seconds);
        return (float) (1 - decay * (Math.cos(d * seconds) + z * w / d * Math.sin(d * seconds)));
    }

    private static float[][] shapes() {
        float[][] out = new float[SHAPES][POINTS];
        for (int i = 0; i < POINTS; i++) {
            double a = 2 * Math.PI * i / POINTS;
            out[0][i] = (float) (0.91 + 0.09 * Math.cos(10 * a));   // soft burst
            out[1][i] = (float) (0.94 + 0.06 * Math.cos(9 * a));    // nine-sided cookie
            out[2][i] = polygon(a, 5, 0.8);                        // rounded pentagon
            out[3][i] = pill(a, 0.62);                              // pill
            out[4][i] = (float) (0.89 + 0.11 * Math.cos(8 * a));    // sunny
            out[5][i] = (float) (0.88 + 0.12 * Math.cos(4 * a));    // four-sided cookie
            out[6][i] = (float) (0.72 / Math.sqrt(Math.pow(0.72 * Math.cos(a), 2) + Math.pow(Math.sin(a), 2))); // oval
        }
        return out;
    }

    /** Regular polygon blended towards its circle to round the corners. */
    private static float polygon(double a, int sides, double sharp) {
        double wedge = 2 * Math.PI / sides, m = ((a % wedge) + wedge) % wedge - wedge / 2;
        // Ease off towards each corner so it's round instead of pointed.
        double x = Math.abs(m) / (wedge / 2), over = Math.max(0, (x - 0.5) / 0.5);
        if (over > 0) x = 0.5 + 0.5 * (over - over * over / 2);
        double edge = Math.cos(wedge / 2) / Math.cos(x * wedge / 2) * 1.12;
        return (float) (sharp * edge + (1 - sharp) * 0.93);
    }

    /** Stadium: straight sides, round ends. */
    private static float pill(double a, double half) {
        double c = Math.abs(Math.cos(a)), s = Math.abs(Math.sin(a));
        double straight = 1 - half;
        if (s > 0 && half / s * c <= straight) return (float) (half / s);
        double b = straight * c;
        return (float) (b + Math.sqrt(b * b - straight * straight + half * half));
    }
}

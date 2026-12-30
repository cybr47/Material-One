package com.quinnobc.materialone.draw;

import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.BlendMode;
import android.graphics.BlendModeColorFilter;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import com.quinnobc.materialone.core.IconSize;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * One icon, centered in a box of its own size. The status bar tints it, so everything here is plain black. Those in the status bar are
 * moved and stretched by less than a pixel, so that their edges land on whole ones.
 */
final class Framed extends Drawable {
    private final Drawable art;
    /** What to draw instead of the art, in pixels at the box's own size, and how solid each one is. Empty when there's only art. */
    private final List<Path> shapes = new ArrayList<>();
    private final List<Integer> alphas = new ArrayList<>();
    /** The same where they go on the screen, for a box of this size. */
    private final List<Path> shown = new ArrayList<>();
    private int shownWide = -1, shownHigh;
    private final int width, height;
    /** Where the art goes, in pixels at the box's own size. */
    private final RectF place = new RectF();
    /** The ones whose size is a setting. */
    private static final Set<Framed> SIZED = Collections.newSetFromMap(new WeakHashMap<>());
    private final float dp;
    /** One of IconSize's numbers, or -1. */
    private int icon = -1;
    /** The ink, in pixels at the box's own size. */
    private float from, to, tall;
    /** What the setting makes of the ink and the box. */
    private float scale = 1, up;
    private int wide, high;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ColorFilter filter;
    private ColorStateList tint;
    private BlendMode mode = BlendMode.SRC_IN;

    /** An empty box. In the open shade One UI divides an icon's width by its height, so neither can ever be 0. */
    Framed(Resources res, float boxHeight) {
        art = null;
        width = 1;
        height = Math.max(1, Math.round(boxHeight * res.getDisplayMetrics().density));
        dp = res.getDisplayMetrics().density;
        wide = width;
        high = height;
    }

    Framed(Resources res, Drawable art, Outline outline, float left, float right, float boxHeight) {
        this(res, art, outline, left, right, boxHeight, art.getIntrinsicWidth() / res.getDisplayMetrics().density,
                art.getIntrinsicHeight() / res.getDisplayMetrics().density, -1);
    }

    /** All in dp. A negative top centers the art. With an outline that's drawn, and the art only says how big it is. */
    Framed(Resources res, Drawable art, Outline outline, float left, float right, float boxHeight, float artWidth, float artHeight, float top) {
        dp = res.getDisplayMetrics().density;
        this.art = outline == null ? art : null;
        width = Math.round((artWidth + left + right) * dp);
        height = Math.round(boxHeight * dp);
        float y = top < 0 ? (height - artHeight * dp) / 2 : top * dp;
        place.set(left * dp, y, (left + artWidth) * dp, y + artHeight * dp);
        keep(place.left, place.right, place.height());
        if (outline == null) return;
        Matrix m = new Matrix();
        m.setScale(place.width() / outline.width, place.height() / outline.height);
        m.postTranslate(place.left, place.top);
        for (int i = 0; i < outline.paths.size(); i++) {
            Path shape = new Path();
            outline.paths.get(i).transform(m, shape);
            add(shape, outline.alphas.get(i));
        }
    }

    private void add(Path shape, int alpha) {
        shapes.add(shape);
        alphas.add(alpha);
        shownWide = -1;
    }

    /** @param unit dp per unit of the path */
    Framed(Resources res, Path path, RectF ink, float unit, float side, float boxHeight) {
        dp = res.getDisplayMetrics().density;
        float scale = unit * dp;
        art = null;
        width = Math.round(ink.width() * scale + 2 * side * dp);
        height = Math.round(boxHeight * dp);
        // Centered on its ink sideways, and on the 24dp grid up and down so icons keep a common line.
        Matrix m = new Matrix();
        m.setScale(scale, scale);
        m.postTranslate(width / 2f - ink.centerX() * scale, height / 2f + 480 * scale);
        Path shape = new Path();
        path.transform(m, shape);
        add(shape, 255);
        keep(side * dp, width - side * dp, ink.height() * scale);
    }

    private void keep(float from, float to, float tall) {
        this.from = from;
        this.to = to;
        this.tall = tall;
        wide = width;
        high = height;
    }

    /** For art with empty space around it. In units of its 24 by 24 grid. */
    Framed ink(float from, float to, float tall) {
        float unit = place.width() / 24;
        keep(place.left + from * unit, place.left + to * unit, tall * unit);
        return this;
    }

    /** Follows the size set for this icon, also when it changes later on. */
    Framed sized(int icon) {
        this.icon = icon;
        measure();
        synchronized (SIZED) {
            SIZED.add(this);
        }
        return this;
    }

    /** The room beside the ink stays as it is. The box only grows once the ink doesn't fit, since One UI scales some icons by their box. */
    private void measure() {
        scale = IconSize.fit(icon, tall, dp) / tall;
        wide = Math.round(width + (to - from) * (scale - 1));
        high = scale <= 1 ? height : Math.max(height, (int) Math.ceil(tall * scale));
        up = IconSize.lift(icon, dp);
        shownWide = -1;
    }

    /** The sizes were changed. Views only ask a picture for its size again when they lay themselves out. */
    static void resize() {
        List<Framed> all;
        synchronized (SIZED) {
            all = new ArrayList<>(SIZED);
        }
        for (Framed one : all) {
            float before = one.scale, was = one.up;
            one.measure();
            if (one.scale == before && one.up == was) continue;
            one.invalidateSelf();
            Callback on = one.getCallback();
            while (on instanceof Drawable) on = ((Drawable) on).getCallback();
            if (on instanceof View && one.scale != before) ((View) on).requestLayout();
        }
    }

    private static final Set<View> LOOSE = Collections.newSetFromMap(new WeakHashMap<>());

    /** An icon that's moved up or down leaves its own view, and the views around that cut off whatever sticks out. */
    static void loosen(View view) {
        if (!LOOSE.add(view)) return;
        view.post(() -> {
            ViewParent parent = view.getParent();
            for (int i = 0; i < 5 && parent instanceof ViewGroup; i++, parent = parent.getParent()) {
                ((ViewGroup) parent).setClipChildren(false);
                ((ViewGroup) parent).setClipToPadding(false);
            }
        });
    }

    /** Adds a round-ended line over the art, from one corner towards the other, on the art's own 24 by 24 grid. Needs an outline. */
    Framed slash(float from, float to, float thick) {
        float unit = place.width() / 24;
        Paint pen = new Paint();
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeWidth(thick * unit);
        Path line = new Path();
        line.moveTo(place.left + from * unit, place.top + from * unit);
        line.lineTo(place.left + to * unit, place.top + to * unit);
        Path shape = new Path();
        pen.getFillPath(line, shape);
        add(shape, 255);
        return this;
    }

    @Override public void draw(Canvas canvas) {
        if (art == null && shapes.isEmpty()) return;
        Rect b = getBounds();
        if (up != 0) {
            Callback on = getCallback();
            while (on instanceof Drawable) on = ((Drawable) on).getCallback();
            if (on instanceof View) loosen((View) on);
        }
        int save = canvas.save();
        canvas.translate(b.left, b.top);
        if (!shapes.isEmpty()) {
            if (shownWide != b.width() || shownHigh != b.height()) show(b.width(), b.height());
            int alpha = paint.getAlpha();
            for (int i = 0; i < shown.size(); i++) {
                paint.setAlpha(alpha * alphas.get(i) / 255);
                canvas.drawPath(shown.get(i), paint);
            }
            paint.setAlpha(alpha);
        } else {
            canvas.concat(fit(b.width(), b.height()));
            // Vectors want whole pixels for bounds, so the fraction goes into the canvas.
            canvas.translate(place.left, place.top - up);
            art.setBounds(0, 0, Math.round(place.width()), Math.round(place.height()));
            art.draw(canvas);
        }
        canvas.restoreToCount(save);
    }

    /** From the box's own size to what it's drawn at, with the size setting. */
    private Matrix fit(int across, int down) {
        Matrix m = new Matrix();
        m.setTranslate(-from, -height / 2f);
        m.postScale(scale, scale);
        m.postTranslate(from, high / 2f);
        m.postScale(across / (float) wide, down / (float) high);
        return m;
    }

    private void show(int across, int down) {
        shownWide = across;
        shownHigh = down;
        shown.clear();
        Matrix m = fit(across, down);
        List<RectF> inks = new ArrayList<>();
        for (Path shape : shapes) {
            Path moved = new Path();
            shape.transform(m, moved);
            shown.add(moved);
            if (icon >= 0) inks.add(Pixels.ink(moved));
        }
        if (icon < 0) return;
        List<Matrix> snapped = Pixels.snap(inks, up);
        for (int i = 0; i < shown.size(); i++) shown.get(i).transform(snapped.get(i));
    }

    @Override public int getIntrinsicWidth() { return wide; }

    @Override public int getIntrinsicHeight() { return high; }

    @Override public void setAlpha(int alpha) {
        if (art != null) art.setAlpha(alpha);
        paint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override public int getAlpha() { return paint.getAlpha(); }

    @Override public void setColorFilter(ColorFilter f) {
        filter = f;
        if (art != null) art.setColorFilter(f);
        recolor();
    }

    @Override public ColorFilter getColorFilter() { return filter; }

    @Override public void setTintList(ColorStateList list) {
        tint = list;
        if (art != null) art.setTintList(list);
        recolor();
    }

    @Override public void setTintBlendMode(BlendMode m) {
        mode = m == null ? BlendMode.SRC_IN : m;
        if (art != null) art.setTintBlendMode(m);
        recolor();
    }

    /** A filter wins over a tint, as it does for Android's own drawables. */
    private void recolor() {
        paint.setColorFilter(filter != null ? filter
                : tint == null ? null : new BlendModeColorFilter(tint.getColorForState(getState(), tint.getDefaultColor()), mode));
        invalidateSelf();
    }

    @Override public boolean isStateful() { return tint != null && tint.isStateful(); }

    @Override protected boolean onStateChange(int[] state) {
        if (art != null) art.setState(state);
        recolor();
        return true;
    }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}

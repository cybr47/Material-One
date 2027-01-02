package com.quinnobc.materialone.draw;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Android's own navigation buttons: triangle, circle and square (from AOSP, Apache 2.0), and Material Symbols for the
 * two small extra buttons. One UI keeps a white and a black set and fades between them, so each has a faint edge in the
 * other color, as One UI's own do. In the wallpaper's color the pair is the light and the dark theme's main color, so each
 * can still be seen on what it's meant for.
 */
public final class NavMark extends Drawable {
    /** One UI's icons are 22dp, or less on small cover screens. Android's fill 20 of those 22. */
    private static final float BOX = 22;
    private static final String BACK = "M15.5417 1.66669C15.1833 1.66669 14.8417 1.76669 14.5333 1.94169L3.21667 8.74169C2.775 9.00002 2.5 9.48335 2.5 10C2.5 10.5167 2.775 11 3.21667 11.2584L14.5333 18.05C14.8417 18.2334 15.1833 18.325 15.5417 18.325C16.625 18.325 17.5 17.45 17.5 16.3667V3.62502C17.5 2.54169 16.625 1.66669 15.5417 1.66669Z",
            HOME = "M10.0001 18.3334C5.40008 18.3334 1.66675 14.6 1.66675 10C1.66675 5.40002 5.40008 1.66669 10.0001 1.66669C14.6001 1.66669 18.3334 5.40002 18.3334 10C18.3334 14.6 14.6001 18.3334 10.0001 18.3334Z",
            RECENTS = "M4.47634 2.5H15.5241C16.6164 2.5 17.5002 3.38382 17.5002 4.4761V15.5239C17.5002 16.6162 16.6164 17.5 15.5241 17.5H4.47634C3.38407 17.5 2.50024 16.6162 2.50024 15.5239V4.4761C2.50024 3.38382 3.38407 2.5 4.47634 2.5Z",
            // keyboard
            KEYBOARD = "M140-191.87q-27.6 0-47.86-20.77Q71.87-233.4 71.87-260v-440q0-27.7 20.27-48.03 20.26-20.34 47.86-20.34h680q27.7 0 48.03 20.34 20.34 20.33 20.34 48.03v440q0 26.6-20.34 47.36-20.33 20.77-48.03 20.77H140ZM330-325h300q12.75 0 21.38-8.68 8.62-8.67 8.62-21.5 0-12.82-8.62-21.32-8.63-8.5-21.38-8.5H330q-12.75 0-21.37 8.68-8.63 8.67-8.63 21.5 0 12.82 8.63 21.32 8.62 8.5 21.37 8.5Zm-75.5-258.68q8.5-8.67 8.5-21.5 0-12.82-8.68-21.32-8.67-8.5-21.5-8.5-12.82 0-21.32 8.68-8.5 8.67-8.5 21.5 0 12.82 8.68 21.32 8.67 8.5 21.5 8.5 12.82 0 21.32-8.68Zm124 0q8.5-8.67 8.5-21.5 0-12.82-8.68-21.32-8.67-8.5-21.5-8.5-12.82 0-21.32 8.68-8.5 8.67-8.5 21.5 0 12.82 8.68 21.32 8.67 8.5 21.5 8.5 12.82 0 21.32-8.68Zm123 0q8.5-8.67 8.5-21.5 0-12.82-8.68-21.32-8.67-8.5-21.5-8.5-12.82 0-21.32 8.68-8.5 8.67-8.5 21.5 0 12.82 8.68 21.32 8.67 8.5 21.5 8.5 12.82 0 21.32-8.68Zm124 0q8.5-8.67 8.5-21.5 0-12.82-8.68-21.32-8.67-8.5-21.5-8.5-12.82 0-21.32 8.68-8.5 8.67-8.5 21.5 0 12.82 8.68 21.32 8.67 8.5 21.5 8.5 12.82 0 21.32-8.68Zm123 0q8.5-8.67 8.5-21.5 0-12.82-8.68-21.32-8.67-8.5-21.5-8.5-12.82 0-21.32 8.68-8.5 8.67-8.5 21.5 0 12.82 8.68 21.32 8.67 8.5 21.5 8.5 12.82 0 21.32-8.68Zm-494 125q8.5-8.67 8.5-21.5 0-12.82-8.68-21.32-8.67-8.5-21.5-8.5-12.82 0-21.32 8.68-8.5 8.67-8.5 21.5 0 12.82 8.68 21.32 8.67 8.5 21.5 8.5 12.82 0 21.32-8.68Zm124 0q8.5-8.67 8.5-21.5 0-12.82-8.68-21.32-8.67-8.5-21.5-8.5-12.82 0-21.32 8.68-8.5 8.67-8.5 21.5 0 12.82 8.68 21.32 8.67 8.5 21.5 8.5 12.82 0 21.32-8.68Zm123 0q8.5-8.67 8.5-21.5 0-12.82-8.68-21.32-8.67-8.5-21.5-8.5-12.82 0-21.32 8.68-8.5 8.67-8.5 21.5 0 12.82 8.68 21.32 8.67 8.5 21.5 8.5 12.82 0 21.32-8.68Zm124 0q8.5-8.67 8.5-21.5 0-12.82-8.68-21.32-8.67-8.5-21.5-8.5-12.82 0-21.32 8.68-8.5 8.67-8.5 21.5 0 12.82 8.68 21.32 8.67 8.5 21.5 8.5 12.82 0 21.32-8.68Zm123 0q8.5-8.67 8.5-21.5 0-12.82-8.68-21.32-8.67-8.5-21.5-8.5-12.82 0-21.32 8.68-8.5 8.67-8.5 21.5 0 12.82 8.68 21.32 8.67 8.5 21.5 8.5 12.82 0 21.32-8.68Z",
            // accessibility_new
            PERSON = "M426.59-757.74q-22.22-22.31-22.22-53.41 0-31.11 22.19-53.45 22.18-22.33 53.41-22.33 31.23 0 53.44 22.3 22.22 22.31 22.22 53.41 0 31.11-22.19 53.45-22.18 22.34-53.41 22.34-31.23 0-53.44-22.31Zm-56.7 647.02v-499.21q-57.28-4.72-111.82-11.1-54.55-6.38-105.31-17.14-14.96-3.24-22.43-15.2-7.48-11.96-4-25.91 3.24-13.96 16.07-20.56 12.84-6.59 27.8-3.36 76 16 151.76 22.38 75.76 6.39 158.04 6.39 82.28 0 158.16-6.39 75.88-6.38 152.12-22.38 14.96-3 27.63 3.52 12.68 6.52 16 20.4 3.24 13.95-4.24 25.79-7.47 11.84-22.43 15.08-50.76 10.76-105.31 17.26-54.54 6.5-111.58 11.22v499.21q0 14.05-9.29 23.34-9.3 9.29-23.58 9.29-14.05 0-23.34-9.29t-9.29-23.34V-340h-89.7v229.28q0 14.05-9.29 23.34t-23.34 9.29q-14.28 0-23.46-9.29-9.17-9.29-9.17-23.34Z";
    private static final String[] SCREENS = {"", "_front_full_screen", "_front_large_screen"};

    /** In the wallpaper's color. Read while drawing, so it changes right away and follows the palette. */
    public static volatile boolean colored;
    private static final Set<NavMark> alive = Collections.newSetFromMap(new WeakHashMap<>());

    /** The rim stays outside the shape, so the two never mix. */
    private final Path shape, rim = new Path();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Resources res;
    private final int size, edgeAlpha;
    private final boolean dark;
    private int alpha = 255;

    private NavMark(Resources res, Path shape, int size, boolean dark) {
        this.res = res;
        this.shape = shape;
        this.size = size;
        this.dark = dark;
        edge.setColor(dark ? 0xFFFFFFFF : 0xFF000000);
        Paint pen = new Paint();
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setStrokeWidth(2);
        pen.getFillPath(shape, rim);
        rim.op(shape, Path.Op.DIFFERENCE);
        // Light ones may be over a light wallpaper, in light mode.
        edgeAlpha = dark ? 0x59 : 0x40;
        setAlpha(255);
        synchronized (alive) { alive.add(this); }
    }

    /** UI thread only. */
    public static void recolor(boolean on) {
        if (colored == on) return;
        colored = on;
        List<NavMark> all;
        synchronized (alive) { all = new ArrayList<>(alive); }
        for (NavMark mark : all) mark.invalidateSelf();
    }

    /** The dark one is for a light background, so it takes the light theme's color, and the other way round. */
    static int ink(Resources res, boolean dark) {
        return colored ? Palette.color(res, Role.PRIMARY, !dark) | 0xFF000000 : dark ? 0x99000000 : 0xFFFFFFFF;
    }

    /** One UI Home has the first five for its taskbar, SystemUI all of them. */
    public static List<String> names() {
        List<String> names = new ArrayList<>();
        for (String color : new String[]{"", "_dark"}) {
            for (String screen : SCREENS) for (String key : new String[]{"back", "back_ime", "home", "recent"}) names.add("ic_samsung_sysbar_" + key + color + screen);
            names.add("ic_samsung_sysbar_ime" + color);
            names.add("ic_samsung_sysbar_accessibility_button" + color);
            // Only One UI Home has Samsung's sign under this name.
            names.add("ic_sysbar_recent" + color);
        }
        return names;
    }

    public static NavMark of(Resources res, String name) {
        float box = name.endsWith(SCREENS[1]) ? 20 : name.endsWith(SCREENS[2]) ? 18 : BOX;
        String key = name.contains("_back") ? BACK : name.contains("_home") ? HOME : name.contains("_recent") ? RECENTS : name.contains("_ime") ? KEYBOARD : PERSON;
        Path shape = StatusIcons.parse(key);
        Matrix m = new Matrix();
        if (key == KEYBOARD || key == PERSON) m.setRectToRect(new RectF(0, -960, 960, 0), new RectF(0, 0, BOX, BOX), Matrix.ScaleToFit.FILL);
        else m.setTranslate(1, 1);
        // With the keyboard open, Back points down.
        if (name.contains("back_ime")) m.postRotate(-90, BOX / 2, BOX / 2);
        shape.transform(m);
        return new NavMark(res, shape, Math.round(box * res.getDisplayMetrics().density), name.contains("_dark"));
    }

    @Override public void draw(Canvas canvas) {
        Rect b = getBounds();
        int ink = ink(res, dark);
        fill.setColor(ink & 0xFFFFFF | (ink >>> 24) * alpha / 255 << 24);
        int save = canvas.save();
        canvas.translate(b.left, b.top);
        canvas.scale(b.width() / BOX, b.height() / BOX);
        canvas.drawPath(rim, edge);
        canvas.drawPath(shape, fill);
        canvas.restoreToCount(save);
    }

    @Override public void setAlpha(int a) {
        alpha = a;
        edge.setAlpha(edgeAlpha * a / 255);
        invalidateSelf();
    }

    @Override public int getAlpha() { return alpha; }

    @Override public void setColorFilter(ColorFilter filter) {
        fill.setColorFilter(filter);
        edge.setColorFilter(filter);
        invalidateSelf();
    }

    @Override public int getIntrinsicWidth() { return size; }

    @Override public int getIntrinsicHeight() { return size; }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

    /** One UI Home copies its taskbar's icons this way, and has none at all without it. */
    @Override public ConstantState getConstantState() {
        return new ConstantState() {
            @Override public Drawable newDrawable() { return new NavMark(res, shape, size, dark); }

            @Override public int getChangingConfigurations() { return 0; }
        };
    }
}

package com.quinnobc.materialone.hook;

import android.annotation.SuppressLint;
import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.os.SystemClock;
import android.os.UserHandle;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.draw.PopMenu;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.robv.android.xposed.XposedHelpers;

/**
 * The first row of the drawer: apps you'll probably want next, over a short line.
 *
 * It lies over the gap that {@link Drawer} opens above the list's first row and moves with it. Touches also go to
 * the list, so scrolling works from here too.
 */
@SuppressLint("ViewConstructor")
final class SuggestedRow extends FrameLayout {
    /** Extra room for Google's line, and its size. */
    private static final float FOOT = 17, LINE_WIDTH = 128, LINE_HEIGHT = 2;
    private static final ExecutorService READER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "materialone-shortcuts");
        t.setDaemon(true);
        return t;
    });

    static final class App {
        final String label;
        final Drawable icon;
        final ComponentName component;
        final UserHandle user;

        App(String label, Drawable icon, ComponentName component, UserHandle user) {
            this.label = label;
            this.icon = icon;
            this.component = component;
            this.user = user;
        }
    }

    /** What the drawer does with an app that someone doesn't want here. */
    interface Never {
        void add(App app);
        int count();
        void forget();
    }

    private final ViewGroup list;
    private final Never never;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int slop;
    private float startX, startY;
    private boolean dragged, held;
    private int cellHeight;
    /** Top of the line, or 0 until the labels have been measured. */
    private float lineTop;

    SuggestedRow(ViewGroup list, Never never) {
        super(list.getContext());
        this.list = list;
        this.never = never;
        slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        setWillNotDraw(false);
        setClipChildren(false);
    }

    static int height(int cell, float density) { return cell + Math.round(FOOT * density); }

    /** Builds the cells out of One UI's own icon view, so they match the rows below in size, font and shape. */
    void fill(Class<?> icon, Object style, List<App> apps, int columns, int start, int width, int cellHeight) {
        removeAllViews();
        this.cellHeight = cellHeight;
        boolean rtl = list.getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        for (int i = 0; i < Math.min(columns, apps.size()); i++) {
            App app = apps.get(i);
            View view = (View) XposedHelpers.newInstance(icon, new Class<?>[]{Context.class}, getContext());
            // Rounded like the list's own columns, or the last ones are a few pixels off.
            int column = rtl ? columns - 1 - i : i, left = Math.round((float) width * column / columns);
            LayoutParams p = new LayoutParams(Math.round((float) width * (column + 1) / columns) - left, cellHeight);
            p.leftMargin = start + left;
            p.gravity = android.view.Gravity.TOP | android.view.Gravity.LEFT;
            addView(view, p);
            XposedHelpers.callMethod(view, "setItemStyle", style);
            XposedHelpers.callMethod(view, "setIcon", app.icon);
            XposedHelpers.callMethod(view, "setLabel", app.label);
            view.setContentDescription(app.label);
            view.setForeground(new RippleDrawable(ColorStateList.valueOf(Palette.alpha(0xFF808080, 0.25f)), null, null));
            view.setOnClickListener(v -> Entry.guard("suggested app", () -> open(v, app)));
            view.setOnLongClickListener(v -> {
                Entry.guard("suggested app's menu", () -> menu(v, app));
                return true;
            });
        }
    }

    /** Every frame, since the labels only know their height some time after they're laid out. */
    void line(int color) {
        float top = lineTop();
        if (line.getColor() == color && lineTop == top) return;
        line.setColor(color);
        lineTop = top;
        invalidate();
    }

    /** Halfway between these labels and the icons below, which leave some room above themselves. */
    private float lineTop() {
        float end = 0, room = 0;
        for (int i = 0; i < getChildCount(); i++) {
            TextView cell = (TextView) getChildAt(i);
            if (cell.getLayout() != null) end = Math.max(end, cell.getCompoundPaddingTop() + cell.getLayout().getHeight());
            room = cell.getPaddingTop();
        }
        if (end == 0 || getHeight() == 0) return 0;
        return (Math.min(end, cellHeight) + getHeight() + room - LINE_HEIGHT * getResources().getDisplayMetrics().density) / 2f;
    }

    private void open(View view, App app) {
        int[] at = new int[2];
        view.getLocationOnScreen(at);
        Rect from = new Rect(at[0], at[1], at[0] + view.getWidth(), at[1] + view.getHeight());
        ActivityOptions how = ActivityOptions.makeClipRevealAnimation(view, 0, 0, view.getWidth(), view.getHeight());
        getContext().getSystemService(LauncherApps.class).startMainActivity(app.component, app.user, from, how.toBundle());
    }

    /** The app's own shortcuts, as many as a Pixel shows, and what can be done with the suggestion. */
    private void menu(View view, App app) {
        held = true;
        // The list had the same touch, and shouldn't scroll or open anything any more.
        long now = SystemClock.uptimeMillis();
        MotionEvent stop = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0, 0, 0);
        list.dispatchTouchEvent(stop);
        stop.recycle();
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        LauncherApps apps = getContext().getSystemService(LauncherApps.class);
        // Their names and pictures come from the system and from storage.
        READER.execute(() -> {
            List<ShortcutInfo> found = new ArrayList<>();
            List<Drawable> pictures = new ArrayList<>();
            Entry.guardOnce("app shortcuts", () -> {
                if (!apps.hasShortcutHostPermission()) return;
                List<ShortcutInfo> all = apps.getShortcuts(new LauncherApps.ShortcutQuery().setActivity(app.component)
                        .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST), app.user);
                for (ShortcutInfo each : first(all)) {
                    Drawable picture = apps.getShortcutIconDrawable(each, getResources().getDisplayMetrics().densityDpi);
                    found.add(each);
                    pictures.add(picture);
                }
            });
            post(() -> Entry.guard("suggested app's menu", () -> show(view, app, apps, found, pictures)));
        });
    }

    /** At most four, the ones from the app's manifest first, each kind in the app's own order. */
    static List<ShortcutInfo> first(List<ShortcutInfo> all) {
        List<ShortcutInfo> out = new ArrayList<>();
        if (all == null) return out;
        for (ShortcutInfo each : all) if (each.isEnabled()) out.add(each);
        out.sort((a, b) -> a.isDeclaredInManifest() != b.isDeclaredInManifest() ? a.isDeclaredInManifest() ? -1 : 1 : a.getRank() - b.getRank());
        return new ArrayList<>(out.subList(0, Math.min(4, out.size())));
    }

    private void show(View view, App app, LauncherApps apps, List<ShortcutInfo> shortcuts, List<Drawable> pictures) {
        if (!view.isAttachedToWindow() || !view.isShown()) return;
        int[] at = new int[2];
        view.getLocationInWindow(at);
        Rect near = new Rect(at[0], at[1], at[0] + view.getWidth(), at[1] + view.getHeight());
        PopMenu menu = new PopMenu(getContext());
        for (int i = 0; i < shortcuts.size(); i++) {
            ShortcutInfo each = shortcuts.get(i);
            CharSequence words = each.getShortLabel() == null ? each.getLongLabel() : each.getShortLabel();
            menu.picture(pictures.get(i), words, () -> Entry.guard("app shortcut", () -> apps.startShortcut(each, near, null)));
        }
        menu.symbol("info", "App info", () -> Entry.guard("app info", () -> apps.startAppDetailsActivity(app.component, app.user, near, null)));
        menu.symbol("block", "Don't suggest app", () -> Entry.guard("suggested apps", () -> never.add(app)));
        if (never.count() > 0) menu.symbol("undo", never.count() == 1 ? "Suggest hidden app again" : "Suggest " + never.count() + " hidden apps again", () -> Entry.guard("suggested apps", never::forget));
        menu.show(view, near);
        Entry.log("suggested app's menu: " + shortcuts.size() + " shortcuts");
    }

    @Override protected void onDraw(Canvas canvas) {
        if (lineTop == 0) return;
        float d = getResources().getDisplayMetrics().density, w = LINE_WIDTH * d / 2, h = LINE_HEIGHT * d, x = getWidth() / 2f;
        canvas.drawRoundRect(x - w, lineTop, x + w, lineTop + h, h / 2, h / 2, line);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            startX = e.getRawX();
            startY = e.getRawY();
            dragged = false;
            held = false;
        }
        if (held) {
            // The finger that opened the menu. It's done here.
            super.dispatchTouchEvent(e);
            return true;
        }
        MotionEvent copy = MotionEvent.obtain(e);
        copy.offsetLocation(getX() - list.getX(), getY() - list.getY());
        list.dispatchTouchEvent(copy);
        copy.recycle();
        if (!dragged && action == MotionEvent.ACTION_MOVE && Math.hypot(e.getRawX() - startX, e.getRawY() - startY) > slop) {
            dragged = true;
            MotionEvent stop = MotionEvent.obtain(e);
            stop.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(stop);
            stop.recycle();
        }
        if (!dragged) super.dispatchTouchEvent(e);
        return true;
    }
}

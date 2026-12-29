package com.quinnobc.materialone.hook;

import android.app.ActivityOptions;
import android.app.AndroidAppHelper;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.graphics.Point;
import android.graphics.PointF;
import android.graphics.Rect;
import android.os.Process;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.DisplayMetrics;
import android.util.SparseIntArray;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.quinnobc.materialone.draw.PopMenu;
import com.quinnobc.materialone.glance.Feed;
import com.quinnobc.materialone.glance.GlanceView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Pixel's At a Glance as a part of One UI Home: it lies in the first row of the home page, which {@link GlanceRow} keeps
 * free, and scrolls, shrinks and fades along with the page. It isn't a widget, so there's nothing to add or to lose.
 */
final class GlanceHooks {
    private static final String PAGES = "com.honeyspace.ui.honeypots.workspace.presentation.";
    private static Feed feed;
    /** What tells where in the grid something is. */
    private static Class<?> spot;
    private static boolean covered, leaving, held;
    /** Which places the log already knows about: each screen has its own page. */
    private static final Set<String> told = new HashSet<>();
    private static final Set<Row> rows = Collections.newSetFromMap(new WeakHashMap<>());
    /** How many cells each page had when it was first seen. */
    private static final SparseIntArray sizes = new SparseIntArray();
    /** Notifications can come before there's anything to show them. */
    private static final List<StatusBarNotification> early = new ArrayList<>();

    private GlanceHooks() {}

    static void hook(ClassLoader loader) {
        Entry.guard("At a Glance", () -> {
            Class<?> page = XposedHelpers.findClass(PAGES + "WorkspaceCellLayoutContainer", loader), cells = XposedHelpers.findClass(PAGES + "WorkspaceCellLayout", loader);
            // The page's grid lies in a column of its own, and that's what this gets added to.
            if (!LinearLayout.class.isAssignableFrom(page)) throw new IllegalStateException("this One UI Home has other pages, so there's no At a Glance");
            XposedHelpers.findMethodExact(page, "getViewModel");
            XposedHelpers.findMethodExact(cells, "getPageId");
            spot = XposedHelpers.findClass("com.honeyspace.ui.common.CellLayout$LayoutParams", loader);
            GlanceRow.hook(loader);
            Calls.hook(page, "onLayout", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { Entry.guardOnce("At a Glance's place", () -> look((ViewGroup) param.thisObject)); }
            });
        });
        Entry.guard("At a Glance: notifications", () -> notifications(loader));
        Entry.guard("At a Glance: its menu", () -> {
            // One UI opens its edit mode when an empty spot is held, and to One UI the whole row is empty.
            Class<?> pot = XposedHelpers.findClass(PAGES + "WorkspacePot", loader);
            Calls.hook(pot, "isTapVacantCellEvent", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("At a Glance: its menu", () -> {
                        if (!Boolean.TRUE.equals(param.getResult())) return;
                        PointF at = (PointF) param.args[0];
                        for (Row row : rows) if (row.has(at.x, at.y)) param.setResult(false);
                    });
                }
            });
            ShadeHooks.unInline(XposedHelpers.findClass("com.honeyspace.ui.honeypots.homescreen.presentation.HomescreenPot", loader), "isTapVacantCell");
            held = true;
        });
    }

    /** After every layout of a page: whether it's the one, and whether everything still fits. */
    private static void look(ViewGroup page) {
        View cells = page.getChildCount() == 0 ? null : page.getChildAt(0);
        Row row = null;
        for (int i = 1; i < page.getChildCount(); i++) if (page.getChildAt(i) instanceof Row) row = (Row) page.getChildAt(i);
        GlanceRow.Place place = cells instanceof ViewGroup && cells.getClass().getName().equals(PAGES + "WorkspaceCellLayout") ? GlanceRow.on(cells) : null;
        Row had = row;
        // Views can't come and go in the middle of a layout.
        if (place == null) {
            if (had != null) page.post(() -> page.removeView(had));
            return;
        }
        if (had == null) {
            page.post(() -> Entry.guardOnce("At a Glance's place", () -> add(page, (ViewGroup) cells)));
            return;
        }
        had.check(place);
    }

    private static void add(ViewGroup page, ViewGroup cells) {
        // Two layouts in a row ask for it twice, and by now the page may be a different one.
        for (int i = 0; i < page.getChildCount(); i++) if (page.getChildAt(i) instanceof Row) return;
        GlanceRow.Place place = cells.getParent() == page ? GlanceRow.on(cells) : null;
        if (place == null) return;
        Row row = new Row(page.getContext(), cells, feed().view(page.getContext()));
        row.check(place);
        // The words may begin before the page does.
        page.setClipChildren(false);
        page.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        String where = "At a Glance is on page " + place.page + ", " + row.columns + " of " + row.grid.x + " cells wide";
        if (told.add(where)) Entry.log(where);
    }

    private static Feed feed() {
        if (feed != null) return feed;
        Application app = AndroidAppHelper.currentApplication();
        feed = new Feed(app, Entry.LOG);
        synchronized (early) {
            for (StatusBarNotification n : early) feed.posted(n);
            early.clear();
        }
        return feed;
    }

    /** From the side of the screen to the words, in dp. */
    private static final float OUTER = 24.5f, INNER = 38;

    /** Lies exactly on the page's first row, without taking any room from the grid. */
    static final class Row extends FrameLayout {
        private final ViewGroup cells;
        private final GlanceView view;
        private final Point grid = new Point();
        private int columns, high, cellWide;
        private Integer side;

        Row(Context context, ViewGroup cells, GlanceView view) {
            super(context);
            this.cells = cells;
            this.view = view;
            setClipChildren(false);
            addView(view, new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));
            rows.add(this);
            if (held) view.held(v -> Entry.guard("At a Glance: its menu", this::menu));
        }

        /** @param x on the screen, like y */
        boolean has(float x, float y) {
            if (!isAttachedToWindow() || !isShown() || !normal()) return false;
            int[] at = new int[2];
            view.getLocationOnScreen(at);
            return view.words().contains((int) x - at[0], (int) y - at[1]);
        }

        /** What a Pixel has here: one row that opens the choice of cards. */
        private void menu() {
            int[] at = new int[2];
            view.getLocationInWindow(at);
            Rect near = view.words();
            near.offset(at[0], at[1]);
            Intent cards = new Intent().setClassName(Entry.PACKAGE, Entry.PACKAGE + ".ui.GlanceActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            new PopMenu(getContext()).symbol("tune", "Customize", () -> Entry.guard("At a Glance: its menu", () -> getContext().startActivity(cards,
                    ActivityOptions.makeScaleUpAnimation(view, 0, 0, view.getWidth(), view.getHeight()).toBundle()))).show(view, near);
        }

        /** Another grid, another screen, or something that got into the row after all. */
        void check(GlanceRow.Place place) {
            Point now = (Point) XposedHelpers.callMethod(cells, "getGridSize");
            int tall = (Integer) XposedHelpers.callMethod(cells, "getCellHeight"), wide = (Integer) XposedHelpers.callMethod(cells, "getCellWidth"), take = place.columns(now);
            if (!grid.equals(now) || tall != high || wide != cellWide || take != columns) {
                grid.set(now.x, now.y);
                high = tall;
                cellWide = wide;
                columns = take;
                view.getLayoutParams().width = take * wide;
                post(this::requestLayout);
            }
            start(cells.getWidth() > 0 ? cells.getWidth() : now.x * wide);
            Rect ours = place.cells(now);
            boolean busy = false;
            for (int i = 0; i < cells.getChildCount(); i++) {
                View each = cells.getChildAt(i);
                Object at = each.getLayoutParams();
                if (each.getVisibility() != VISIBLE || !spot.isInstance(at)) continue;
                int x = (Integer) XposedHelpers.callMethod(at, "getCellX"), y = (Integer) XposedHelpers.callMethod(at, "getCellY");
                busy |= ours.contains(x, y);
            }
            setVisibility(busy ? INVISIBLE : VISIBLE);
            if (busy && !covered) Entry.log("At a Glance: something else is in the first row, so it waits");
            covered = busy;
            int size = now.x * now.y, first = sizes.get(place.page, size);
            sizes.put(place.page, first);
            if (busy && size != first && !leaving) {
                leaving = true;
                postDelayed(this::again, 5000);
            }
        }

        /** As far from the side of the screen as on a Pixel, or on a Pixel Fold's inner screen, wherever One UI's page begins. */
        private void start(int page) {
            DisplayMetrics screen = getResources().getDisplayMetrics();
            boolean inner = getResources().getConfiguration().smallestScreenWidthDp >= 600;
            // The view itself starts a bit earlier, or the shadow would be cut off.
            int edge = Math.round(screen.density), begins = Math.max(0, (screen.widthPixels - page) / 2), now = Math.round((inner ? INNER : OUTER) * screen.density) - edge - begins;
            if (side != null && side == now) return;
            side = now;
            ((MarginLayoutParams) view.getLayoutParams()).leftMargin = now;
            view.inset(edge);
            post(this::requestLayout);
        }

        /** With another grid size One UI puts everything in new places, and the row only gets free when it loads them. */
        private void again() {
            leaving = false;
            if (getVisibility() == VISIBLE || !isAttachedToWindow() || !normal()) return;
            Entry.log("the home screen has another grid now, so One UI Home starts over to make room for At a Glance");
            Process.killProcess(Process.myPid());
        }

        @Override protected void onMeasure(int w, int h) {
            int wide = cells.getMeasuredWidth(), room = cells.getMeasuredHeight();
            super.onMeasure(MeasureSpec.makeMeasureSpec(wide, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(high, MeasureSpec.EXACTLY));
            if (!(getLayoutParams() instanceof MarginLayoutParams)) return;
            MarginLayoutParams p = (MarginLayoutParams) getLayoutParams();
            // Up over the grid it comes after, and all of its own height given back.
            p.topMargin = -room;
            p.bottomMargin = room - high;
        }

        /** While pages are being edited or something is dragged, the page is all One UI's. */
        @Override public boolean dispatchTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN && !normal()) return false;
            return super.dispatchTouchEvent(e);
        }

        private boolean normal() {
            boolean[] is = {true};
            Entry.guardOnce("At a Glance: taps", () -> is[0] = XposedHelpers.callMethod(XposedHelpers.callMethod(cells, "getViewModel"), "u0").getClass().getName().endsWith("HomeScreen$Normal"));
            return is[0];
        }
    }

    private static void notifications(ClassLoader loader) {
        Class<?> listener = XposedHelpers.findClass("com.android.launcher3.notification.NotificationListener", loader);
        Calls.hook(listener, "onListenerConnected", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("At a Glance: notifications", () -> {
                    StatusBarNotification[] all = ((NotificationListenerService) param.thisObject).getActiveNotifications();
                    if (all != null) for (StatusBarNotification n : all) posted(n);
                });
            }
        });
        XposedBridge.hookAllMethods(listener, "onNotificationPosted", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) { Entry.guardOnce("At a Glance: notification", () -> posted((StatusBarNotification) param.args[0])); }
        });
        XposedBridge.hookAllMethods(listener, "onNotificationRemoved", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("At a Glance: notification", () -> {
                    StatusBarNotification n = (StatusBarNotification) param.args[0];
                    if (feed != null) feed.removed(n);
                    else if (n != null) synchronized (early) { early.removeIf(e -> e.getKey().equals(n.getKey())); }
                });
            }
        });
    }

    private static void posted(StatusBarNotification n) {
        if (n == null) return;
        if (feed != null) {
            feed.posted(n);
            return;
        }
        // Only the few that would count are worth keeping.
        if (!Feed.wants(n)) return;
        synchronized (early) {
            early.removeIf(e -> e.getKey().equals(n.getKey()));
            if (early.size() < 20) early.add(n);
        }
    }
}

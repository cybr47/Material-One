package com.quinnobc.materialone.hook;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Insets;
import android.graphics.Point;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import java.lang.reflect.Constructor;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.Objects;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Swaps the dock and the search bar on the cover screen, so the bar is at the very bottom, as on a Pixel.
 *
 * One UI stacks them as grid, search bar, dock, and works out each place from the dock's height. So the dock's area
 * grows by the height of the bar's area, with the extra room at its bottom, the grid stops leaving room for the bar,
 * and the bar goes to the bottom edge. The grid ends up exactly where it was.
 *
 * The inner screen keeps One UI's order: its dock is the taskbar, which has to stay at the edge. So does landscape,
 * where the dock is at the side.
 */
final class DockHooks {
    private static final String COMMON = "com.honeyspace.ui.common.", CALCULATOR = COMMON + "workspace.HomeMarginCalculator";
    /** The cover screen's dock. The name is scrambled and only right for this One UI Home, so {@link #dock} checks it. */
    private static final String DOCK = "rc.m0";
    /** View tag. Has to look like an app's resource id. */
    private static final int KEY = 0x7E4D4F32;

    /** Only when every part of the swap could be hooked. Half of it would put the bar on top of the dock. */
    private static volatile boolean ready;
    /** Height of the dock's area with the room for the bar, that room, and the navigation bar under it. */
    private static volatile int area, added, inset;
    private static int fraction;
    /** The dock's view model, its state, and what that is while a folder is open. */
    private static Field model, state;
    private static Class<?> popup;
    private static String told = "";

    /**
     * In dp. The dock goes down by this much, so there's as much room from the last row of apps to the page dots as from there to the dock, and from the dock to the search bar.
     * Without navigation buttons all rows are a bit taller.
     */
    private static final float LOWER = 10.5f, LOWER_GESTURES = 12.8f;

    private DockHooks() {}

    static void hook(ClassLoader loader) throws Exception {
        Class<?> calculator = XposedHelpers.findClass(CALCULATOR, loader);
        XposedBridge.hookAllConstructors(dock(loader, calculator), new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("dock above the search bar", () -> {
                    if (param.args.length != 6) return;
                    int room = room(param.args[4], (Context) param.args[0]);
                    if (room == 0 || !"HOTSEATBAR".equals(((Enum<?>) param.args[2]).name())) return;
                    boolean done = false;
                    try {
                        Object bottom = XposedHelpers.callMethod(param.thisObject, "D"), top = XposedHelpers.callMethod(param.thisObject, "H");
                        int stock = (Integer) XposedHelpers.callMethod(bottom, "getValue"), under = bottom(param.args[1]), over = (Integer) XposedHelpers.callMethod(top, "getValue");
                        if (stock != under) throw new IllegalStateException("dock padding is " + stock + ", not " + under);
                        int lower = lower((Context) param.args[0], under);
                        XposedHelpers.callMethod(top, "setValue", over + lower);
                        XposedHelpers.callMethod(bottom, "setValue", stock + room - lower);
                        done = true;
                    } finally {
                        // Without this part the others have to stop too.
                        if (!done) ready = false;
                    }
                });
            }
        });
        Class<?> style = XposedHelpers.findClass(COMMON + "qsb.QSBLayoutStyle", loader);
        XposedHelpers.findField(style, "homeMarginCalculator");
        Calls.hook(style, "createPositionInfo", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("search bar under the dock", () -> {
                    Object margins = XposedHelpers.getObjectField(param.thisObject, "homeMarginCalculator");
                    if (!"BAR".equals(((Enum<?>) param.args[1]).name()) || room(margins, (Context) param.args[0]) == 0) return;
                    inset = bottom(XposedHelpers.callMethod(margins, "getWindowBounds", param.args[0]));
                    param.setResult(new Point(0, inset));
                });
            }
        });
        Class<?> grid = XposedHelpers.findClass(COMMON + "cellLayoutInfo.CellLayoutInfoImpl", loader);
        XposedHelpers.findField(grid, "homeMarginCalculator");
        Calls.hook(grid, "getQSBContainerHeight", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("home grid above the dock", () -> {
                    if (param.getResult() == null || !param.args[0].getClass().getSimpleName().equals("WideFoldFrontCellLayoutInfo")) return;
                    int room = room(XposedHelpers.getObjectField(param.thisObject, "homeMarginCalculator"), (Context) param.args[1]);
                    param.setResult((Integer) param.getResult() - room);
                });
            }
        });
        Calls.hook(calculator, "calculateWideFoldCoverWorkspaceMarginRatio", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("dock's area", () -> {
                    int room = room(param.thisObject, (Context) param.args[0]);
                    if (room == 0) return;
                    param.setResult((Integer) param.getResult() + room);
                    area = (Integer) param.getResult();
                    added = room;
                });
            }
        });
        // The dock lies over the search bar now, and One UI's keeps every touch in its area, on an icon or not.
        Class<?> over = XposedHelpers.findClass("com.honeyspace.ui.honeypots.hotseat.presentation.HotseatContainer", loader);
        popup = XposedHelpers.findClass("com.honeyspace.sdk.PopupFolderMode", loader);
        model = XposedHelpers.findField(over, "a");
        state = XposedHelpers.findField(model.getType(), "H0");
        if (!state.getType().getSimpleName().equals("HoneyState")) throw new IllegalStateException("the dock's state isn't where it was");
        Calls.hook(over, "dispatchTouchEvent", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("touches on the search bar", () -> {
                    MotionEvent e = (MotionEvent) param.args[0];
                    if (e.getActionMasked() != MotionEvent.ACTION_DOWN || !Boolean.TRUE.equals(param.getResult()) || !onBar((View) param.thisObject, e.getY())) return;
                    param.setResult(false);
                });
            }
        });
        Class<?> bar = XposedHelpers.findClass(COMMON + "qsb.QSBContainer", loader);
        Calls.hook(bar, "onAttachedToWindow", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) { Entry.guardOnce("page dots above the dock", () -> watch((View) param.thisObject)); }
        });
        // These may have been compiled with copies of what's hooked above inside.
        ShadeHooks.unInline(calculator, "getWorkspaceMarginRatio");
        ShadeHooks.unInline(calculator, "getWorkspaceMargin");
        ShadeHooks.unInline(grid, "getBottomPadding");
        ShadeHooks.unInline(style, "update");
        ready = true;
    }

    private static Class<?> dock(ClassLoader loader, Class<?> calculator) {
        Class<?> type = XposedHelpers.findClassIfExists(DOCK, loader), settings = XposedHelpers.findClass("com.honeyspace.common.qsb.QSBSettingController", loader);
        // Of all the docks only the cover screen's asks about the search bar.
        if (type != null) for (Constructor<?> c : type.getDeclaredConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length == 6 && p[0] == Context.class && p[2].isEnum() && p[4] == calculator && p[5] == settings && XposedHelpers.findMethodExactIfExists(type, "D") != null
                    && XposedHelpers.findMethodExactIfExists(type, "H") != null) return type;
        }
        throw new IllegalStateException("this One UI Home has another dock, the search bar stays above it");
    }

    /** Height of the navigation bar. */
    private static int bottom(Object bounds) { return ((Insets) XposedHelpers.callMethod(bounds, "getInsets")).bottom; }

    /** Height of the search bar's area, or 0 where One UI's own order stays. */
    @SuppressLint("DiscouragedApi")
    private static int room(Object margins, Context context) {
        if (!ready || !(Boolean) XposedHelpers.callMethod(margins, "getUseQSBLayoutStyle") || (Boolean) XposedHelpers.callMethod(margins, "isVerticalUI", context)) return 0;
        if (!"WIDE_FOLD_COVER".equals(((Enum<?>) XposedHelpers.callMethod(margins, "getDeviceDisplayType", false)).name())) return 0;
        // With the dock hidden in Home Up, One UI has the bar at the bottom already.
        Object homeUp = XposedHelpers.callMethod(XposedHelpers.getObjectField(margins, "preferenceDataSource"), "getHomeUp");
        if (!(Boolean) XposedHelpers.callMethod(XposedHelpers.callMethod(XposedHelpers.callMethod(homeUp, "getHotseat"), "getValue"), "getShow")) return 0;
        Resources res = context.getResources();
        if (fraction == 0) fraction = res.getIdentifier("homescreen_search_container_height_wide_fold_front", "fraction", HomeHooks.HOME);
        Point screen = (Point) XposedHelpers.callMethod(XposedHelpers.callMethod(margins, "getWindowBounds", context), "getBaseScreenSize");
        return fraction == 0 ? 0 : Math.round(res.getFraction(fraction, screen.y, 1));
    }

    private static int lower(Context context, int under) {
        float dp = context.getResources().getDisplayMetrics().density;
        return Math.round((under < 32 * dp ? LOWER_GESTURES : LOWER) * dp);
    }

    /** Half way from the last row of apps to the dock, from the top of the home screen. NaN where the two aren't ours to place. */
    static float betweenAppsAndDock(View bar, View home) {
        // Only while the bar is where we put it: not on the inner screen, and not in landscape.
        if (area == 0 || home.getWidth() > home.getHeight() || ((ViewGroup.MarginLayoutParams) bar.getLayoutParams()).bottomMargin >= area) return Float.NaN;
        return home.getHeight() - area - inset + lower(home.getContext(), inset) / 2f;
    }

    /** Whether a touch on the dock is in the part that belongs to the search bar. With a folder open any touch closes it, so that stays. */
    static boolean onBar(View dock, float y) throws IllegalAccessException {
        // Anything else is a dock that hasn't been given its new height, on this screen or at all.
        if (area == 0 || Math.abs(dock.getHeight() - area - inset) > 2 || y < area - added + lower(dock.getContext(), inset)) return false;
        return !popup.isInstance(state.get(model.get(dock)));
    }

    /** The page dots sit right above the dock's area, which would now be on the last row of icons. There's just enough room between the two. */
    private static void watch(View bar) {
        if (bar.getTag(KEY) != null) return;
        int[] skipped = {0};
        HomeDots ours = new HomeDots(bar);
        ViewTreeObserver.OnPreDrawListener look = () -> {
            boolean[] moved = {false};
            Entry.guardOnce("page dots above the dock", () -> moved[0] = dots(bar));
            Entry.guardOnce("page dots", ours::look);
            // A frame with the dots in the old place isn't shown, unless One UI ever keeps putting them back.
            skipped[0] = moved[0] ? skipped[0] + 1 : 0;
            return !moved[0] || skipped[0] > 3;
        };
        bar.setTag(KEY, look);
        bar.getViewTreeObserver().addOnPreDrawListener(look);
        bar.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}

            @Override public void onViewDetachedFromWindow(View v) {
                v.getViewTreeObserver().removeOnPreDrawListener(look);
                ours.done();
                v.removeOnAttachStateChangeListener(this);
                v.setTag(KEY, null);
            }
        });
    }

    @SuppressLint("DiscouragedApi")
    static boolean dots(View bar) {
        if (area == 0 || bar.getHeight() == 0 || !(bar.getParent() instanceof ViewGroup)) return false;
        ViewGroup pot = (ViewGroup) bar.getParent();
        ViewGroup.MarginLayoutParams at = (ViewGroup.MarginLayoutParams) bar.getLayoutParams();
        // Only while the bar is where we put it: not on the inner screen, and not in landscape.
        if (at.bottomMargin >= area || pot.getWidth() > pot.getHeight()) return false;
        View dots = seen.get();
        if (dots == null || dots.getParent() != pot && !(dots.isAttachedToWindow() && dots.getRootView() == pot.getRootView())) seen = new WeakReference<>(dots = pot.findViewById(id(pot, "page_indicator_container")));
        if (dots == null || dots.getHeight() == 0) return false;
        ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) dots.getLayoutParams();
        // One UI's place for them on the home screen. While pages are being edited they're elsewhere, and stay there.
        if (p.bottomMargin == area || p.bottomMargin == area + inset) {
            p.bottomMargin = area + inset - (dots.getHeight() + lower(pot.getContext(), inset)) / 2;
            dots.setLayoutParams(p);
            return true;
        }
        // Runs on every frame of the home screen, so the log line is only made when something is somewhere else.
        int now = Objects.hash(area, bar.getTop(), bar.getHeight(), dots.getTop(), pot.getHeight());
        if (now != toldFor) {
            toldFor = now;
            tell(bar, dots);
        }
        return false;
    }

    private static WeakReference<View> seen = new WeakReference<>(null);
    private static int toldFor;

    private static int id(View in, String name) { return Ids.of(in.getResources(), "id", name, HomeHooks.HOME); }

    /** For the log: where everything ended up. */
    private static void tell(View bar, View dots) {
        View root = bar.getRootView(), dock = root.findViewById(id(bar, "hotseat_cell_layout"));
        View icon = dock instanceof ViewGroup && ((ViewGroup) dock).getChildCount() > 0 ? ((ViewGroup) dock).getChildAt(0) : null;
        if (icon == null || icon.getHeight() == 0) {
            // The dock isn't there yet: look again on the next frame.
            toldFor = 0;
            return;
        }
        if (told.length() > 400) return;
        String now = "search bar at " + span(bar) + ", dock at " + span(icon) + ", page dots at " + span(dots);
        if (told.contains(now)) return;
        told += now;
        Entry.log(now + " of " + root.getHeight() + "px");
    }

    /** Where it was laid out, without the animations One UI may be running. */
    private static String span(View view) {
        int top = 0;
        for (View v = view; v != null; v = v.getParent() instanceof View ? (View) v.getParent() : null) top += v.getTop();
        return top + "-" + (top + view.getHeight());
    }
}

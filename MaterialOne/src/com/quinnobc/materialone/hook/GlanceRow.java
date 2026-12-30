package com.quinnobc.materialone.hook;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Point;
import android.graphics.Rect;
import android.util.ArrayMap;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Keeps the first row of the home page free for At a Glance, as Pixel Launcher does: all of it on the cover screen, and
 * on the inner screen as many cells as the words need.
 *
 * One UI Home only knows cells with something in them and cells without. So everything in it that looks for a free cell
 * on that page hears that these are taken, and nothing can be dropped on them, pushed there or made bigger into them.
 * Whatever is there already goes through One UI's own way for two things in one spot, which finds the second one another
 * place. It only does that while it loads the page, nothing ever gets deleted, and turning this off frees the row again.
 */
final class GlanceRow {
    private static final String SPACE = "com.honeyspace.ui.honeypots.workspace.", MODEL = SPACE + "viewmodel.WorkspaceViewModel", PAGE = SPACE + "presentation.WorkspaceCellLayout";
    /** What the words need, in dp: an event with its time and place, and the weather after it. */
    static final int NEED = 340;
    private static final Place NOWHERE = new Place(-1, false, 1, 1);

    /** The page with At a Glance on one of the two screens. */
    static final class Place {
        final int page;
        final boolean inner;
        /** The screen in dp, whichever way it's held. */
        final int wide, narrow;

        Place(int page, boolean inner, int wide, int narrow) {
            this.page = page;
            this.inner = inner;
            this.wide = wide;
            this.narrow = narrow;
        }

        /** How many cells it takes in a grid of this size. */
        int columns(Point grid) {
            if (!inner || grid.x < 2) return grid.x;
            float cell = (grid.x >= grid.y ? wide : narrow) * 0.9f / grid.x;
            return Math.min(grid.x, (int) Math.ceil(NEED / cell));
        }

        Rect cells(Point grid) { return new Rect(0, 0, columns(grid), 1); }
    }

    /** Set once everything below could be hooked. Half of it would let icons end up under the words. */
    private static volatile boolean ready;
    /** By One UI Home's model of its pages: the cover and the inner screen have one each. */
    private static final Map<Object, Place> places = Collections.synchronizedMap(new WeakHashMap<>());
    /** Set while this thread looks for a free cell on the page with At a Glance. */
    private static final ThreadLocal<Place> looking = new ThreadLocal<>();
    /** Things that have to leave the row, until they have a new place: which page, and words for the log. */
    private static final Map<Integer, Object[]> leaving = Collections.synchronizedMap(new HashMap<>());

    private GlanceRow() {}

    static boolean ready() { return ready; }

    /** Null when this model has no such page: while it's loading, in previews, on a monitor, and with a mirrored cover screen. */
    static Place of(Object model) {
        if (!ready || model == null) return null;
        Place known = places.get(model);
        if (known == null) {
            Entry.guardOnce("At a Glance's page", () -> find(model));
            known = places.get(model);
        }
        return known == NOWHERE ? null : known;
    }

    private static void find(Object model) {
        // Its own preview of the home screen, for the grid settings.
        if (XposedHelpers.getBooleanField(model, "S2")) return;
        Object space = XposedHelpers.getObjectField(model, "m");
        if (!(Boolean) XposedHelpers.callMethod(space, "isOneUiSpace") && !(Boolean) XposedHelpers.callMethod(space, "isHomeOnlySpace") || (Boolean) XposedHelpers.callMethod(XposedHelpers.callMethod(model, "z0"), "isDynamic")) {
            places.put(model, NOWHERE);
            return;
        }
        // The page the Home button goes to.
        int page = (Integer) XposedHelpers.callMethod(model, "getPageIdByRank", (Integer) XposedHelpers.callMethod(model, "x0"));
        if (page < 0) return;
        boolean inner = !"COVER".equals(((Enum<?>) XposedHelpers.callMethod(XposedHelpers.getObjectField(model, "D"), "getCurrentDisplay", false)).name());
        Configuration screen = ((Context) XposedHelpers.getObjectField(model, "c")).getResources().getConfiguration();
        int wide = Math.max(screen.screenWidthDp, screen.screenHeightDp), narrow = Math.min(screen.screenWidthDp, screen.screenHeightDp);
        // Right after unfolding, this can still be the cover screen's size.
        places.put(model, inner && narrow < 600 ? new Place(page, true, 933, 704) : new Place(page, inner, wide, narrow));
    }

    /** One UI numbers its pages across both screens, so the number alone is enough. */
    private static Place numbered(int page) {
        if (page < 0) return null;
        synchronized (places) {
            for (Place place : places.values()) if (place.page == page) return place;
        }
        return null;
    }

    static void hook(ClassLoader loader) throws Exception {
        Class<?> model = XposedHelpers.findClass(MODEL, loader), page = XposedHelpers.findClass(PAGE, loader), grid = XposedHelpers.findClass("com.honeyspace.common.grid.GridOccupancy", loader);
        // The short names are scrambled and only right for this One UI Home. Every one of them has to look as expected.
        if (XposedHelpers.findClassIfExists("xh.z0", loader) == null) throw new Unfit("this One UI Home keeps its grid in another way, so there's no At a Glance");
        Class<?> item = XposedHelpers.findClass("xh.z0", loader), target = XposedHelpers.findClass("xh.b0", loader), search = XposedHelpers.findClass("bi.g", loader), other = XposedHelpers.findClass("bi.h", loader), drag = XposedHelpers.findClass("ai.x0", loader), plan = XposedHelpers.findClass("ai.w0", loader), span = XposedHelpers.findClass("com.honeyspace.ui.common.CellAndSpan", loader);
        Class<?> wide = XposedHelpers.findClass("com.honeyspace.sdk.source.entity.SpannableItem", loader);
        Constructor<?> cell = span.getConstructor(int.class, int.class, int.class, int.class);
        for (String field : new String[]{"S2", "c", "m", "D"}) XposedHelpers.findField(model, field);
        XposedHelpers.findMethodExact(model, "x0");
        XposedHelpers.findMethodExact(model, "getPageIdByRank", int.class);
        for (String field : new String[]{"d", "m"}) if (XposedHelpers.findField(item, field).getType() != boolean.class) throw new NoSuchFieldException("item " + field);
        for (String field : new String[]{"d", "e"}) if (XposedHelpers.findField(target, field).getType() != int.class) throw new NoSuchFieldException("target " + field);
        if (XposedHelpers.findField(target, "c").getType() != Point.class || XposedHelpers.findField(plan, "a").getType() != ArrayMap.class) throw new NoSuchFieldException("target");
        if (XposedHelpers.findField(drag, "j").getType() != grid || XposedHelpers.findField(drag, "a").getType() != page) throw new NoSuchFieldException("drag");

        Method load = method(model, boolean.class, "k1", item), start = method(model, void.class, "v1", int.class), keep = method(model, void.class, "U", item, boolean.class), turned = method(model, boolean.class, "O1", item), fill = method(model, void.class, "c0", List.class, int.class, Integer.class), fits = method(model, boolean.class, "a1", int.class, target);
        Method taken = method(search, grid, "j", ArrayList.class, int.class, Point.class), room = method(search, null, "d", List.class, int.class, Point.class, Point.class, boolean.class), anywhere = null;
        for (Method m : search.getDeclaredMethods()) if (m.getName().equals("i") && m.getParameterCount() == 7 && m.getReturnType() == room.getReturnType() && m.getParameterTypes()[0] == List.class) anywhere = m;
        if (anywhere == null) throw new NoSuchMethodException("free place on any page");
        Method push = method(drag, boolean.class, "k", ArrayList.class, Rect.class, int[].class, item, plan), aim = null;
        for (Method m : page.getDeclaredMethods()) if (m.getName().equals("f0") && m.getReturnType() == target && m.getParameterCount() == 3) aim = m;
        if (aim == null) throw new NoSuchMethodException("where a finger points");
        Method resize = method(page, boolean.class, "onResizeReordered", Point.class, Point.class, int.class, boolean.class);
        Method free = method(grid, Point.class, "findVacantCell", int.class, int.class), cells = method(grid, boolean[][].class, "getCells");
        List<Method> maps = new ArrayList<>();
        for (String name : new String[]{"b", "c"}) maps.add(method(other, boolean[][].class, name, List.class, Point.class, int.class, Integer.class));

        // ---- Looking for a free cell

        XC_MethodHook within = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                // The page is a number next to a list or a target, or the thing's own.
                Object[] a = param.args;
                looking.set(numbered(a[0] instanceof Integer ? (Integer) a[0] : a.length > 1 ? (Integer) a[1] : number(a[0], "n")));
            }

            @Override protected void afterHookedMethod(MethodHookParam param) { looking.remove(); }
        };
        XC_MethodHook marked = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Place place = looking.get();
                if (place != null) mark(param.thisObject, place);
            }
        };
        XposedBridge.hookMethod(free, marked);
        XposedBridge.hookMethod(cells, marked);
        XposedBridge.hookMethod(room, within);
        XposedBridge.hookMethod(fill, within);
        XposedBridge.hookMethod(turned, within);
        XposedBridge.hookMethod(fits, within);
        XposedBridge.hookMethod(taken, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Place place = numbered((Integer) param.args[1]);
                if (place != null && param.getResult() != null) mark(param.getResult(), place);
            }
        });
        for (Method map : maps) XposedBridge.hookMethod(map, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Place place = numbered((Integer) param.args[2]);
                boolean[][] all = (boolean[][]) param.getResult();
                if (place == null || all == null) return;
                for (int x = 0, n = place.columns((Point) param.args[1]); x < n && x < all.length; x++) if (all[x].length > 0) all[x][0] = true;
            }
        });

        // ---- What's in the row when the page is loaded

        XposedBridge.hookMethod(start, new XC_MethodHook() {
            // The Home button may go to another page by now.
            @Override protected void beforeHookedMethod(MethodHookParam param) { places.remove(param.thisObject); }
        });
        XposedBridge.hookMethod(load, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("At a Glance's row", () -> {
                    Object it = param.args[0];
                    Place place = of(param.thisObject);
                    if (place == null || number(it, "n") != place.page || !covers(place, param.thisObject, it)) return;
                    leaving.put(number(it, "getId"), new Object[]{place, name(it) + " from " + where(it)});
                    // One UI's own words for "no place yet".
                    XposedHelpers.callMethod(it, "w", -1);
                    param.setResult(true);
                });
            }
        });
        Method free1 = room;
        XposedBridge.hookMethod(anywhere, new XC_MethodHook() {
            // One UI would start with the other pages. If there's room left on the same one, that's better.
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("At a Glance's row", () -> {
                    Object it = param.args[2];
                    Object[] was = it == null ? null : leaving.get(number(it, "getId"));
                    if (was == null) return;
                    Object grids = param.args[4];
                    Point all = (Point) XposedHelpers.callMethod(grids, "getUiGrid"), size = new Point(1, 1);
                    if (wide.isInstance(it)) size.set(number(it, "getSpanX"), number(it, "getSpanY"));
                    if (size.x < 1 || size.y < 1 || size.x > all.x || size.y > all.y) return;
                    int page = ((Place) was[0]).page;
                    List<Object> there = new ArrayList<>();
                    for (Object each : (List<?>) param.args[0]) if (number(each, "n") == page) there.add(each);
                    Object found = free1.invoke(param.thisObject, there, page, all, size, XposedHelpers.callMethod(grids, "getNeedLandData"));
                    if (found != null && ((Point) XposedHelpers.getObjectField(found, "b")).x >= 0) param.setResult(found);
                });
            }
        });
        XposedBridge.hookMethod(keep, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("At a Glance's row", () -> {
                    Object[] was = leaving.remove(number(param.args[0], "getId"));
                    if (was != null) Entry.log("first row made free for At a Glance: moved " + was[1] + " to " + where(param.args[0]));
                });
            }
        });

        // ---- Dragging and resizing

        XposedBridge.hookMethod(aim, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("dragging next to At a Glance", () -> {
                    Object to = param.getResult();
                    Place place = on(param.thisObject);
                    if (place == null || to == null) return;
                    Point all = (Point) XposedHelpers.callMethod(param.thisObject, "getGridSize");
                    Point at = beside(place, all, (Point) XposedHelpers.getObjectField(to, "c"), XposedHelpers.getIntField(to, "d"), XposedHelpers.getIntField(to, "e"));
                    if (at != null) XposedHelpers.setObjectField(to, "c", at);
                });
            }
        });
        XposedBridge.hookMethod(push, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("icons next to At a Glance", () -> {
                    if (on(XposedHelpers.getObjectField(param.thisObject, "a")) == null) return;
                    // How everything was, for when something gets pushed into the row.
                    Object now = XposedHelpers.getObjectField(param.thisObject, "j"), copy = XposedHelpers.newInstance(grid, XposedHelpers.callMethod(now, "getGrid"));
                    XposedHelpers.callMethod(now, "copyTo", copy);
                    Map<Object, Object> before = new HashMap<>();
                    for (Map.Entry<?, ?> each : ((ArrayMap<?, ?>) XposedHelpers.getObjectField(param.args[4], "a")).entrySet()) before.put(each.getKey(), copy(cell, each.getValue()));
                    param.setObjectExtra("cells", copy);
                    param.setObjectExtra("items", before);
                });
            }

            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("icons next to At a Glance", () -> {
                    Object copy = param.getObjectExtra("cells");
                    if (copy == null || !Boolean.TRUE.equals(param.getResult())) return;
                    Rect row = on(XposedHelpers.getObjectField(param.thisObject, "a")).cells((Point) XposedHelpers.callMethod(copy, "getGrid"));
                    @SuppressWarnings("unchecked") ArrayMap<Object, Object> now = (ArrayMap<Object, Object>) XposedHelpers.getObjectField(param.args[4], "a");
                    boolean over = false;
                    for (Object each : now.values()) over |= each != null && Rect.intersects(row, rect(each));
                    if (!over) return;
                    // The same as One UI does when something would be pushed off the page.
                    now.putAll((Map<?, ?>) param.getObjectExtra("items"));
                    XposedHelpers.callMethod(copy, "copyTo", XposedHelpers.getObjectField(param.thisObject, "j"));
                    param.setResult(false);
                });
            }
        });
        XposedBridge.hookMethod(resize, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("resizing next to At a Glance", () -> {
                    Place place = on(param.thisObject);
                    if (place == null || (Boolean) param.args[3]) return;
                    Point at = (Point) param.args[0], size = (Point) param.args[1];
                    if (Rect.intersects(place.cells((Point) XposedHelpers.callMethod(param.thisObject, "getGridSize")), new Rect(at.x, at.y, at.x + size.x, at.y + size.y))) param.setResult(false);
                });
            }
        });
        // These may have been compiled with copies of what's hooked above inside.
        for (String name : new String[]{"N0", "O1", "U", "c0", "y0", "a1", "w1", "z"}) ShadeHooks.unInline(model, name);
        for (String name : new String[]{"d", "i"}) ShadeHooks.unInline(search, name);
        for (String name : new String[]{"c", "i", "j"}) ShadeHooks.unInline(drag, name);
        ShadeHooks.unInline(page, "onDrag");
        ready = true;
    }

    private static Method method(Class<?> owner, Class<?> gives, String name, Class<?>... takes) throws NoSuchMethodException {
        Method m = owner.getDeclaredMethod(name, takes);
        if (gives != null && m.getReturnType() != gives || Modifier.isAbstract(m.getModifiers())) throw new NoSuchMethodException(owner.getName() + "." + name);
        m.setAccessible(true);
        return m;
    }

    private static void mark(Object grid, Place place) {
        Point size = (Point) XposedHelpers.callMethod(grid, "getGrid");
        // Some of these maps are only a few cells, for a group of icons that moves together.
        if (size.x > 1 && size.y > 1) XposedHelpers.callMethod(grid, "markCells", place.cells(size), true);
    }

    /** Whether one page, as a view, is the one with At a Glance. */
    static Place on(Object page) {
        Place place = of(XposedHelpers.callMethod(page, "getViewModel"));
        return place != null && (Integer) XposedHelpers.callMethod(page, "getPageId") == place.page ? place : null;
    }

    /** With the phone held this way or the other: One UI keeps a place for both, and either one can be in the row. */
    private static boolean covers(Place place, Object model, Object it) {
        Point grid = new Point((Integer) XposedHelpers.callMethod(model, "C0"), (Integer) XposedHelpers.callMethod(model, "D0"));
        if (grid.x < 2 || grid.y < 2) return false;
        if (over(place, grid, number(it, "q"), number(it, "r"))) return true;
        return (Boolean) XposedHelpers.callMethod(XposedHelpers.callMethod(model, "z0"), "getNeedLandData") && over(place, new Point(grid.y, grid.x), number(it, "h"), number(it, "i"));
    }

    private static int number(Object of, String name) { return (Integer) XposedHelpers.callMethod(of, name); }

    /** Whatever begins in the first row reaches into it, however big it is. */
    private static boolean over(Place place, Point grid, int x, int y) { return x >= 0 && y == 0 && x < place.columns(grid); }

    /** The nearest spot for something this big when a finger points at the row, or null when it doesn't. */
    static Point beside(Place place, Point grid, Point at, int wide, int high) {
        Rect row = place.cells(grid);
        if (at.x < 0 || at.y < 0 || !Rect.intersects(row, new Rect(at.x, at.y, at.x + Math.max(1, wide), at.y + Math.max(1, high)))) return null;
        boolean under = row.bottom + high <= grid.y, next = row.right + wide <= grid.x;
        if (under && (!next || row.bottom - at.y <= row.right - at.x)) return new Point(at.x, row.bottom);
        // Without either, One UI's own sign for nowhere.
        return next ? new Point(row.right, at.y) : new Point(-1, -1);
    }

    private static Rect rect(Object span) {
        int x = number(span, "getCellX"), y = number(span, "getCellY");
        return new Rect(x, y, x + number(span, "getSpanX"), y + number(span, "getSpanY"));
    }

    private static Object copy(Constructor<?> cell, Object span) throws Exception {
        if (span == null) return null;
        Rect r = rect(span);
        return cell.newInstance(r.left, r.top, r.width(), r.height());
    }

    private static String name(Object it) {
        String kind = "item";
        try {
            String all = it.toString();
            if (all.indexOf('(') > 0) kind = all.substring(0, all.indexOf('('));
        } catch (RuntimeException ignored) {
            // Not worth more than the word above.
        }
        return kind + " " + number(it, "getId");
    }

    private static String where(Object it) { return "page " + number(it, "n") + " (" + number(it, "q") + ", " + number(it, "r") + ")"; }
}

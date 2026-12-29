package com.quinnobc.materialone.hook;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Point;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;
import android.view.ViewGroup;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.draw.FolderTint;
import com.quinnobc.materialone.draw.HomeIcons;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * One UI Home's closed folders: a tonal circle with four big icons in it, as on a Pixel.
 *
 * Everything else on the home screen is a color, a size or a drawable, and comes from Overrides and ResourceHooks.
 * Nothing here is written to One UI's own records: it stores which of its folder colors was picked, not the color.
 */
final class HomeHooks {
    static final String HOME = "com.sec.android.app.launcher";
    /** One UI's nine tiny icons, which Good Lock's Home Up can change. Only the default becomes four. */
    private static final int STOCK_GRID = 3, GRID = 2;
    /** Icon size and gap as parts of the folder, so the corners of four icons stay inside the circle. */
    static final float SIZE = 0.29f, GAP = 0.05f;
    /** One UI paints its default folder this in dark mode, whatever its color resource says. */
    private static final int STOCK_NIGHT = 0x99010102;

    private static Bitmap mask, shadow;
    private static boolean logged;
    /** What open folders looked like so far, for the log. A few kinds at most. */
    private static final Set<String> opened = new HashSet<>();
    /** Whether folders with a see-through background get a circle too. That was somebody's choice, so it's off at first. */
    static boolean everyFolder;

    private HomeHooks() {}

    static void hook(ClassLoader loader) {
        Entry.guard("folders", () -> folders(loader));
        Entry.guard("folder color", () -> color(loader));
        Entry.guard("open folder", () -> open(loader));
        Entry.guard("inner screen's dock", () -> InnerDock.dock(loader));
        Entry.guard("edit mode", () -> EditHooks.hook(loader));
    }

    private static void folders(ClassLoader loader) throws Exception {
        Class<?> drawer = XposedHelpers.findClass("com.honeyspace.ui.common.folder.FolderPreviewDrawerImpl", loader);
        Field grid = XposedHelpers.findField(drawer, "iconPreviewGrid");
        XposedBridge.hookAllConstructors(drawer, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("folder grid", () -> {
                    if (grid.getInt(param.thisObject) == STOCK_GRID) grid.setInt(param.thisObject, GRID);
                });
            }
        });
        Calls.hook(drawer, "setIconPreviewGrid", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if ((Integer) param.args[0] == STOCK_GRID) param.args[0] = GRID;
            }
        });
        Calls.hook(drawer, "getSizeRatio", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guard("folder icon size", () -> {
                    if (grid.getInt(param.thisObject) == GRID) param.setResult(SIZE);
                });
            }
        });
        Calls.hook(drawer, "getChildPosition", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guard("folder icon place", () -> {
                    if (grid.getInt(param.thisObject) == GRID) {
                        param.setResult(place((Integer) param.args[0], (Integer) param.args[1], (Boolean) param.args[2], (Boolean) param.args[3]));
                    }
                });
            }
        });
        Calls.hook(drawer, "getBgMask", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("folder shape", () -> {
                    Bitmap stock = (Bitmap) param.getResult();
                    if (stock == null) return;
                    int density = density(param.args[0]);
                    if (stale(mask, stock, density)) mask = HomeIcons.circle(stock, density);
                    param.setResult(mask);
                    if (logged) return;
                    logged = true;
                    Entry.log("home folder on screen, round, " + stock.getWidth() + "px, " + grid.getInt(param.thisObject) + " across");
                });
            }
        });
        ShadeHooks.unInline(drawer, "drawShadow");
        ShadeHooks.unInline(drawer, "createBackgroundBitmap");
        Calls.hook(drawer, "createBackgroundBitmap", new XC_MethodHook() {
            private boolean told;

            /** The size, the picture, whether to paint One UI's own shape, and its color. */
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guard("folder background", () -> {
                    boolean clear = (Integer) param.args[4] >>> 24 <= 0x10, empty = !(Boolean) param.args[3] && HomeIcons.empty((Bitmap) param.args[2]);
                    if (!told) Entry.log("home folder: " + ((Boolean) param.args[3] ? "One UI's shape" : empty ? "the icon theme's picture, which is empty" : "the icon theme's picture")
                            + ", color #" + Integer.toHexString((Integer) param.args[4]) + (everyFolder ? ", circle always on" : ""));
                    told = true;
                    // An icon theme brings its own folder picture. When there's nothing in it, a folder that has a color gets our circle.
                    if (clear ? !everyFolder : !everyFolder && !empty) return;
                    param.args[3] = true;
                    Context c = (Context) param.args[0];
                    if (clear) param.args[4] = tint(c, Palette.isNight(c.getResources()));
                });
            }
        });
        // One UI bakes a squarish shadow around it.
        Calls.hook(drawer, "getShadow", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("folder shadow", () -> {
                    Bitmap stock = (Bitmap) param.getResult();
                    if (stock == null) return;
                    int density = density(param.args[0]);
                    if (stale(shadow, stock, density)) shadow = HomeIcons.blank(stock, density);
                    param.setResult(shadow);
                });
            }
        });
    }

    private static int density(Object context) { return ((Context) context).getResources().getDisplayMetrics().densityDpi; }

    private static boolean stale(Bitmap ours, Bitmap stock, int density) {
        return ours == null || ours.isRecycled() || ours.getDensity() != density || ours.getWidth() != stock.getWidth();
    }

    /** One UI's own sums, with our sizes. Large previews are drawn at one and a half times the size. */
    static Point place(int size, int index, boolean rtl, boolean large) {
        int s = large ? (int) (size * 1.5f) : size;
        float icon = SIZE * s, step = icon + GAP * s, start = (s - GAP * s - 2 * icon) / 2;
        int x = (int) (index % GRID * step + start), y = (int) (index / GRID * step + start);
        return new Point(rtl ? s - (int) icon - x : x, y);
    }

    /** Its default color only. The other four, and any custom one, were somebody's choice. */
    private static void color(ClassLoader loader) throws Exception {
        Class<?> style = XposedHelpers.findClass("com.honeyspace.ui.common.model.FolderStyle", loader);
        Field context = XposedHelpers.findField(style, "context");
        Calls.hook(style, "getColor", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("folder color", () -> {
                    if ((Integer) param.args[0] == 0 && (Integer) param.getResult() == STOCK_NIGHT) param.setResult(tint((Context) context.get(param.thisObject), true));
                });
            }
        });
        // Asked with a color it handed out earlier, possibly before dark mode or the wallpaper changed.
        Calls.hook(style, "getColorIndex", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("folder color number", () -> {
                    if ((Integer) param.getResult() != -1) return;
                    Context c = (Context) context.get(param.thisObject);
                    int color = (Integer) param.args[0];
                    if (color == tint(c, true) || color == tint(c, false)) param.setResult(0);
                });
            }
        });
    }

    /** Colors an open folder, and once per restart logs which of its several backgrounds One UI gave it. */
    private static void open(ClassLoader loader) {
        Class<?> folder = XposedHelpers.findClass("com.honeyspace.ui.honeypots.folder.presentation.open.OpenPopupFolderContainer", loader);
        XposedBridge.hookAllConstructors(folder, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                ((View) param.thisObject).addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                    @Override public void onViewAttachedToWindow(View view) {
                        Entry.guard("open folder color", () -> dress(view));
                        if (opened.size() >= 4) return;
                        view.postDelayed(() -> Entry.guard("open folder", () -> {
                            StringBuilder line = new StringBuilder("open folder on screen: ").append(describe(view));
                            ViewGroup group = (ViewGroup) view;
                            for (int i = 0; i < Math.min(3, group.getChildCount()); i++) line.append(", ").append(describe(group.getChildAt(i)));
                            if (opened.add(line.toString())) Entry.log(line.toString());
                        }), 900);
                    }

                    @Override public void onViewDetachedFromWindow(View view) {}
                });
            }
        });
    }

    private static void dress(View folder) {
        View top = part(folder, "stroke_background");
        if (top == null) return;
        if (!(top.getBackground() instanceof FolderTint)) top.setBackground(new FolderTint(top, part(folder, "colorBackground")));
        // One UI hides its rim over some backgrounds. The color has to show over all of them.
        top.setVisibility(View.VISIBLE);
    }

    @SuppressLint("DiscouragedApi")
    private static View part(View folder, String name) {
        int id = folder.getResources().getIdentifier(name, "id", HOME);
        return id == 0 ? null : folder.findViewById(id);
    }

    private static String describe(View view) {
        Drawable b = view.getBackground();
        String look = b == null ? "none" : b.getClass().getSimpleName();
        if (b instanceof LayerDrawable && ((LayerDrawable) b).getNumberOfLayers() > 0) b = ((LayerDrawable) b).getDrawable(0);
        ColorStateList fill = b instanceof GradientDrawable ? ((GradientDrawable) b).getColor() : null;
        if (fill != null) look += " #" + Integer.toHexString(fill.getDefaultColor());
        else if (b instanceof ColorDrawable) look += " #" + Integer.toHexString(((ColorDrawable) b).getColor());
        return view.getClass().getSimpleName() + " " + view.getWidth() + "x" + view.getHeight() + (view.getVisibility() == View.VISIBLE ? " " : " (hidden) ") + look;
    }

    private static int tint(Context context, boolean night) { return Overrides.folder(context.getResources(), night); }
}

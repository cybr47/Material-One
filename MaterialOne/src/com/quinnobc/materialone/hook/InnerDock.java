package com.quinnobc.materialone.hook;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Point;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.Arrays;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * The home screen's search bar and dock on the inner screen, as on a Pixel Fold: a long bar, and the dock's icons
 * spread over the same width. One UI has a short bar with the icons close together in the middle.
 *
 * On a grid of eight columns both line up with the icons of the second and the seventh.
 */
final class InnerDock {
    /** Of the screen's width. */
    static final float WIDTH = 0.626f;
    /** The most one icon may take, so that three of them don't end up miles apart. */
    private static final float WIDEST = 0.16f;
    /** The dock of any screen, and the inner screen's measurements it uses. Scrambled names, so {@link #sizes} checks them. */
    private static final String DOCK = "rc.d0", SIZES = "rc.n0";

    /** Icons in the dock that One UI is measuring on this thread. */
    private static final ThreadLocal<Integer> icons = new ThreadLocal<>();
    private static int iconSize;
    private static String told = "";

    private InnerDock() {}

    static void bar(ClassLoader loader) {
        Class<?> style = XposedHelpers.findClass("com.honeyspace.ui.common.qsb.WideFoldMainLayoutStyle", loader);
        // With One UI's own search next to Google's this is the width of both.
        Calls.hook(style, "getContainerWidthBySamsung", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("inner screen's search bar", () -> {
                    int width = Math.round((Integer) XposedHelpers.callMethod(param.thisObject, "getWidth") * WIDTH);
                    if (width > (Integer) param.getResult()) param.setResult(width);
                });
            }
        });
        for (String user : new String[]{"containerWidth_delegate$lambda$0", "finderSearchBarWidthWithGoogle_delegate$lambda$0", "containerSpacing_delegate$lambda$0"}) {
            ShadeHooks.unInline(style.getSuperclass(), user);
        }
    }

    static void dock(ClassLoader loader) {
        Class<?> calculator = XposedHelpers.findClass("com.honeyspace.ui.common.workspace.HomeMarginCalculator", loader), dock = XposedHelpers.findClassIfExists(DOCK, loader);
        Constructor<?> sizes = sizes(loader, calculator), maker = null;
        if (dock != null) for (Constructor<?> c : dock.getDeclaredConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length > 6 && p[0] == Context.class && p[1] == int.class && p[2] == Point.class && Arrays.asList(p).contains(calculator)) maker = c;
        }
        if (sizes == null || maker == null) throw new IllegalStateException("this One UI Home has another dock, its icons stay where they are");
        Field widest = XposedHelpers.findField(sizes.getDeclaringClass(), "v0");
        if (widest.getType() != int.class) throw new IllegalStateException("this One UI Home has another dock, its icons stay where they are");
        XposedBridge.hookAllConstructors(dock, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args.length > 1) icons.set((Integer) param.args[1]);
            }

            @Override protected void afterHookedMethod(MethodHookParam param) { icons.remove(); }
        });
        XposedBridge.hookAllConstructors(sizes.getDeclaringClass(), new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("inner screen's dock", () -> {
                    Integer count = icons.get();
                    // Not in the taskbar, and not where the dock is a column at the side.
                    if (count == null || param.args.length != 10 || !"HOTSEATBAR".equals(((Enum<?>) param.args[2]).name()) || (Boolean) param.args[4]) return;
                    if (!"WideFoldMainLayoutInfo".equals(XposedHelpers.callMethod(param.thisObject, "getTAG"))) throw new IllegalStateException("not the inner screen's dock");
                    Context context = (Context) param.args[0];
                    int screen = ((Point) XposedHelpers.callMethod(param.args[1], "getBaseScreenSize")).x, stock = widest.getInt(param.thisObject);
                    int ours = cell(screen, icon(context.getResources(), screen), count, stock);
                    if (ours == stock) return;
                    widest.setInt(param.thisObject, ours);
                    String now = count + " dock icons " + ours + "px apart instead of " + stock + "px, search bar " + Math.round(screen * WIDTH) + " of " + screen + "px";
                    if (now.equals(told)) return;
                    told = now;
                    Entry.log(now);
                });
            }
        });
    }

    private static Constructor<?> sizes(ClassLoader loader, Class<?> calculator) {
        Class<?> type = XposedHelpers.findClassIfExists(SIZES, loader);
        if (type != null) for (Constructor<?> c : type.getDeclaredConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length == 10 && p[0] == Context.class && p[2].isEnum() && p[4] == boolean.class && p[5] == calculator && XposedHelpers.findMethodExactIfExists(type, "w") != null) return c;
        }
        return null;
    }

    /** Room for each icon. One UI keeps less when a full dock wouldn't fit otherwise. */
    static int cell(int screen, int icon, int count, int stock) {
        if (count < 2) return stock;
        // From the left edge of the first icon to the right edge of the last one.
        return Math.max(stock, Math.round(Math.min(screen * WIDEST, (screen * WIDTH - icon) / (count - 1))));
    }

    @SuppressLint("DiscouragedApi")
    private static int icon(Resources res, int screen) {
        if (iconSize == 0) iconSize = res.getIdentifier("launcher_icon_size_ratio_less_8_wide_fold_main", "fraction", HomeHooks.HOME);
        return iconSize == 0 ? 0 : Math.round(res.getFraction(iconSize, screen, 1));
    }
}

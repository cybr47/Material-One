package com.quinnobc.materialone.hook;

import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.draw.Seams;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** The page behind Settings' search bar, which is an app of its own: gaps between results, and a plain search bar. Colors are in Overrides. */
final class FinderHooks {
    static final String SEARCH = "com.android.settings.intelligence";
    private static final String WIDGETS = "com.samsung.android.settings.intelligence.search.widget.";

    private static final Seams seams = new Seams();
    private static boolean hooked, quiet;

    private FinderHooks() {}

    static void hook(ClassLoader loader) {
        Entry.guard("settings search window", SettingsHooks::window);
        Entry.guard("settings search results", () -> results(loader));
        // The light that moves around the search bar. One UI copes without it on phones that don't have it.
        Entry.guard("settings search bar", () -> Calls.hook(XposedHelpers.findClass(WIDGETS + "VisualEffectView", loader), "setEffect", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) { param.setResult(null); }
        }));
    }

    /** The list's lines are drawn by a class without a name of its own, so it's taken from the first list there is. */
    private static void results(ClassLoader loader) {
        XposedBridge.hookAllConstructors(XposedHelpers.findClass(WIDGETS + "SearchResultRecyclerView", loader), new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (hooked) return;
                hooked = true;
                Entry.guard("settings search lines", () -> lines(XposedHelpers.getObjectField(param.thisObject, "mDividerItemDecoration").getClass()));
            }
        });
    }

    private static void lines(Class<?> own) throws Exception {
        Method wanted = null;
        for (Method m : own.getDeclaredMethods()) {
            Class<?>[] in = m.getParameterTypes();
            if (m.getReturnType() == boolean.class && in.length == 2 && ViewGroup.class.isAssignableFrom(in[0]) && in[1] == View.class) wanted = m;
        }
        if (wanted == null) throw new NoSuchMethodException("which rows get a line");
        wanted.setAccessible(true);
        Method line = wanted;
        Calls.hook(own, "onDraw", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Canvas canvas = (Canvas) param.args[0];
                    ViewGroup list = (ViewGroup) param.args[1];
                    float dp = list.getResources().getDisplayMetrics().density;
                    int page = Overrides.page(list.getResources(), Palette.isNight(list.getResources()));
                    for (int i = 0; i < list.getChildCount(); i++) {
                        View row = list.getChildAt(i);
                        if ((Boolean) line.invoke(param.thisObject, list, row)) seams.draw(canvas, row.getLeft(), row.getRight(), Math.round(row.getY()) + row.getHeight(), dp, page);
                    }
                    param.setResult(null);
                } catch (Throwable t) {
                    if (quiet) return;
                    quiet = true;
                    Entry.log("settings search lines failed: " + t);
                }
            }
        });
    }
}

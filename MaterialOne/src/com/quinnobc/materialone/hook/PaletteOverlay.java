package com.quinnobc.materialone.hook;

import java.util.Collection;
import java.util.Iterator;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * With Color palette on, Samsung lays its own per-app overlay ("SemWT_<app>") over the app's colours, and
 * overlays beat everything. In Settings and its search page, where every colour comes from the shared tokens, that overlay is
 * dropped so the Material roles show instead. The palette itself stays, so it still follows the wallpaper.
 */
final class PaletteOverlay {
    private PaletteOverlay() {}

    static void hook(String packageName) {
        if (!SettingsHooks.SETTINGS.equals(packageName) && !FinderHooks.SEARCH.equals(packageName)) return;
        String marker = "SemWT_" + packageName + "-";
        Class<?> manager = XposedHelpers.findClass("android.app.ResourcesManager", null);
        XC_MethodHook hook = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (!(param.getResult() instanceof Collection)) return;
                for (Iterator<?> it = ((Collection<?>) param.getResult()).iterator(); it.hasNext(); ) {
                    Object path = XposedHelpers.getObjectField(it.next(), "path");
                    if (path instanceof String && ((String) path).contains(marker)) it.remove();
                }
            }
        };
        if (XposedBridge.hookAllMethods(manager, "extractApkKeys", hook).isEmpty()) {
            Entry.log("no extractApkKeys here; Samsung's own palette overlay stays on top");
        }
    }
}

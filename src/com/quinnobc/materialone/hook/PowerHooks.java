package com.quinnobc.materialone.hook;

import android.content.res.Resources;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * The power menu. Its buttons are drawables, swapped in ResourceHooks, and PowerCard draws the card behind them. The code
 * that lays the menu out is in Android's framework rather than in SystemUI, so this works from the finished window. The
 * first time the menu opens, its layout goes in the log.
 */
final class PowerHooks {
    private static final String MENU = "com.android.systemui.globalactions.presentation.view.SamsungGlobalActionsDialog";
    private static boolean logged;

    private PowerHooks() {}

    static void hook(ClassLoader loader) {
        Entry.guard("power menu", () -> {
            Class<?> menu = XposedHelpers.findClass(MENU, loader);
            Calls.hook(menu, "showDialog", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    card(0);
                    // Once its opening animation is over.
                    if (!logged) new Handler(Looper.getMainLooper()).postDelayed(() -> Entry.guard("power menu", () -> {
                        View window = window();
                        if (window == null || logged) return;
                        logged = true;
                        describe("power menu on screen", window);
                    }), 900);
                }
            });
        });
    }

    /** The window is normally up by the time showDialog returns. */
    private static void card(int tries) {
        Entry.guard("power menu card", () -> {
            View window = window();
            if (window != null) PowerCard.attach(window);
            else if (tries < 20) new Handler(Looper.getMainLooper()).postDelayed(() -> card(tries + 1), 16);
        });
    }

    /** The newest window with the menu's buttons in it. */
    private static View window() {
        Object windows = XposedHelpers.callStaticMethod(XposedHelpers.findClass("android.view.WindowManagerGlobal", null), "getInstance");
        List<?> roots = new ArrayList<>((List<?>) XposedHelpers.getObjectField(windows, "mViews"));
        for (int i = roots.size() - 1; i >= 0; i--) {
            View view = (View) roots.get(i);
            int id = view.getResources().getIdentifier("sec_global_actions_item_list", "id", ShadeHooks.SYSTEMUI);
            if (id != 0 && view.findViewById(id) != null) return view;
        }
        return null;
    }

    static void describe(String title, View window) {
        StringBuilder out = new StringBuilder(title);
        write(out, window, 0, window.getResources().getDisplayMetrics().density);
        Entry.log(out.toString());
    }

    private static void write(StringBuilder out, View view, int depth, float dp) {
        if (view.getVisibility() == View.GONE || out.length() > 6000) return;
        String name = "";
        if (view.getId() > 0) {
            try {
                name = " " + view.getResources().getResourceEntryName(view.getId());
            } catch (Resources.NotFoundException ignored) {
                // Made in code.
            }
        }
        int[] at = new int[2];
        view.getLocationInWindow(at);
        out.append(String.format(java.util.Locale.ROOT, "%n%s%s%s %.0f,%.0f %.0fx%.0f a%.1f%s", " ".repeat(depth), view.getClass().getSimpleName(), name,
                at[0] / dp, at[1] / dp, view.getWidth() / dp, view.getHeight() / dp, view.getAlpha(), view.getVisibility() == View.INVISIBLE ? " hidden" : ""));
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) write(out, ((ViewGroup) view).getChildAt(i), depth + 1, dp);
    }
}

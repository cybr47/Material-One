package com.quinnobc.materialone.hook;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentCallbacks;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.Window;
import android.view.WindowInsetsController;

import com.quinnobc.materialone.core.Palette;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * The navigation buttons on the home screen match light and dark mode: light buttons in light mode, dark ones in dark mode. With "Stand out on
 * the home screen" it's the other way round, as in apps.
 *
 * SystemUI paints the buttons the way the app on screen asks for. One UI Home asks by how bright the wallpaper is, and now and then
 * changes its mind. Only what it asks for the buttons is changed; the status bar is left as it is. Over the app drawer, an open folder and
 * recents there's a sheet in the mode's own color behind them, so there they always stand out.
 */
final class HomeBars {
    private static final int BUTTONS = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;

    /** Those of One UI Home's own screens. Edge panels and pop-ups ask for themselves. */
    private static final Set<Object> ours = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<Activity> open = Collections.newSetFromMap(new WeakHashMap<>());
    private static boolean told;
    /** Dark in light mode and light in dark mode, whatever is behind them. Changed from our app while this runs. */
    static boolean standOut;
    /** What One UI Home last said about itself. Without {@link #known} nobody can tell if there's a sheet behind the buttons. */
    private static boolean known, wallpaper = true, recents;
    private static final Set<String> heard = new HashSet<>();

    private HomeBars() {}

    /** This runs before Android has set the app up, so there's nothing to be had from {@code app} yet, not even its class loader. */
    static void hook(Application app, ClassLoader loader) {
        Entry.guard("home's screens", () -> screens(loader));
        Calls.hook(XposedHelpers.findClass("android.view.InsetsController", null), "setSystemBarsAppearance", new XC_MethodHook() {
            /** What to turn on, and which of them this is about. */
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                int about = (Integer) param.args[1];
                if ((about & BUTTONS) == 0 || !ours.contains(param.thisObject)) return;
                param.args[0] = asked((Integer) param.args[0], dark(Palette.isNight(app.getResources())));
            }
        });
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(Activity a) {
                Entry.guardOnce("navigation buttons at home", () -> {
                    open.add(a);
                    ask(a);
                    // Its window may not be up yet, and One UI asks once more when it is.
                    a.getWindow().getDecorView().post(() -> Entry.guardOnce("navigation buttons at home", () -> ask(a)));
                });
            }

            @Override public void onActivityDestroyed(Activity a) { open.remove(a); }
            @Override public void onActivityCreated(Activity a, Bundle state) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle state) {}
        });
        app.registerComponentCallbacks(new ComponentCallbacks() {
            /** Light and dark mode can change without the screen starting over. */
            @Override public void onConfigurationChanged(Configuration config) {
                Entry.guardOnce("navigation buttons at home", HomeBars::askAll);
            }

            @Override public void onLowMemory() {}
        });
    }

    /** Each of its screens reports here when it comes to the front, and says whether the wallpaper is right behind the bars. */
    private static void screens(ClassLoader loader) {
        Class<?> face = XposedHelpers.findClass("com.honeyspace.common.interfaces.WhiteBgColorUpdater", loader), own = null;
        // Scrambled names: the Fold's One UI Home, then the S25's.
        for (String name : new String[]{"a6.g", "b6.e"}) {
            Class<?> found = XposedHelpers.findClassIfExists(name, loader);
            if (found != null && found != face && face.isAssignableFrom(found)) own = found;
        }
        if (own == null) throw new Unfit("this One UI Home doesn't say what's behind the navigation buttons, so they go by dark mode");
        // (window, 3 for the buttons, wallpaper behind it, never mind the wallpaper, which screen)
        Calls.hook(own, "changeWhiteBgSystemUIColor", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                String screen = (String) param.args[4];
                // Recents doesn't give its name, and comes and goes on top of the others.
                if (screen == null) recents = (Boolean) param.args[3];
                else if (!screen.equals("workspace")) {
                    wallpaper = (Boolean) param.args[2];
                    if (wallpaper) recents = false;
                }
                if (heard.size() < 12 && heard.add(screen + wallpaper + recents)) Entry.log("home's screens: " + (recents ? "recents" : screen) + (wallpaper && !recents ? ", right on the wallpaper" : ", on a sheet"));
            }
        });
        known = true;
    }

    /** Whether it's the dark buttons. */
    static boolean dark(boolean night) { return known && wallpaper && !recents && !standOut ? night : !night; }

    static int asked(int wanted, boolean dark) { return dark ? wanted | BUTTONS : wanted & ~BUTTONS; }

    /** Switched in our app. Works right away. */
    static void standOut(boolean on) {
        if (standOut == on) return;
        standOut = on;
        Entry.guard("navigation buttons at home", HomeBars::askAll);
    }

    private static void askAll() {
        List<Activity> now = new ArrayList<>(open);
        for (Activity a : now) ask(a);
    }

    private static void ask(Activity a) {
        Window window = a.getWindow();
        WindowInsetsController bars = window == null ? null : window.getInsetsController();
        if (bars == null) return;
        ours.add(bars);
        boolean night = Palette.isNight(a.getApplication().getResources()), dark = dark(night);
        bars.setSystemBarsAppearance(asked(0, dark), BUTTONS);
        if (told) return;
        told = true;
        Entry.log("navigation buttons at home: " + (dark ? "dark" : "light") + " in " + (night ? "dark" : "light") + " mode" + (standOut ? ", to stand out" : ""));
    }
}

package com.quinnobc.materialone.hook;

import android.app.AndroidAppHelper;
import android.app.Application;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentCallbacks;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.database.ContentObserver;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.UserHandle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.ImageView;

import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.draw.LogoTint;
import com.quinnobc.materialone.draw.RoundIcon;
import com.quinnobc.materialone.draw.ThemedIcon;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * One UI can already put app icons in the palette's colors, but only the ones that come with a one-color picture. While
 * that setting is on, this does it for every app: home screen, dock, folders, drawer and recents all get their icons
 * from the same few methods. While it's off, nothing here does anything.
 *
 * One UI Home keeps finished icons in its storage. The palette goes into the note it saves with them, so it draws them
 * again when the colors change. It already does that by itself for dark mode, and when the setting is changed.
 */
final class ThemedHooks {
    /** Their icons show the time and the date, and only the finished picture has those. */
    private static final Set<String> LIVE = new HashSet<>(Arrays.asList("com.sec.android.app.clockpackage", "com.samsung.android.calendar"));

    /** One UI's own switch, next to its color palette. */
    static final String SETTING = "colortheme_app_icon";

    /** The plain icon might come through the same methods. */
    private static final ThreadLocal<Boolean> busy = new ThreadLocal<>();
    private static WeakReference<Object> cache = new WeakReference<>(null);
    private static int print;

    private ThemedHooks() {}

    /** Asked every time, since it can be changed while One UI Home runs. Android keeps the answer at hand. */
    static boolean on() {
        Application app = AndroidAppHelper.currentApplication();
        return app != null && Settings.Global.getInt(app.getContentResolver(), SETTING, 0) == 1;
    }

    /** Null leaves the icon alone. */
    static Drawable of(XC_MethodHook.MethodHookParam param, Drawable stock) {
        if (Boolean.TRUE.equals(busy.get())) return null;
        busy.set(true);
        try {
            Application app = AndroidAppHelper.currentApplication();
            if (app == null) return null;
            Resources res = app.getResources();
            boolean night = Palette.isNight(res);
            String[] owner = new String[1];
            Drawable raw = plain(app, param, owner);
            // Shortcuts can be photos of people. Only the ones that bring a one-color picture take part.
            boolean shortcut = owner[0] == null;
            if (shortcut && !ThemedIcon.ready(raw)) return null;
            Drawable themed = LIVE.contains(owner[0]) ? null : ThemedIcon.of(res, raw, night);
            IconHooks.tell("themed", (themed == null ? "from a picture" : ThemedIcon.ready(raw) ? "with the app's own logo" : "from an icon's layers") + ", first was " + owner[0]);
            if (themed == null) themed = ThemedIcon.picture(res, RoundIcon.of(stock), night);
            UserHandle user = param.thisObject instanceof LauncherActivityInfo ? ((LauncherActivityInfo) param.thisObject).getUser() : null;
            return user == null || user.equals(Process.myUserHandle()) ? themed : app.getPackageManager().getUserBadgedIcon(themed, user);
        } catch (PackageManager.NameNotFoundException e) {
            // Just uninstalled, or on its way in.
            return null;
        } catch (Throwable t) {
            Entry.guardOnce("themed icon", () -> { throw t; });
            return null;
        } finally {
            busy.remove();
        }
    }

    /** The icon as the app made it, before One UI's plates and shading. */
    private static Drawable plain(Context context, XC_MethodHook.MethodHookParam param, String[] owner) throws PackageManager.NameNotFoundException {
        if (param.thisObject instanceof LauncherActivityInfo) {
            LauncherActivityInfo info = (LauncherActivityInfo) param.thisObject;
            owner[0] = info.getComponentName().getPackageName();
            return info.getIcon(640);
        }
        PackageManager packages = context.getPackageManager();
        Object of = param.args.length == 0 ? null : param.args[0];
        if (of instanceof Drawable) return (Drawable) of;
        if (of instanceof ComponentName) {
            owner[0] = ((ComponentName) of).getPackageName();
            return packages.getActivityIcon((ComponentName) of);
        }
        if (of instanceof Intent && ((Intent) of).getComponent() != null) {
            owner[0] = ((Intent) of).getComponent().getPackageName();
            return packages.getActivityIcon((Intent) of);
        }
        if (of instanceof ApplicationInfo) {
            owner[0] = ((ApplicationInfo) of).packageName;
            return ((ApplicationInfo) of).loadUnbadgedIcon(packages);
        }
        if (of instanceof String) {
            owner[0] = (String) of;
            return packages.getApplicationIcon((String) of);
        }
        owner[0] = "unknown";
        return null;
    }

    /** What saved icons were drawn with. */
    static String mark() {
        Application app = AndroidAppHelper.currentApplication();
        return app == null ? "" : "|materialone-themed-1-" + Integer.toHexString(colors(app.getResources()));
    }

    private static int colors(Resources res) {
        return ((ThemedIcon.back(res, false) * 31 + ThemedIcon.ink(res, false)) * 31 + ThemedIcon.back(res, true)) * 31 + ThemedIcon.ink(res, true);
    }

    /** One UI Home clears its icons when its palette setting changes, which can be before the new colors have arrived. */
    static void watch(Class<?> icons) {
        XposedBridge.hookAllConstructors(icons, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                cache = new WeakReference<>(param.thisObject);
                Entry.guard("icon colors", () -> {
                    Application app = AndroidAppHelper.currentApplication();
                    if (app == null || print != 0) return;
                    print = colors(app.getResources());
                    app.registerComponentCallbacks(new ComponentCallbacks() {
                        private final Handler main = new Handler(Looper.getMainLooper());
                        private final Runnable renew = () -> Entry.guard("icon colors", ThemedHooks::renew);

                        @Override public void onConfigurationChanged(Configuration config) {
                            // Light and dark mode are the same palette, but not the same logo.
                            if (on()) logos();
                            int now = colors(app.getResources());
                            if (now == print) return;
                            print = now;
                            if (!on()) return;
                            main.removeCallbacks(renew);
                            main.postDelayed(renew, 1500);
                        }

                        @Override public void onLowMemory() {}
                    });
                    Entry.log("themed icons are " + (on() ? "on" : "off") + " in One UI's settings");
                    // One UI Home draws its icons again by itself. The search bar's logo is ours to change.
                    app.getContentResolver().registerContentObserver(Settings.Global.getUriFor(SETTING), false, new ContentObserver(new Handler(Looper.getMainLooper())) {
                        @Override public void onChange(boolean self) {
                            Entry.log("themed icons turned " + (on() ? "on" : "off"));
                            logos();
                        }
                    });
                });
            }
        });
    }

    // ---- The logo in Google's search bar

    private static final String GOOGLE = "com.google.android.googlequicksearchbox";
    /** For each picture: what Google put there, what replaced it, and the colors it has. */
    private static final Map<ImageView, Object[]> logos = new WeakHashMap<>();

    static void logo(ClassLoader loader) {
        Class<?> host = XposedHelpers.findClass("com.honeyspace.ui.common.widget.HoneyAppWidgetHostView", loader);
        Calls.hook(host, "updateAppWidgetInternal", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                AppWidgetHostView view = (AppWidgetHostView) param.thisObject;
                AppWidgetProviderInfo info = view.getAppWidgetInfo();
                if (info == null || info.provider == null || !GOOGLE.equals(info.provider.getPackageName())) return;
                // Widgets are put together on another thread, so look again a little later.
                for (int wait : new int[]{0, 400, 2500}) view.postDelayed(() -> Entry.guardOnce("search bar logo", () -> logo(view)), wait);
            }
        });
    }

    static void logos() {
        for (ImageView image : new ArrayList<>(logos.keySet())) image.post(() -> Entry.guardOnce("search bar logo", () -> logo(image)));
    }

    /** In the bar under the dock, not in a widget of its own. */
    private static boolean onBar(View view) {
        for (ViewParent p = view.getParent(); p != null; p = p.getParent()) if (p.getClass().getSimpleName().equals("QSBHostViewContainer")) return true;
        return false;
    }

    private static void logo(View view) {
        if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) logo(((ViewGroup) view).getChildAt(i));
            return;
        }
        if (!(view instanceof ImageView) || ((ImageView) view).getDrawable() == null) return;
        ImageView image = (ImageView) view;
        Resources res = view.getResources();
        boolean dark = onBar(view) ? SearchHooks.dark(res) : Palette.isNight(res);
        int colors = colors(res) * 2 + (dark ? 1 : 0);
        Object[] known = logos.get(image);
        Drawable now = image.getDrawable();
        boolean ours = known != null && known[1] == now;
        if (!on()) {
            // Kept, so it can get its colors back.
            if (ours) image.setImageDrawable((Drawable) known[0]);
            else if (known == null) logos.put(image, new Object[]{now, null, 0});
            return;
        }
        if (ours && (Integer) known[2] == colors) return;
        Drawable stock = ours ? (Drawable) known[0] : now;
        Drawable tinted = LogoTint.of(res, stock, image.getWidth(), image.getHeight(), dark);
        if (tinted == null) return;
        logos.put(image, new Object[]{stock, tinted, colors});
        image.setImageDrawable(tinted);
        if (known == null || known[1] == null) Entry.log("search bar logo: palette colors");
    }

    /** clearIconCacheAndDB(reason, only what's in memory, ...), which also tells the screens to load them again. */
    private static void renew() throws Exception {
        Object icons = cache.get();
        if (icons == null) return;
        for (Method m : icons.getClass().getDeclaredMethods()) {
            Class<?>[] takes = m.getParameterTypes();
            if (takes.length != 4 || takes[0] != String.class || takes[1] != boolean.class || takes[2] != boolean.class || !takes[3].isInterface()) continue;
            Object nowhere = XposedHelpers.getStaticObjectField(XposedHelpers.findClass("kotlin.coroutines.EmptyCoroutineContext", icons.getClass().getClassLoader()), "INSTANCE");
            Object done = Proxy.newProxyInstance(icons.getClass().getClassLoader(), new Class<?>[]{takes[3]}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getContext": return nowhere;
                    case "hashCode": return System.identityHashCode(proxy);
                    case "equals": return proxy == args[0];
                    case "toString": return "Material One";
                    default: return null;
                }
            });
            m.setAccessible(true);
            m.invoke(icons, "Material One palette", false, false, done);
            Entry.log("app icons: new colors");
            return;
        }
        Entry.log("app icons: One UI Home's way to draw them again wasn't found, so new colors come with its next restart");
    }
}

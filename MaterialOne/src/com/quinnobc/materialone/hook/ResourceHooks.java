package com.quinnobc.materialone.hook;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.content.res.loader.ResourcesLoader;
import android.content.res.loader.ResourcesProvider;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.system.Os;
import android.system.OsConstants;
import android.util.SparseArray;
import android.util.TypedValue;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Prefs;
import com.quinnobc.materialone.core.Table;
import com.quinnobc.materialone.core.Version;
import com.quinnobc.materialone.draw.BatteryPill;
import com.quinnobc.materialone.draw.Check;
import com.quinnobc.materialone.draw.Loading;
import com.quinnobc.materialone.draw.EditMark;
import com.quinnobc.materialone.draw.HomeIcons;
import com.quinnobc.materialone.draw.LockGlyph;
import com.quinnobc.materialone.draw.NavMark;
import com.quinnobc.materialone.draw.PageDot;
import com.quinnobc.materialone.draw.PowerIcons;
import com.quinnobc.materialone.draw.StatusIcons;
import com.quinnobc.materialone.draw.StockTrack;
import com.quinnobc.materialone.draw.SwitchThumb;
import com.quinnobc.materialone.draw.SwitchTrack;
import com.quinnobc.materialone.draw.Wave;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** Swaps values through a resource table laid over the app, and artwork by handing back our own drawables. */
final class ResourceHooks {
    enum Theme { LIGHT, DARK, AUTO }

    static final class Art {
        final String section, name;
        final Theme theme;
        final int kind;

        Art(String section, String name, Theme theme, int kind) {
            this.section = section;
            this.name = name;
            this.theme = theme;
            this.kind = kind;
        }

        String entry() { return name.startsWith(SYSTEM) ? name.substring(SYSTEM.length()) : name; }

        String owner(String app) { return name.startsWith(SYSTEM) ? "android" : app; }
    }

    /** In front of the name of something that's Android's, not the app's. */
    private static final String SYSTEM = "android:";

    private static final int THUMB = 0, TRACK = 1, CHECK = 2, RADIO = 3, BAR = 4, BAR_LOOP = 5, SPIN = 6, SLIDER = 7, POWER = 8, PILL = 9, MASK = 10,
            STATUS_TWIN = 11, STATUS_GLYPH = 12, STATUS_ARROW = 13, BATTERY_MARK = 14, LOCK = 15, PAGE_DOT = 16, HOME_ICON = 17, EDIT = 18, NAV = 19, DISC = 20, RING = 21, NOTHING = 22;

    static List<Art> art() {
        List<Art> a = new ArrayList<>();
        String s = Prefs.SWITCHES;
        a.add(new Art(s, "sesl_switch_thumb_selector_light", Theme.LIGHT, THUMB));
        a.add(new Art(s, "sesl_switch_thumb_selector_light_for_theme", Theme.LIGHT, THUMB));
        a.add(new Art(s, "sesl_switch_thumb_selector_dark", Theme.DARK, THUMB));
        a.add(new Art(s, "sesl_switch_thumb_selector_dark_for_theme", Theme.DARK, THUMB));
        a.add(new Art(s, "sesl_switch_track_selector", Theme.LIGHT, TRACK));
        a.add(new Art(s, "sesl_switch_track_selector_dark", Theme.DARK, TRACK));
        s = Prefs.CHECKS;
        a.add(new Art(s, "sesl_btn_check", Theme.AUTO, CHECK));
        a.add(new Art(s, "sesl_list_choice_btn_check", Theme.AUTO, CHECK));
        a.add(new Art(s, "sesl_btn_radio", Theme.AUTO, RADIO));
        a.add(new Art(s, "sesl_list_choice_btn_radio", Theme.AUTO, RADIO));
        a.add(new Art(Prefs.SLIDERS, "sesl_scrubber_progress_horizontal", Theme.AUTO, SLIDER));
        s = Prefs.PROGRESS;
        a.add(new Art(s, "sesl_progress", Theme.AUTO, SPIN));
        a.add(new Art(s, "sesl_progress_horizontal", Theme.AUTO, BAR));
        for (String size : new String[]{"xsmall", "small", "medium", "large", "xlarge"}) {
            a.add(new Art(s, "sesl_progress_bar_indeterminate_" + size, Theme.AUTO, BAR_LOOP));
            a.add(new Art(s, "sesl_progress_bar_indeterminate_" + size + "_transition", Theme.AUTO, BAR_LOOP));
        }
        s = Prefs.POWER;
        for (String name : PowerIcons.names()) a.add(new Art(s, name, Theme.AUTO, POWER));
        a.add(new Art(s, "tw_ic_do_ripple_masking", Theme.DARK, MASK));
        a.add(new Art(s, "bg_raised_btn_dark", Theme.DARK, PILL));
        a.add(new Art(s, "bg_raised_btn_light", Theme.LIGHT, PILL));
        s = Prefs.STATUS;
        for (String name : StatusIcons.twins()) a.add(new Art(s, name, Theme.AUTO, STATUS_TWIN));
        for (String name : StatusIcons.glyphs()) a.add(new Art(s, name, Theme.AUTO, STATUS_GLYPH));
        for (String name : StatusIcons.arrows()) a.add(new Art(s, name, Theme.AUTO, STATUS_ARROW));
        for (String name : BATTERY_MARKS.keySet()) a.add(new Art(Prefs.BATTERY, name, Theme.AUTO, BATTERY_MARK));
        for (String name : LOCKS.keySet()) a.add(new Art(Prefs.LOCK, name, Theme.AUTO, LOCK));
        // The plus for adding a page and the news page keep their own signs.
        a.add(new Art(Prefs.HOME, "page_indi", Theme.AUTO, PAGE_DOT));
        a.add(new Art(Prefs.HOME, "page_indi_home", Theme.AUTO, PAGE_DOT));
        for (String name : HomeIcons.names()) a.add(new Art(Prefs.HOME, name, Theme.AUTO, HOME_ICON));
        for (String name : EDIT_MARKS) a.add(new Art(Prefs.HOME, name, Theme.AUTO, EDIT));
        for (String name : NavMark.names()) a.add(new Art(Prefs.NAV, name, Theme.AUTO, NAV));
        // What a notification's symbol sits on, and the shine One UI paints over it. Two of them are Android's.
        s = Prefs.NOTIFICATIONS;
        for (String name : new String[]{"squircle", SYSTEM + "notification_icon_squircle", SYSTEM + "notification_nongrayscale_small_icon_outline_squirecle"})
            a.add(new Art(s, name, Theme.AUTO, DISC));
        a.add(new Art(s, "squircle_tray_stroke", Theme.AUTO, RING));
        a.add(new Art(s, "squircle_tray_stroke_small", Theme.AUTO, RING));
        a.add(new Art(s, "embo", Theme.AUTO, NOTHING));
        return a;
    }

    private static final String[] EDIT_MARKS = {"ic_default_page_selected", "ic_default_page_not_selected", "ic_delete_page", "ic_minus_one_page_setting",
            "ripple_bg_page_action_button", "ic_plus_page"};

    private static EditMark editMark(Resources res, String name) {
        switch (name) {
            case "ripple_bg_page_action_button": return EditMark.button(res);
            case "ic_plus_page": return EditMark.plus(res);
            case "ic_default_page_selected": return EditMark.symbol(res, "home_filled");
            case "ic_default_page_not_selected": return EditMark.symbol(res, "home");
            case "ic_delete_page": return EditMark.symbol(res, "delete");
            default: return EditMark.symbol(res, "settings");
        }
    }

    private static final Map<String, LockGlyph.Kind> LOCKS = new LinkedHashMap<>();
    static {
        LOCKS.put("lock_ic_lock_mtrl_00", LockGlyph.Kind.CLOSED);
        LOCKS.put("lock_ic_lock_mtrl_15", LockGlyph.Kind.OPEN);
        LOCKS.put("lock_unlock", LockGlyph.Kind.OPENING);
    }

    private static final Map<String, BatteryPill.Sign> BATTERY_MARKS = new LinkedHashMap<>();
    static {
        BATTERY_MARKS.put("stat_sys_battery_charging", BatteryPill.Sign.CHARGING);
        BATTERY_MARKS.put("stat_sys_battery_charging_error", BatteryPill.Sign.FAULT);
        BATTERY_MARKS.put("stat_sys_battery_protection", BatteryPill.Sign.PROTECTED);
        BATTERY_MARKS.put("stat_sys_battery_warning", BatteryPill.Sign.WARNING);
        BATTERY_MARKS.put("stat_sys_power_saving_mode", BatteryPill.Sign.SAVING);
    }

    /** Status bar icons by id, for StatusBarHooks to check that they really got there. */
    private static final SparseArray<Art> status = new SparseArray<>();

    static Drawable statusIcon(Resources res, int id) {
        Art art = status.get(id);
        return art == null ? null : create(art, res);
    }

    /** Null leaves the app's own artwork in place. */
    static Drawable create(Art art, Resources res) {
        boolean night = art.theme == Theme.AUTO ? Palette.isNight(res) : art.theme == Theme.DARK;
        switch (art.kind) {
            case THUMB: return new SwitchThumb(res, night);
            case TRACK: return new SwitchTrack(res, night);
            case CHECK: return new Check(res, night, false);
            case RADIO: return new Check(res, night, true);
            case BAR: return Wave.determinate(res, night);
            case SLIDER: return new StockTrack();
            case BAR_LOOP: return new Wave(res, night, true);
            case POWER: return PowerIcons.button(res, art.name, night);
            case PILL: return PowerIcons.pill(res, night);
            case MASK: return PowerIcons.mask(res);
            case STATUS_TWIN: return StatusIcons.twin(res, art.name, ShadeHooks.SYSTEMUI);
            case STATUS_GLYPH: return art.name.contains("_ringer_") ? StatusIcons.ringer(res, art.name, ShadeHooks.SYSTEMUI) : StatusIcons.glyph(res, art.name);
            case STATUS_ARROW: return StatusIcons.nothing(res);
            case BATTERY_MARK: return batteryMark(res, art.name);
            case LOCK: return new LockGlyph(res, LOCKS.get(art.name));
            case PAGE_DOT: return new PageDot(res);
            case HOME_ICON: return HomeIcons.icon(res, art.name);
            case EDIT: return editMark(res, art.name);
            case NAV: return NavMark.of(res, art.name);
            case DISC: case RING: return disc(res, art.kind == RING);
            case NOTHING: return new ColorDrawable(0);
            default: return new Loading(res, night);
        }
    }

    /** White, for a filter to color. */
    private static Drawable disc(Resources res, boolean ring) {
        GradientDrawable disc = new GradientDrawable();
        disc.setShape(GradientDrawable.OVAL);
        disc.setColor(ring ? 0 : 0xFFFFFFFF);
        if (ring) disc.setStroke(Math.max(1, Math.round(res.getDisplayMetrics().density / 2)), 0xFFFFFFFF);
        return disc;
    }

    private static Drawable batteryMark(Resources res, String name) {
        BatteryPill pill = StatusBarHooks.pill;
        int size = Math.round(9 * res.getDisplayMetrics().density);
        return pill == null ? null : pill.mark(BATTERY_MARKS.get(name), size, size);
    }

    private ResourceHooks() {}

    static void install(Application app, Context context, XC_LoadPackage.LoadPackageParam lp, Set<String> on) throws Exception {
        Resources res = context.getResources();
        List<Overrides.Item> items = Overrides.build(res);
        List<Art> art = art();
        int[] ids = lookUp(res, lp, items, art);

        Table table = table(items, ids, on);
        if (table.size() > 0) {
            ResourcesLoader loader = new ResourcesLoader();
            byte[] first = table.build(lp.packageName);
            loader.addProvider(provider(first));
            attach(res, loader);
            stayAttached(app, lp.processName, loader, ids, on);
            if (on.contains(Prefs.GLASS) || on.contains(Prefs.SHADE) || on.contains(Prefs.HOME) || on.contains(Prefs.SETTINGS)) followPalette(app, res, lp.packageName, loader, ids, on, first);
            else app.registerComponentCallbacks(new ComponentCallbacks() {
                @Override public void onConfigurationChanged(Configuration config) { Entry.guard("palette change", () -> Palette.probe(app.getResources())); }

                @Override public void onLowMemory() {}
            });
        }
        int n = items.size();

        SparseArray<Art> byId = new SparseArray<>();
        for (Art a : art) {
            int id = ids[n++];
            // Other apps can have icons by these names that never see the status bar.
            if ((a.section.equals(Prefs.STATUS) || a.section.equals(Prefs.BATTERY) || a.section.equals(Prefs.LOCK)) && !ShadeHooks.SYSTEMUI.equals(lp.packageName)) continue;
            if (id == 0 || !on.contains(a.section)) continue;
            // In SystemUI these are Android's already, and they come in other colors.
            if (a.kind == NAV && a.name.startsWith("ic_sysbar_") && !HomeHooks.HOME.equals(lp.packageName)) continue;
            byId.put(id, a);
            if (a.section.equals(Prefs.STATUS) || a.section.equals(Prefs.BATTERY)) status.put(id, a);
        }
        if (byId.size() > 0) hookDrawables(lp.packageName, byId);
        Entry.log(lp.processName + ": " + table.size() + " values, " + byId.size() + " drawables"
                + (Palette.usesTones() ? ", palette steps" : ", palette roles"));
    }

    /**
     * Lays our table over an app's resources in a way that outlives theme changes.
     *
     * When any module uses resource hooks, LSPosed swaps an app's Resources for its own copy and leaves out the link
     * back to ResourcesManager. A table added to that copy never gets into Android's records: the next overlay
     * refresh rebuilds the app without it, and screens opened later never see it. So put the link back first.
     */
    static void attach(Resources res, ResourcesLoader loader) {
        if (attached(res, loader)) return;
        Object before = XposedHelpers.getObjectField(res, "mCallbacks");
        try {
            Object manager = XposedHelpers.callStaticMethod(XposedHelpers.findClass("android.app.ResourcesManager", null), "getInstance");
            XposedHelpers.setObjectField(res, "mCallbacks", XposedHelpers.getObjectField(manager, "mUpdateCallbacks"));
            res.addLoaders(loader);
        } catch (Throwable t) {
            // Not one of ResourcesManager's after all: go back to changing just this object.
            XposedHelpers.setObjectField(res, "mCallbacks", before);
            Entry.log("couldn't register with ResourcesManager (" + t + "), so a theme change may undo the colors");
            if (!attached(res, loader)) res.addLoaders(loader);
        }
    }

    static boolean attached(Resources res, ResourcesLoader loader) {
        return ((List<?>) XposedHelpers.callMethod(res, "getLoaders")).contains(loader);
    }

    /** Puts the table back wherever it went missing, and writes to the log whether the values really took. */
    private static void stayAttached(Application app, String process, ResourcesLoader loader, int[] ids, Set<String> on) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            private boolean checked;

            @Override public void onActivityPreCreated(Activity activity, Bundle state) {
                Entry.guard("screen " + activity.getClass().getSimpleName(), () -> {
                    boolean missing = !attached(activity.getResources(), loader);
                    if (missing) attach(activity.getResources(), loader);
                    if (checked && !missing) return;
                    checked = true;
                    report(process + " screen " + activity.getClass().getSimpleName() + (missing ? " (table was missing, put back)" : ""),
                            activity.getResources(), ids, on);
                });
            }

            @Override public void onActivityCreated(Activity a, Bundle state) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle state) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
        app.registerComponentCallbacks(new ComponentCallbacks() {
            @Override public void onConfigurationChanged(Configuration config) {
                Entry.guard("theme change", () -> {
                    if (attached(app.getResources(), loader)) return;
                    attach(app.getResources(), loader);
                    report(process + " after a theme change (table was missing, put back)", app.getResources(), ids, on);
                });
            }

            @Override public void onLowMemory() {}
        });
        // Samsung refreshes its overlays right after an app starts; look again once that has settled.
        new Handler(Looper.getMainLooper()).postDelayed(() -> Entry.guard("check", () -> {
            boolean missing = !attached(app.getResources(), loader);
            if (missing) attach(app.getResources(), loader);
            report(process + " after 10 s" + (missing ? " (table was missing, put back)" : ""), app.getResources(), ids, on);
        }), 10_000);
    }

    /** Only for the log, so it stays out of the way of whatever is being opened. */
    private static void report(String where, Resources res, int[] ids, Set<String> on) {
        Thread t = new Thread(() -> Entry.guard("check", () -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            // built again so the tints are compared with the palette as it is now
            String found = check(res, Overrides.build(res), ids, on);
            Link.values = found;
            Entry.log(where + ": " + found);
        }), "materialone-check");
        t.setDaemon(true);
        t.start();
    }

    /** Reads every value back. */
    static String check(Resources res, List<Overrides.Item> items, int[] ids, Set<String> on) {
        boolean night = Palette.isNight(res);
        TypedValue value = new TypedValue();
        StringBuilder lost = new StringBuilder();
        int total = 0, bad = 0, n = 0;
        for (Overrides.Item item : items) {
            int id = ids[n++];
            if (id == 0 || !on.contains(item.section)) continue;
            total++;
            try {
                res.getValue(id, value, false);
            } catch (Resources.NotFoundException e) {
                // Some names only exist for dark mode until our table is in place.
                value.data = 0;
            }
            if (value.data == (night && item.hasNight ? item.nightData : item.data)) continue;
            if (++bad <= 6) lost.append(bad == 1 ? "; not ours: " : ", ").append(item.name).append('=').append(Integer.toHexString(value.data));
        }
        return (total - bad) + " of " + total + " values in place" + lost;
    }

    static Table table(List<Overrides.Item> items, int[] ids, Set<String> on) {
        Table table = new Table();
        int n = 0;
        for (Overrides.Item item : items) {
            int id = ids[n++];
            if (id == 0 || !on.contains(item.section)) continue;
            table.put(id, item.valueType, item.data);
            if (item.hasNight) table.putNight(id, item.valueType, item.nightData);
        }
        return table;
    }

    /** A new wallpaper reaches apps as a configuration change; swap in a table with the new veil colours. */
    private static void followPalette(Application app, Resources res, String packageName, ResourcesLoader loader, int[] ids, Set<String> on, byte[] first) {
        app.registerComponentCallbacks(new ComponentCallbacks() {
            private byte[] current = first;
            // The app has no resources of its own yet.
            private int print = Palette.print(res);

            // Also called for every fold, rotation and switch to dark mode, where the table stays as it is.
            @Override public void onConfigurationChanged(Configuration config) {
                Entry.guard("palette change", () -> {
                    Palette.probe(app.getResources());
                    int now = Palette.print(app.getResources());
                    if (now == print) return;
                    print = now;
                    byte[] next = table(Overrides.build(app.getResources()), ids, on).build(packageName);
                    if (Arrays.equals(next, current)) return;
                    loader.setProviders(Collections.singletonList(provider(next)));
                    current = next;
                });
            }

            @Override public void onLowMemory() {}
        });
    }

    static ResourcesProvider provider(byte[] table) throws Exception {
        FileDescriptor fd = Os.memfd_create("materialone", 0);
        try {
            int written = 0;
            while (written < table.length) written += Os.write(fd, table, written, table.length - written);
            Os.lseek(fd, 0, OsConstants.SEEK_SET);
            try (ParcelFileDescriptor pfd = ParcelFileDescriptor.dup(fd)) {
                return ResourcesProvider.loadFromTable(pfd, null);
            }
        } finally {
            Os.close(fd);
        }
    }

    private static void hookDrawables(String packageName, SparseArray<Art> byId) {
        Class<?> impl = XposedHelpers.findClass("android.content.res.ResourcesImpl", null);
        XposedBridge.hookAllMethods(impl, "loadDrawable", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args.length < 3 || !(param.args[2] instanceof Integer)) return;
                Art art = byId.get((Integer) param.args[2]);
                if (art == null || !(param.args[0] instanceof Resources)) return;
                Resources res = (Resources) param.args[0];
                // SystemUI and the launcher also load other apps' icons, whose ids can collide with ours.
                try {
                    if (art.owner(packageName).equals(res.getResourcePackageName((Integer) param.args[2]))
                            && art.entry().equals(res.getResourceEntryName((Integer) param.args[2]))) {
                        Drawable ours = create(art, res);
                        if (ours != null) param.setResult(ours);
                    }
                } catch (Resources.NotFoundException ignored) {
                    // Not our app's resource after all.
                }
            }
        });
    }

    /** Resource ids by name. Slow enough to be worth remembering until the app or the module updates. */
    private static int[] lookUp(Resources res, XC_LoadPackage.LoadPackageParam lp, List<Overrides.Item> items, List<Art> art) {
        int count = items.size() + art.size();
        long stamp = new File(lp.appInfo.sourceDir).lastModified() * 31 + new File(lp.appInfo.sourceDir).length() + Version.CODE * 1_000_003L;
        File cache = new File(lp.appInfo.deviceProtectedDataDir, "materialone_ids_" + lp.processName.replaceAll("[^A-Za-z0-9.]", "_"));
        int[] ids = new int[count];
        if (cache.exists()) {
            try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(new FileInputStream(cache)))) {
                if (in.readLong() == stamp && in.readInt() == count) {
                    for (int i = 0; i < count; i++) ids[i] = in.readInt();
                    return ids;
                }
            } catch (java.io.IOException ignored) {
                // Rebuilt below.
            }
        }
        int n = 0;
        for (Overrides.Item i : items) ids[n++] = res.getIdentifier(i.name, i.type, lp.packageName);
        for (Art a : art) ids[n++] = res.getIdentifier(a.entry(), "drawable", a.owner(lp.packageName));
        try (DataOutputStream out = new DataOutputStream(new java.io.BufferedOutputStream(new FileOutputStream(cache)))) {
            out.writeLong(stamp);
            out.writeInt(count);
            for (int id : ids) out.writeInt(id);
        } catch (java.io.IOException ignored) {
            // Only costs us the lookup next time.
        }
        return ids;
    }
}

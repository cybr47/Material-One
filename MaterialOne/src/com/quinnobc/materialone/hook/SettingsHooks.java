package com.quinnobc.materialone.hook;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.AsyncTask;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.draw.Seams;
import com.quinnobc.materialone.draw.TopIcon;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** The Settings app: separate rows in every list, and the main page's icons and second lines. Colors and sizes are in Overrides. */
final class SettingsHooks {
    static final String SETTINGS = "com.android.settings";
    private static final String PREFS = "androidx.preference.", WIDGETS = "com.samsung.android.settings.widget.";

    /** Cards on the main page with a layout of their own. */
    private static final Set<String> CARDS = new HashSet<>(Arrays.asList("top_level_samsung_account", "top_level_buds_unite", "top_level_knox_policy_notice"));

    private static final Seams seams = new Seams();
    private static final Map<View, Integer> pages = new WeakHashMap<>();
    private static final Map<Object, Object[]> icons = new WeakHashMap<>();

    private static Class<?> holder;
    private static Method holderOf;
    private static Field below, above, painted, heading;
    private static Constructor<?> corner;
    private static Field cornerColor;
    private static boolean listed, topped, quiet;

    private SettingsHooks() {}

    static void hook(ClassLoader loader) {
        Entry.guard("settings window", SettingsHooks::window);
        Entry.guard("settings rows", () -> rows(loader));
        Entry.guard("settings main page", () -> mainPage(loader));
        Entry.guard("settings second lines", () -> secondLines(loader));
    }

    /** Rows are see-through: what looks like a card is the window behind them, whose picture is Android's and not Settings'. */
    private static void window() {
        XposedBridge.hookAllMethods(XposedHelpers.findClass("android.content.res.ResourcesImpl", null), "loadDrawable", new XC_MethodHook() {
            private int light, dark, tries;

            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args.length < 3 || !(param.args[2] instanceof Integer) || !(param.args[0] instanceof Resources)) return;
                int id = (Integer) param.args[2];
                Resources res = (Resources) param.args[0];
                if (light == 0 && tries < 20) {
                    light = res.getIdentifier("tw_screen_background_light", "drawable", "android");
                    dark = res.getIdentifier("tw_screen_background_dark", "drawable", "android");
                    if (light == 0 && ++tries == 20) Entry.log("settings window: no background by that name");
                }
                if (id != 0 && (id == light || id == dark)) param.setResult(new ColorDrawable(Overrides.row(res, id == dark)));
            }
        });
    }

    // ---- lists

    private static void rows(ClassLoader loader) throws Exception {
        holder = XposedHelpers.findClass(PREFS + "PreferenceViewHolder", loader);
        Class<?> list = XposedHelpers.findClass("androidx.recyclerview.widget.RecyclerView", loader);
        holderOf = list.getMethod("getChildViewHolder", View.class);
        below = XposedHelpers.findField(holder, "mDividerAllowedBelow");
        above = XposedHelpers.findField(holder, "mDividerAllowedAbove");
        painted = XposedHelpers.findField(holder, "mDrawBackground");
        heading = XposedHelpers.findField(holder, "mSubheaderRound");
        Class<?> rounded = XposedHelpers.findClass("androidx.appcompat.util.SeslRoundedCorner", loader);
        corner = rounded.getConstructor(Context.class, int.class);
        cornerColor = XposedHelpers.findField(rounded, "mTopLeftRoundColor");

        // The list's own line. One UI rounds its cards in the same pass, so only the line is taken out of it.
        Class<?> own = XposedHelpers.findClass(PREFS + "PreferenceFragmentCompat$DividerDecoration", loader);
        XposedBridge.hookAllMethods(own, "seslOnDispatchDraw", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Drawable line = (Drawable) XposedHelpers.getObjectField(param.thisObject, "mDivider");
                if (line == null || line instanceof ColorDrawable && line.getAlpha() == 0) return;
                Object fragment = XposedHelpers.getObjectField(param.thisObject, "this$0");
                // Without cards there's nothing to pull apart.
                if (fragment == null || !XposedHelpers.getBooleanField(fragment, "mIsRoundedCorner")) return;
                param.setObjectExtra("line", line);
                XposedHelpers.setObjectField(param.thisObject, "mDivider", null);
            }

            @Override protected void afterHookedMethod(MethodHookParam param) {
                Object line = param.getObjectExtra("line");
                if (line == null) return;
                XposedHelpers.setObjectField(param.thisObject, "mDivider", line);
                paint((Canvas) param.args[0], (ViewGroup) param.args[1]);
            }
        });
        // Notes under a card share their color with headings, and shouldn't shout like one.
        Class<?> note = XposedHelpers.findClassIfExists(PREFS + "SeslPreferenceCaption", loader);
        if (note != null) XposedBridge.hookAllMethods(note, "onBindViewHolder", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (param.args.length != 1 || param.hasThrowable()) return;
                Entry.guard("settings note", () -> {
                    // The row is the text itself, and has traded its id for the setting's by now.
                    View row = (View) XposedHelpers.getObjectField(param.args[0], "itemView");
                    TextView text = row instanceof TextView ? (TextView) row : row.findViewById(android.R.id.title);
                    if (text == null) return;
                    Resources res = text.getResources();
                    text.setTextColor(Palette.color(res, Role.ON_SURFACE_VARIANT, Palette.isNight(res)));
                });
            }
        });
        // Lines that Settings draws itself, on the main page and in lists with icons.
        for (String name : new String[]{"SecDividerItemDecorator", "SecCustomDividerItemDecorator"}) {
            Class<?> c = XposedHelpers.findClassIfExists(WIDGETS + name, loader);
            if (c == null) continue;
            XposedBridge.hookAllMethods(c, "seslOnDispatchDraw", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (paint((Canvas) param.args[0], (ViewGroup) param.args[1])) param.setResult(null);
                }
            });
        }
    }

    /** A gap wherever One UI would have drawn a line. False leaves the line in place. */
    private static boolean paint(Canvas canvas, ViewGroup list) {
        try {
            int page = page(list), rows = 0;
            float dp = list.getResources().getDisplayMetrics().density;
            Object row = null;
            View view = null;
            for (int i = 0; i < list.getChildCount(); i++) {
                View nextView = list.getChildAt(i);
                Object next = holderOf.invoke(list, nextView);
                if (!holder.isInstance(next)) next = null;
                if (row != null && next != null && below.getBoolean(row) && above.getBoolean(next) && !space(row) && !space(next)) {
                    int y = Math.round(view.getY()) + view.getHeight();
                    seams.draw(canvas, Math.max(view.getLeft(), nextView.getLeft()), Math.min(view.getRight(), nextView.getRight()), y, dp, page);
                    rows++;
                }
                row = next;
                view = nextView;
            }
            if (rows > 0 && !listed) {
                listed = true;
                Entry.log("settings list on screen: " + rows + " gaps, page color #" + Integer.toHexString(page));
            }
            return true;
        } catch (Throwable t) {
            if (!quiet) {
                quiet = true;
                Entry.log("settings rows failed: " + t);
            }
            return false;
        }
    }

    /** Headings and the space between cards, which One UI draws as rows too. */
    private static boolean space(Object row) throws IllegalAccessException {
        return painted.getBoolean(row) && heading.getBoolean(row);
    }

    /** Whatever One UI rounds this list's cards with. */
    private static int page(View list) throws Exception {
        Integer color = pages.get(list);
        if (color == null) {
            color = cornerColor.getInt(corner.newInstance(list.getContext(), 0));
            pages.put(list, color);
        }
        return color;
    }

    // ---- main page

    private static void mainPage(ClassLoader loader) {
        XC_MethodHook bind = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (param.args.length != 1 || !holder.isInstance(param.args[0]) || param.hasThrowable()) return;
                Entry.guard("settings icon", () -> dress(param.thisObject, (View) XposedHelpers.getObjectField(param.args[0], "itemView")));
            }
        };
        int found = 0;
        for (String name : new String[]{"HomepagePreference", "RestrictedHomepagePreference"}) {
            Class<?> c = XposedHelpers.findClassIfExists("com.android.settings.widget." + name, loader);
            if (c != null) found += XposedBridge.hookAllMethods(c, "onBindViewHolder", bind).size();
        }
        if (found == 0) Entry.log("settings main page: no rows to dress");
    }

    static void dress(Object pref, View row) {
        String key = (String) XposedHelpers.callMethod(pref, "getKey");
        if (CARDS.contains(key)) return;
        Resources res = row.getResources();
        ImageView image = row.findViewById(android.R.id.icon);
        Drawable stock = (Drawable) XposedHelpers.callMethod(pref, "getIcon");
        if (image != null && stock != null) {
            boolean night = Palette.isNight(res);
            Object[] kept = icons.get(pref);
            if (kept == null || kept[0] != stock || (Boolean) kept[1] != night) {
                kept = new Object[]{stock, night, TopIcon.of(res, key, stock)};
                icons.put(pref, kept);
                if (kept[2] == null) Entry.log("settings icon left as it is: " + key);
            }
            if (kept[2] != null) image.setImageDrawable((Drawable) kept[2]);
        }
        row.setMinimumHeight(Math.round(72 * res.getDisplayMetrics().density));
        TextView summary = row.findViewById(android.R.id.summary);
        // One UI fills in a no-break space where it has nothing to say.
        if (summary != null && summary.getText().chars().allMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c))) summary.setVisibility(View.GONE);
        if (!topped) {
            topped = true;
            Entry.log("settings main page on screen, first row " + key);
        }
    }

    /** One UI still knows what goes under each title, and has a switch in its code that hides it. */
    private static void secondLines(ClassLoader loader) {
        Class<?> layout = XposedHelpers.findClass("com.android.settings.widget.HomepagePreferenceLayoutHelper", loader);
        XposedBridge.hookAllConstructors(layout, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("settings second line", () -> XposedHelpers.setBooleanField(param.thisObject, "mHideSummary", false));
            }
        });
        Class<?> controller = XposedHelpers.findClass("com.samsung.android.settings.homepage.TopLevelPreferenceController", loader);
        XposedBridge.hookAllMethods(controller, "refreshSummary", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Object pref = param.args[0], self = param.thisObject;
                if (pref == null) return;
                Entry.guard("settings second line", () -> {
                    // One UI marks the few that are slow to work out.
                    if ((Boolean) XposedHelpers.callMethod(self, "getSummaryOnBackground")) {
                        AsyncTask.THREAD_POOL_EXECUTOR.execute(() -> {
                            CharSequence text = line(self);
                            if (text != null) new Handler(Looper.getMainLooper()).post(() -> Entry.guard("settings second line", () -> say(pref, text)));
                        });
                    } else {
                        CharSequence text = line(self);
                        if (text != null) say(pref, text);
                    }
                });
            }
        });
        // Rows that other apps put on the main page.
        Class<?> tiles = XposedHelpers.findClass("com.android.settings.dashboard.DashboardFeatureProviderImpl", loader);
        Class<?> top = XposedHelpers.findClass("com.android.settings.homepage.TopLevelSettings", loader);
        XposedBridge.hookAllMethods(tiles, "bindPreferenceToTileAndGetObservers", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (param.args.length < 5 || !top.isInstance(param.args[1]) || param.args[3] == null || param.args[4] == null) return;
                Entry.guard("settings tile", () -> {
                    if (!TextUtils.isEmpty((CharSequence) XposedHelpers.callMethod(param.args[3], "getSummary"))) return;
                    Object context = XposedHelpers.getObjectField(param.thisObject, "mContext");
                    CharSequence text = (CharSequence) XposedHelpers.callMethod(param.args[4], "getSummary", new Class<?>[]{Context.class}, context);
                    if (text != null) say(param.args[3], text);
                });
            }
        });
    }

    private static CharSequence line(Object controller) {
        try {
            return (CharSequence) XposedHelpers.callMethod(controller, "getSummary");
        } catch (Throwable t) {
            Entry.log("no second line from " + controller.getClass().getSimpleName() + ": " + t);
            return null;
        }
    }

    private static void say(Object pref, CharSequence text) {
        XposedHelpers.callMethod(pref, "setSummary", new Class<?>[]{CharSequence.class}, text);
    }
}

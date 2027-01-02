package com.quinnobc.materialone.hook;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import com.quinnobc.materialone.core.IconSize;
import com.quinnobc.materialone.draw.BatteryPill;
import com.quinnobc.materialone.draw.StatusIcons;
import com.quinnobc.materialone.ui.Fonts;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Pixel's status bar, wherever One UI shows it: home, lock screen and the top of the shade.
 *
 * The icons themselves are swapped in ResourceHooks. This puts mobile signal before Wi-Fi and paints Google's battery
 * with Google's own digits, which One UI's SystemUI has but doesn't use. One UI still decides what the battery says.
 */
final class StatusBarHooks {
    private static final String GOOGLE = "com.android.systemui.statusbar.pipeline.battery.shared.ui.BatteryGlyph$";
    private static final String STATE = "com.android.systemui.battery.BatteryLayoutState";
    private static final String VIEW = "com.android.systemui.battery.view.SamsungBatteryComposeViewKt";

    /** Set once the battery is ours to paint; until then its marks stay One UI's. */
    static volatile BatteryPill pill;
    private static boolean loggedOrder, loggedBattery;

    private StatusBarHooks() {}

    static void hook(ClassLoader loader, boolean icons, boolean battery) {
        if (icons) Entry.guard("status bar order", () -> order(loader));
        if (battery) Entry.guard("status bar battery", () -> battery(loader));
        else Entry.log("status bar battery: left to One UI");
        if (icons) Entry.guard("status bar icons", () -> icons(loader));
        if (icons) Entry.guard("status icon shadows", () -> shadows(loader));
        if (icons) Entry.guard("status bar margins", () -> margins(loader));
        if (icons) Entry.guard("lock screen carrier", () -> carrier(loader));
    }

    /** Google's way from the edge to the clock and the battery, on a screen as wide as a phone. One UI's follows the corners of the screen. */
    private static final float SIDE = 16;

    private static void margins(ClassLoader loader) {
        Class<?> maths = XposedHelpers.findClass("com.android.systemui.statusbar.phone.IndicatorGardenAlgorithm", loader);
        Field given = XposedHelpers.findField(maths, "inputProperties"), width = XposedHelpers.findField(given.getType(), "statusBarWidth"), density = XposedHelpers.findField(given.getType(), "density");
        Calls.hook(maths, "getDefaultSidePadding", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("status bar margins", () -> {
                    Object in = given.get(param.thisObject);
                    float dp = density.getFloat(in);
                    int stock = (Integer) param.getResult(), side = Math.round(SIDE * dp);
                    if (width.getInt(in) >= 600 * dp || stock >= side) return;
                    param.setResult(side);
                    if (loggedSide) return;
                    loggedSide = true;
                    Entry.log("status bar margins " + side + "px, One UI's " + stock);
                });
            }
        });
        for (String kind : new String[]{"NoCutout", "CenterCutout", "SidelingCenterCutout"}) {
            Class<?> each = XposedHelpers.findClassIfExists(maths.getName() + kind, loader);
            if (each != null) for (String name : new String[]{"calculateLeftPadding", "calculateRightPadding"}) ShadeHooks.unInline(each, name);
        }
    }

    private static boolean loggedSide;

    /** The carrier's name on the lock screen, as bold as the clock is elsewhere. One UI asks for a thin one of its own each time the font changes. */
    private static void carrier(ClassLoader loader) {
        Class<?> bar = XposedHelpers.findClass("com.android.systemui.statusbar.phone.KeyguardStatusBarView", loader);
        Field label = XposedHelpers.findField(bar, "mCarrierLabel");
        XC_MethodHook bold = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("lock screen carrier", () -> {
                    TextView text = (TextView) label.get(param.thisObject);
                    if (text != null) text.setTypeface(Fonts.face(600));
                });
            }
        };
        Calls.hook(bar, "onFinishInflate", bold);
        Calls.hook(bar, "onOverlayChanged", bold);
    }

    /** A Pixel has mobile signal, then Wi-Fi, then the battery. */
    private static void order(ClassLoader loader) {
        Class<?> list = XposedHelpers.findClass("com.android.systemui.statusbar.phone.ui.StatusBarIconList", loader);
        XposedBridge.hookAllConstructors(list, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args.length != 1 || !(param.args[0] instanceof String[])) return;
                String[] slots = pixelOrder((String[]) param.args[0]);
                param.args[0] = slots;
                if (loggedOrder) return;
                loggedOrder = true;
                Entry.log("status bar slots: " + String.join(" ", slots));
            }
        });
    }

    static String[] pixelOrder(String[] slots) {
        List<String> list = new ArrayList<>(Arrays.asList(slots));
        int wifi = list.indexOf("wifi"), mobile = list.indexOf("mobile");
        if (wifi < 0 || mobile < wifi) return slots;
        list.remove(wifi);
        list.add(mobile, "wifi");
        return list.toArray(new String[0]);
    }

    /**
     * The last stop before an icon goes on screen. On a real phone the VPN key came through unchanged while the icons
     * around it were swapped, so anything on the list that isn't ours by now is replaced here. The log lists each slot once.
     */
    private static void icons(ClassLoader loader) {
        Class<?> owner = XposedHelpers.findClass("com.android.systemui.statusbar.StatusBarIconView", loader);
        Field slot = XposedHelpers.findField(owner, "mSlot"), notification = XposedHelpers.findField(owner, "mNotification");
        Calls.hook(owner, "getIcon", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("status bar icon", () -> {
                    ImageView view = (ImageView) param.thisObject;
                    if (notification.get(view) != null || param.args[0] == null) return;
                    Icon icon = (Icon) XposedHelpers.getObjectField(param.args[0], "icon");
                    if (icon == null || icon.getType() != Icon.TYPE_RESOURCE) return;
                    Object found = param.getResult();
                    boolean ours = StatusIcons.ours(found), system = ShadeHooks.SYSTEMUI.equals(icon.getResPackage());
                    Drawable swap = ours || !system ? null : ResourceHooks.statusIcon(view.getResources(), icon.getResId());
                    if (swap != null) param.setResult(swap);
                    // One UI asks again and again. Each icon of each slot is looked at once for the log.
                    if (logged.size() >= 60 || !met.add(java.util.Objects.hash(slot.get(view), icon.getResPackage(), icon.getResId(), ours))) return;
                    String line = slot.get(view) + ": " + name(view.getContext(), icon) + (ours ? "" : swap != null ? ", swapped late, was " + (found == null ? "nothing" : found.getClass().getName()) : ", left alone");
                    if (logged.add(line)) tell(line);
                });
            }
        });
    }

    /** At the top of the shade One UI puts a blurred copy of each icon under it. On thin shapes that looks out of focus. */
    private static void shadows(ClassLoader loader) {
        Class<?> owner = XposedHelpers.findClass("com.android.systemui.statusbar.phone.DoubleShadowStatusBarIconDrawable", loader);
        Field icon = XposedHelpers.findField(owner, "mIconDrawable"), only = XposedHelpers.findField(owner, "drawShadowOnly");
        XposedHelpers.findAndHookMethod(owner, "draw", Canvas.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("status icon shadows", () -> {
                    Drawable inner = (Drawable) icon.get(param.thisObject);
                    if (!StatusIcons.ours(inner)) return;
                    if (!only.getBoolean(param.thisObject)) {
                        if (((Drawable) param.thisObject).getCallback() instanceof View) StatusIcons.loosen((View) ((Drawable) param.thisObject).getCallback());
                        inner.draw((Canvas) param.args[0]);
                    }
                    param.setResult(null);
                });
            }
        });
    }

    private static final Set<String> logged = new HashSet<>();
    private static final Set<Integer> met = new HashSet<>();
    private static StringBuilder lines;

    /** They come in bunches, which go in the log as one entry. */
    private static void tell(String line) {
        if (lines != null) {
            lines.append("; ").append(line);
            return;
        }
        lines = new StringBuilder(line);
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            Entry.log("status bar icons: " + lines);
            lines = null;
        }, 2000);
    }

    private static String name(Context context, Icon icon) {
        try {
            Resources res = ShadeHooks.SYSTEMUI.equals(icon.getResPackage()) ? context.getResources() : context.getPackageManager().getResourcesForApplication(icon.getResPackage());
            return icon.getResPackage() + "/" + res.getResourceEntryName(icon.getResId());
        } catch (Exception e) {
            return icon.getResPackage() + "/" + Integer.toHexString(icon.getResId());
        }
    }

    private static void battery(ClassLoader loader) throws Exception {
        BatteryPill google = glyphs(loader);
        Class<?> state = XposedHelpers.findClass(STATE, loader);
        Class<?> image = XposedHelpers.findClass("androidx.compose.ui.graphics.ImageBitmap", loader);
        List<Class<?>> painters = PanelHooks.lambdas(loader, VIEW, "Function1", state, image, android.graphics.Paint.class);
        if (painters.size() != 1) throw new IllegalStateException(painters.size() + " battery painters");
        Class<?> painter = painters.get(0);
        Object unit = XposedHelpers.getStaticObjectField(XposedHelpers.findClass("kotlin.Unit", loader), "INSTANCE");
        Field total = field(state, "totalWidthPx"), tall = field(state, "totalHeightPx"), pilled = field(state, "shouldShowBackground"),
                marked = field(state, "shouldShowIcon"), warning = field(state, "shouldShowWarningText"), level = field(state, "displayLevel"),
                full = field(state, "isFull"), frame = field(state, "frameColor"), rtl = field(state, "isRtl");

        XposedBridge.hookAllConstructors(state, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                Object s = param.thisObject;
                // Without the pill there's only a number, which is a choice made in Samsung's settings.
                if (!pilled.getBoolean(s)) return;
                total.setInt(s, BatteryPill.width(size(tall.getInt(s)), marked.getBoolean(s) && !warning.getBoolean(s)));
            }
        });
        // One UI holds on to a state until the battery has something new to say. A size set in the app shouldn't have to wait for that.
        Entry.guard("status bar battery size", () -> {
            Class<?> policy = XposedHelpers.findClass("com.android.systemui.battery.SamsungBatteryMeasurePolicy", loader);
            Field held = field(policy, "state");
            java.lang.reflect.Method make = Calls.find(XposedHelpers.findClass("androidx.compose.runtime.SnapshotStateKt", loader), "mutableStateOf$default", Object.class);
            Calls.hook(policy, "measure-3p2s80s", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("status bar battery size", () -> {
                        // Reading it here is what makes Compose measure again once it changes.
                        if (resized == null) resized = make.invoke(null, 0);
                        XposedHelpers.callMethod(resized, "getValue");
                        Object s = held.get(param.thisObject);
                        if (pilled.getBoolean(s)) total.setInt(s, BatteryPill.width(size(tall.getInt(s)), marked.getBoolean(s) && !warning.getBoolean(s)));
                    });
                }
            });
        });
        Entry.guard("status bar battery place", () -> XposedBridge.hookAllMethods(XposedHelpers.findClass("com.android.systemui.battery.SamsungBatteryViewBinder", loader), "bind", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("status bar battery place", () -> {
                    homes.add((View) param.args[0]);
                    loosen();
                });
            }
        }));
        Calls.hook(painter, "invoke", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                Object s = PanelHooks.field(param.thisObject, state);
                if (!pilled.getBoolean(s)) return;
                BatteryPill.Sign sign = warning.getBoolean(s) || !marked.getBoolean(s) ? BatteryPill.Sign.NONE : BatteryPill.read(bitmap(PanelHooks.field(param.thisObject, image)));
                // White at 60% on a dark bar, black at 40% on a light one.
                boolean white = (frame.getInt(s) & 0xFF) > 0x7F;
                Canvas canvas = canvas(param.args[0]);
                float size = size(tall.getInt(s)), up = IconSize.lift(IconSize.BATTERY, density());
                int save = canvas.save();
                // On whole pixels, or its long straight edges get blurry.
                canvas.translate(0, Math.round((tall.getInt(s) - size) / 2 - up));
                google.draw(canvas, size, level.getInt(s), full.getBoolean(s), white, rtl.getBoolean(s), sign);
                canvas.restoreToCount(save);
                param.setResult(unit);
                if (loggedBattery) return;
                loggedBattery = true;
                Entry.log("status bar battery painted, " + total.getInt(s) + "x" + tall.getInt(s) + "px, " + sign);
            }
        });
        pill = google;
    }

    /** Something for Compose to notice: a number that goes up whenever the sizes change. */
    private static Object resized;
    private static int times;

    private static float size(int tall) { return Math.round(IconSize.fit(IconSize.BATTERY, tall, density())); }

    private static float density() { return Resources.getSystem().getDisplayMetrics().density; }

    /** The views batteries are in. */
    private static final Set<View> homes = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /** They cut off whatever sticks out, which a battery does once it's bigger or moved. */
    private static void loosen() {
        if (size(100) == 100 && IconSize.lift(IconSize.BATTERY, 1) == 0) return;
        for (View home : homes) StatusIcons.loosen(home);
    }

    /** New sizes from the app. */
    static void resize() {
        StatusIcons.resize();
        loosen();
        if (resized != null) XposedHelpers.callMethod(resized, "setValue", ++times);
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    static Canvas canvas(Object drawScope) {
        Object compose = XposedHelpers.callMethod(XposedHelpers.callMethod(drawScope, "getDrawContext"), "getCanvas");
        return (Canvas) XposedHelpers.getObjectField(compose, "internalCanvas");
    }

    private static Bitmap bitmap(Object image) { return image == null ? null : (Bitmap) XposedHelpers.getObjectField(image, "bitmap"); }

    private static BatteryPill glyphs(ClassLoader loader) {
        String[] names = {"Zero", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine"};
        BatteryPill.Glyph[] digits = new BatteryPill.Glyph[names.length];
        for (int i = 0; i < names.length; i++) digits[i] = glyph(loader, names[i]);
        return new BatteryPill(digits, glyph(loader, "Bolt"), glyph(loader, "Plus"), glyph(loader, "Defend"));
    }

    private static BatteryPill.Glyph glyph(ClassLoader loader, String name) {
        Object g = XposedHelpers.getStaticObjectField(XposedHelpers.findClass(GOOGLE + name, loader), "INSTANCE");
        Path path = (Path) XposedHelpers.getObjectField(XposedHelpers.callMethod(g, "getPath"), "internalPath");
        return new BatteryPill.Glyph(path, (Float) XposedHelpers.callMethod(g, "getWidth"), (Float) XposedHelpers.callMethod(g, "getHeight"));
    }
}

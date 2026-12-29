package com.quinnobc.materialone.hook;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.widget.ImageView;

import com.quinnobc.materialone.draw.BatteryPill;
import com.quinnobc.materialone.draw.StatusIcons;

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
                total.setInt(s, BatteryPill.width(tall.getInt(s), marked.getBoolean(s) && !warning.getBoolean(s)));
            }
        });
        Calls.hook(painter, "invoke", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                Object s = PanelHooks.field(param.thisObject, state);
                if (!pilled.getBoolean(s)) return;
                BatteryPill.Sign sign = warning.getBoolean(s) || !marked.getBoolean(s) ? BatteryPill.Sign.NONE : BatteryPill.read(bitmap(PanelHooks.field(param.thisObject, image)));
                // White at 60% on a dark bar, black at 40% on a light one.
                boolean white = (frame.getInt(s) & 0xFF) > 0x7F;
                google.draw(canvas(param.args[0]), tall.getInt(s), level.getInt(s), full.getBoolean(s), white, rtl.getBoolean(s), sign);
                param.setResult(unit);
                if (loggedBattery) return;
                loggedBattery = true;
                Entry.log("status bar battery painted, " + total.getInt(s) + "x" + tall.getInt(s) + "px, " + sign);
            }
        });
        pill = google;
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

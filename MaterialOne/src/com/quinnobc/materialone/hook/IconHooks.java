package com.quinnobc.materialone.hook;

import android.content.pm.LauncherActivityInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Process;

import com.quinnobc.materialone.draw.RoundIcon;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Round app icons in every app the module runs in, and in One UI Home themed ones while One UI's own
 * setting for that is on (see {@link ThemedHooks}).
 *
 * Most icons are drawn through Android's own icon mask, which becomes a circle here. The rest arrive as finished
 * pictures: old icons One UI put on a plate, icon packs, and Theme Park themes. All of those come out of the same few
 * "ForIconTray" methods, so they're rounded on the way out.
 */
final class IconHooks {
    /** Added to One UI Home's note of which icon theme its saved icons were made with. */
    static final String MARK = "|materialone-round-2";

    private static final Path circle = RoundIcon.mask();
    private static final Set<String> told = new HashSet<>();
    /** Whether the icon this thread just asked for belongs to a work profile. */
    private static final ThreadLocal<Boolean> badged = new ThreadLocal<>();
    private static volatile Boolean maskWorks;

    private IconHooks() {}

    /** Whether this app gets round icons, and whether it's the one that follows One UI's icon palette. */
    private static boolean rounds, home;

    static void hook(ClassLoader loader, String packageName, boolean round) {
        rounds = round;
        home = HomeHooks.HOME.equals(packageName);
        if (round) Entry.guard("icon mask", IconHooks::mask);
        Entry.guard("icon pictures", IconHooks::pictures);
        if (home) Entry.guard("saved icons", () -> saved(loader));
    }

    private static void mask() throws Exception {
        Class<?> icon = AdaptiveIconDrawable.class;
        Field shared = XposedHelpers.findField(icon, "sMask"), whole = XposedHelpers.findField(icon, "mMask"), scaled = XposedHelpers.findField(icon, "mMaskScaleOnly");
        // Every new icon reads One UI's shape again and puts it in a static field.
        XposedBridge.hookAllConstructors(icon, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) throws Throwable { shared.set(null, circle); }
        });
        XC_MethodHook size = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("icon size", () -> {
                    Rect b = (Rect) param.args[0];
                    // TV banners are wide and have a mask of their own.
                    if (b == null || b.isEmpty() || Math.abs(b.width() - b.height()) > 2) return;
                    Matrix m = new Matrix();
                    m.setScale(b.width() / RoundIcon.GRID, b.height() / RoundIcon.GRID);
                    Path own = (Path) scaled.get(param.thisObject), placed = (Path) whole.get(param.thisObject);
                    if (own != null) circle.transform(m, own);
                    m.postTranslate(b.left, b.top);
                    if (placed != null) circle.transform(m, placed);
                });
            }
        };
        // Icons load on several threads, so each one also gets its circle directly.
        if (XposedBridge.hookAllMethods(icon, "updateMaskBoundsInternal", size).isEmpty()) Entry.log("icon masks have no step for their size here");
        ShadeHooks.unInline(icon, "onBoundsChange");
        ShadeHooks.unInline(icon, "updateLayerBounds");
    }

    private static void pictures() {
        XC_MethodHook round = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Object icon = param.getResult();
                if (!(icon instanceof Drawable)) return;
                if (home && ThemedHooks.on()) {
                    Drawable themed = ThemedHooks.of(param, (Drawable) icon);
                    if (themed != null) {
                        // It has its badge already, and the mask makes it round.
                        badged.set(true);
                        param.setResult(themed);
                        return;
                    }
                }
                if (!rounds) return;
                Entry.guard("icon picture", () -> {
                    // A work profile's badge sits on the corner a circle would cut off.
                    boolean work = param.thisObject instanceof LauncherActivityInfo && !Process.myUserHandle().equals(((LauncherActivityInfo) param.thisObject).getUser());
                    badged.set(work);
                    if (work) return;
                    boolean masked = icon instanceof AdaptiveIconDrawable;
                    Drawable out = masked && !maskWorks() ? RoundIcon.flat((Drawable) icon) : RoundIcon.of((Drawable) icon);
                    tell((Drawable) icon, out != icon ? "rounded" : masked ? "round mask" : "left as it is");
                    if (out != icon) param.setResult(out);
                });
            }
        };
        int found = 0;
        for (String owner : new String[]{"android.app.ApplicationPackageManager", "android.content.pm.LauncherActivityInfo"}) {
            for (Method m : XposedHelpers.findClass(owner, null).getDeclaredMethods()) {
                if (!m.getName().startsWith("semGet") || !m.getName().endsWith("ForIconTray") || !Drawable.class.isAssignableFrom(m.getReturnType())) continue;
                XposedBridge.hookMethod(m, round);
                found++;
            }
        }
        Entry.log("app icons: " + found + " ways in" + (home ? ", themed whenever One UI's own setting is on" : ""));
    }

    /** Draws one icon to see whether the mask really is round here, instead of trusting that it is. */
    private static boolean maskWorks() {
        if (maskWorks == null) {
            AdaptiveIconDrawable probe = new AdaptiveIconDrawable(new ColorDrawable(0xFF000000), null);
            Bitmap b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
            probe.setBounds(0, 0, 64, 64);
            probe.draw(new Canvas(b));
            maskWorks = b.getPixel(8, 8) >>> 24 < 0x40 && b.getPixel(32, 32) >>> 24 > 0xC0;
            if (!maskWorks) Entry.log("Android's icon mask didn't take, so every icon gets cut instead");
        }
        return maskWorks;
    }

    /** Each kind once per restart, for the log. */
    private static void tell(Drawable icon, String what) { tell(icon.getClass().getSimpleName(), what); }

    static void tell(String kind, String what) {
        synchronized (told) {
            if (!told.add(kind + what.split(",")[0])) return;
        }
        Entry.log("app icon: " + kind + " " + what);
    }

    /**
     * One UI Home saves every icon along with the icon theme it was made for, and redraws the ones whose theme is out of
     * date. The mark makes it redraw them all once now, and once more if this is ever switched off.
     */
    private static void saved(ClassLoader loader) throws Exception {
        // Icons that come out of One UI Home's own storage, or go into it, whether or not it thinks they're up to date.
        Class<?> row = XposedHelpers.findClass("com.honeyspace.sdk.database.entity.IconData", loader);
        if (rounds) XposedBridge.hookAllConstructors(row, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args.length < 5 || !(param.args[1] instanceof Integer) || !(param.args[4] instanceof Bitmap)) return;
                Entry.guard("saved icon", () -> {
                    if ((Integer) param.args[1] != Process.myUserHandle().hashCode()) return;
                    Bitmap round = RoundIcon.of((Bitmap) param.args[4]);
                    if (round == param.args[4]) return;
                    param.args[4] = round;
                    tell("saved icon", "rounded, first was " + param.args[0]);
                });
            }
        });
        // One UI Home's IconCache. Its name is scrambled, so make sure it still is what it was in this version.
        Class<?> cache = XposedHelpers.findClassIfExists("e6.d0", loader);
        Method theme = null;
        boolean tagged = false;
        for (Method m : cache == null ? new Method[0] : cache.getDeclaredMethods()) {
            if (m.getParameterCount() != 0 || m.getReturnType() != String.class) continue;
            if (m.getName().equals("t")) theme = m;
            tagged |= m.getName().equals("getTAG");
        }
        if (theme == null || !tagged) {
            Entry.log("One UI Home's saved icons weren't found, so an icon turns round when its app updates or the icon theme changes");
            return;
        }
        XposedBridge.hookMethod(theme, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                String name = (String) param.getResult();
                if (name == null || !name.contains("|true|") || name.contains(MARK)) return;
                boolean themed = ThemedHooks.on();
                // With neither, the icons are One UI's or an icon pack's, and so is the note. Without the mark, any that were ours get redrawn.
                if (!rounds && !themed) return;
                param.setResult(name + MARK + (rounds ? "" : "-plain") + (themed ? ThemedHooks.mark() : ""));
            }
        });
        ThemedHooks.watch(cache);
        ShadeHooks.unInline(cache, "G");
        ShadeHooks.unInline(cache, "x");
        ShadeHooks.unInline(cache, "a");
        ShadeHooks.unInline(cache, "i");
        if (!rounds) return;
        // The last step for every icon it loads, wherever the picture came from.
        XposedBridge.hookAllMethods(cache, "m", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args.length != 1 || !(param.args[0] instanceof Bitmap)) return;
                Entry.guard("finished icon", () -> {
                    if (Boolean.TRUE.equals(badged.get())) return;
                    Bitmap round = RoundIcon.of((Bitmap) param.args[0]);
                    if (round == param.args[0]) return;
                    param.args[0] = round;
                    tell("finished icon", "rounded");
                });
                badged.remove();
            }
        });
    }
}

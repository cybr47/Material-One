package com.quinnobc.materialone.hook;

import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.view.View;
import android.view.ViewGroup;

import com.quinnobc.materialone.draw.BigSlider;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * The icon on one of the quick panel's volume bars. One UI keeps it at the start of the bar, where the handle needs to be when it's nearly
 * silent. So it sits there only while the filled part has room for it. Below that it's on the empty part, just past the handle, in the
 * colour that can be read there.
 *
 * The bar is Compose and the icon an ordinary view on top of it. What ties them together is that both are made from the same states.
 */
final class VolumeIcon {
    private static final String QP = "com.android.systemui.samsung.quicksetting.ui.";
    private static final String BAR = QP + "tiles.IconProgressBarKt", ICON = "com.android.systemui.volume.view.icon.QPVolumeIcon";
    private static final String[] MAKERS = {QP + "tiles.VolumeBarKt", QP + "tiles.VolumeBarWithTileKt", QP + "details.soundcraft.SoundCraftBarKt"};
    /** One UI's own distance from the start of the bar, in dp: a lying one and a standing one. */
    private static final float SIDE = 12, FOOT = 6;

    private static final Map<Object, VolumeIcon> BY_STATE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Object, VolumeIcon> BY_LEVEL = Collections.synchronizedMap(new WeakHashMap<>());
    /** Set while a bar is being composed. */
    private static VolumeIcon composing;
    private static boolean logged;

    private WeakReference<View> view = new WeakReference<>(null);
    private float width, height, filled, dp;
    private boolean vertical, rtl;
    private int empty;

    /** What it was last told to look like. No tint means One UI's own colour. */
    private float shift;
    private int tint;

    private VolumeIcon() {}

    /** {@code level} is the function a bar gets its level from. */
    static VolumeIcon of(Object level) { return BY_LEVEL.get(level); }

    static void hook(ClassLoader loader, PanelHooks.Compose compose, String bars) {
        Class<?> icon = XposedHelpers.findClass(ICON, loader), content = XposedHelpers.findClass("kotlin.jvm.functions.Function4", loader);
        Class<?> state = XposedHelpers.findClass("androidx.compose.runtime.MutableState", loader);
        List<Class<?>> made = PanelHooks.lambdas(loader, BAR, "Function3", content), makers = new ArrayList<>();
        for (String owner : MAKERS) makers.addAll(PanelHooks.lambdas(loader, owner, "Function1", state));
        if (made.isEmpty() || makers.isEmpty()) throw new NoClassDefFoundError("volume bar");

        for (Class<?> body : made) Calls.hook(body, "invoke", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("quick panel volume icon", () -> {
                    // Only volume bars bring their own icon. The brightness bar's is an animation.
                    Object own = PanelHooks.field(param.thisObject, content);
                    composing = own == null ? null : shared(inner(own, content), compose, true);
                });
            }

            @Override protected void afterHookedMethod(MethodHookParam param) { composing = null; }
        });
        Calls.hook(XposedHelpers.findClass(bars, loader), "BidirectionalBar-Ld4roP0", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (composing != null) BY_LEVEL.put(param.args[1], composing);
            }
        });
        // One of these makes the icon and another keeps it up to date.
        for (Class<?> maker : makers) Calls.hook(maker, "invoke", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Object seen = icon.isInstance(param.getResult()) ? param.getResult() : param.args[0];
                if (!icon.isInstance(seen)) return;
                Entry.guardOnce("quick panel volume icon", () -> {
                    VolumeIcon bar = shared(param.thisObject, compose, false);
                    if (bar != null) bar.attach((ViewGroup) seen);
                });
            }
        });
    }

    /** Compose puts a composable function in a wrapper, which takes the same arguments but holds none of the states. */
    private static Object inner(Object function, Class<?> type) throws IllegalAccessException {
        for (Field f : PanelHooks.fields(function.getClass())) {
            Object held = f.getType() == Object.class ? f.get(function) : null;
            if (type.isInstance(held)) return held;
        }
        return function;
    }

    /** The bar that goes with the states this function holds. */
    private static VolumeIcon shared(Object function, PanelHooks.Compose compose, boolean make) throws IllegalAccessException {
        List<Object> states = new ArrayList<>();
        for (Field f : PanelHooks.fields(function.getClass())) {
            Object held = compose.state.isAssignableFrom(f.getType()) ? f.get(function) : null;
            if (held != null) states.add(held);
        }
        VolumeIcon found = null;
        for (Object held : states) if (found == null) found = BY_STATE.get(held);
        if (found == null && make) found = new VolumeIcon();
        if (found != null) for (Object held : states) BY_STATE.put(held, found);
        return found;
    }

    private void attach(ViewGroup now) {
        if (view.get() == now) return;
        view = new WeakReference<>(now);
        shift = 0;
        tint = 0;
        // It has no size yet, and gets a new picture whenever the sound goes somewhere else.
        now.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { if (r - l != or - ol || b - t != ob - ot) settle(); });
        now.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
            @Override public void onChildViewAdded(View parent, View child) { if (view.get() == parent) color(child, tint); }
            @Override public void onChildViewRemoved(View parent, View child) {}
        });
        settle();
    }

    /** Called as the bar is drawn. */
    void level(float width, float height, float fraction, boolean vertical, boolean rtl, int empty, float dp) {
        float length = vertical ? height : width, thickness = vertical ? width : height;
        this.width = width;
        this.height = height;
        this.vertical = vertical;
        this.rtl = rtl;
        this.empty = empty;
        this.dp = dp;
        // A square has no empty part, only a paler one.
        filled = BigSlider.square(length, thickness) ? length : BigSlider.filled(length, thickness, fraction, dp, true);
        settle();
    }

    private void settle() {
        View icon = view.get();
        if (icon == null || dp == 0) return;
        float size = vertical ? icon.getHeight() : icon.getWidth(), start = (vertical ? FOOT : SIDE) * dp, length = vertical ? height : width;
        if (size == 0) return;
        boolean inside = filled >= start + size;
        float next = inside ? 0 : Math.max(0, Math.min(filled + BigSlider.BETWEEN * dp, length - size) - start);
        int ink = inside ? 0 : empty;
        if (next == shift && ink == tint) return;
        boolean recolor = ink != tint;
        shift = next;
        tint = ink;
        // Not while the bar is still drawing.
        icon.post(() -> {
            icon.setTranslationX(vertical ? 0 : rtl ? -shift : shift);
            icon.setTranslationY(vertical ? -shift : 0);
            if (recolor) for (int i = 0; i < ((ViewGroup) icon).getChildCount(); i++) color(((ViewGroup) icon).getChildAt(i), tint);
        });
        if (logged) return;
        logged = true;
        Entry.log("quick panel volume icon follows the handle");
    }

    /** One UI keeps colouring the pictures inside, also to warn about loud music, so this goes over the top. */
    private static void color(View picture, int ink) {
        Paint paint = ink == 0 ? null : new Paint();
        if (paint != null) paint.setColorFilter(new PorterDuffColorFilter(ink, PorterDuff.Mode.SRC_IN));
        picture.setLayerType(paint == null ? View.LAYER_TYPE_NONE : View.LAYER_TYPE_HARDWARE, paint);
    }
}

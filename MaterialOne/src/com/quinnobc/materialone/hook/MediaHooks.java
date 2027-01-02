package com.quinnobc.materialone.hook;

import android.app.Application;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewParent;
import android.widget.ImageView;

import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.core.Tone;
import com.quinnobc.materialone.draw.PlayShape;
import com.quinnobc.materialone.draw.Squiggle;
import com.quinnobc.materialone.draw.Tinted;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Pixel's media player: Google's wavy progress bar and one filled play button.
 *
 * Both use a pale tone of the colour One UI has already picked from the album art. The bar is an ordinary view,
 * shared by every media player in SystemUI. The buttons exist twice: in Compose for quick settings, and as
 * ordinary views for the player above notifications and on the lock screen.
 */
final class MediaHooks {
    private static final String MEDIA = "com.android.systemui.media.";
    private static final String QS = "com.android.systemui.samsung.quicksetting.";
    private static final String BUTTONS = QS + "ui.media.components.OneUI90MediaActionButtonsKt";
    private static final String COLOR = "materialone_art";
    /** PlaybackState.ACTION_PLAY: what the button will do, so it's paused now. */
    private static final long PLAY = 4;

    /** Set while a button is being composed. Everything here is on the main thread. */
    private static Object[] play;
    private static boolean skip, ready;
    private static long fill, ink;
    private static Object shape;
    private static boolean loggedBar, loggedButton, loggedOlder;
    /** View tags. They only have to look like an app's resource ids and not clash with one. */
    private static final int PARTNER = 0x7d0b0001, SHAPE = 0x7d0b0002;

    private MediaHooks() {}

    static void hook(ClassLoader loader) {
        Entry.guard("media progress bar", () -> bar(loader));
        Entry.guard("older media buttons", () -> olderButtons(loader));
        Entry.guard("media buttons", () -> buttons(loader, new PanelHooks.Compose(loader), new PanelHooks.Fade(loader)));
    }

    /** A colour bright enough to read on dark artwork. Grey art gives a near-white. */
    static int accent(Resources res, Integer art) {
        return art == null ? Palette.color(res, Role.PRIMARY, true) : Tone.of(art, 84, 36);
    }

    static int onAccent(Resources res, Integer art) {
        return art == null ? Palette.color(res, Role.ON_PRIMARY, true) : Tone.of(art, 18, 30);
    }

    private static void bar(ClassLoader loader) {
        Class<?> drawable = XposedHelpers.findClass(MEDIA + "colorfulwave.WaveSeekbarProgressDrawable", loader);
        Class<?> mode = XposedHelpers.findClass(MEDIA + "colorfulwave.config.SeekbarMode", loader);
        for (String field : new String[]{"view", "seekbarMode", "stickToBottom", "stickToBottomPaddingPx"}) XposedHelpers.findField(drawable, field);
        for (String field : new String[]{"WAVE_WITH_TIME", "BAR_WITH_TIME"}) XposedHelpers.findField(mode, field);
        Calls.hook(XposedHelpers.findClass(MEDIA + "colorfulwave.WaveSeekbar", loader), "setThemeByColor", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("media color", () -> {
                    XposedHelpers.setAdditionalInstanceField(XposedHelpers.getObjectField(param.thisObject, "customProgressDrawable"), COLOR, param.args[0]);
                    Object button = ((View) param.thisObject).getTag(PARTNER);
                    if (button instanceof View) ((View) button).invalidate();
                });
            }
        });
        XposedHelpers.findAndHookMethod(drawable, "draw", Canvas.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guard("media progress bar", () -> {
                    drawBar((Drawable) param.thisObject, (Canvas) param.args[0], mode);
                    param.setResult(null);
                });
            }
        });
    }

    private static void drawBar(Drawable bar, Canvas canvas, Class<?> modes) {
        View view = (View) XposedHelpers.getObjectField(bar, "view");
        Resources res = view.getResources();
        float dp = res.getDisplayMetrics().density, width = bar.getBounds().width();
        // One UI keeps the line a fixed distance above the bottom of the touch area.
        float cy = XposedHelpers.getBooleanField(bar, "stickToBottom") ? view.getHeight() - XposedHelpers.getFloatField(bar, "stickToBottomPaddingPx") : view.getHeight() / 2f;
        Object mode = XposedHelpers.getObjectField(bar, "seekbarMode");
        boolean movable = mode == XposedHelpers.getStaticObjectField(modes, "WAVE_WITH_TIME"), known = movable || mode == XposedHelpers.getStaticObjectField(modes, "BAR_WITH_TIME");
        int active = accent(res, (Integer) XposedHelpers.getAdditionalInstanceField(bar, COLOR)), rest = Palette.alpha(active, 0.32f);
        if (known) {
            // One UI's own fade between a moving and a still wave.
            float motion = movable ? XposedHelpers.getFloatField(XposedHelpers.callMethod(bar, "getTrackRenderer"), "motionActivity") : 0;
            Squiggle.draw(canvas, cy, width, bar.getLevel() / 10000f, motion, SystemClock.uptimeMillis(), active, rest, movable, Math.min(cy, view.getHeight() - cy), dp);
        } else {
            Squiggle.plain(canvas, cy, width, rest, dp);
        }
        if (!loggedBar) Entry.log("media progress bar on screen");
        loggedBar = true;
    }

    private static void buttons(ClassLoader loader, PanelHooks.Compose compose, PanelHooks.Fade fade) throws ReflectiveOperationException {
        Class<?> owner = XposedHelpers.findClass(BUTTONS, loader);
        Class<?> model = XposedHelpers.findClass(QS + "ui.media.QSMediaSeekBarViewModel", loader);
        Class<?> composer = XposedHelpers.findClass("androidx.compose.runtime.Composer", loader);
        Class<?> flow = XposedHelpers.findClass("kotlinx.coroutines.flow.StateFlow", loader);
        Class<?> outline = XposedHelpers.findClass("androidx.compose.ui.graphics.Shape", loader);
        Class<?> filter = XposedHelpers.findClass("androidx.compose.ui.graphics.ColorFilter", loader);
        Class<?> companion = XposedHelpers.findClass("androidx.compose.ui.graphics.ColorFilter$Companion", loader);
        XposedHelpers.findField(model, "primaryColorFlow");
        XposedHelpers.findField(XposedHelpers.findClass(MEDIA + "controls.shared.model.MediaAction", loader), "playBackStateAction");
        Method collect = Calls.find(XposedHelpers.findClass("androidx.lifecycle.compose.FlowExtKt", loader), "collectAsStateWithLifecycle", flow, composer, int.class);
        Method tint = Calls.find(companion, "tint-xETnrds$default", companion, long.class);
        Method constant = Calls.find(XposedHelpers.findClass("kotlinx.coroutines.flow.StateFlowKt", loader), "MutableStateFlow", Object.class);
        XposedHelpers.findField(filter, "Companion");

        // (background, action, modifier, modifier, alignment, size, editing, on click, index, animation, offset, composer, ...)
        String playName = Calls.coded(owner, "OneUI90SemanticActionPlayPauseButton"), skipName = Calls.coded(owner, "OneUI90SemanticActionButton");
        Calls.hook(owner, playName, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                play = param.args;
                ready = false;
                // One UI leaves the circle out when the player is one row tall.
                param.args[0] = true;
            }
            @Override protected void afterHookedMethod(MethodHookParam param) { play = null; ready = false; }
        });
        Calls.hook(owner, skipName, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) { skip = true; }
            @Override protected void afterHookedMethod(MethodHookParam param) { skip = false; }
        });
        // The calls we change are small, so they may have been copied into these two.
        ShadeHooks.unInline(owner, playName);
        ShadeHooks.unInline(owner, skipName);

        // The button always makes this call exactly once, before it draws. That makes it a safe place for animations.
        Object[] none = new Object[1];
        Method effect = Calls.find(XposedHelpers.findClass("androidx.compose.runtime.EffectsKt", loader), "LaunchedEffect",
                Object.class, Object.class, XposedHelpers.findClass("kotlin.jvm.functions.Function2", loader), composer);
        XposedBridge.hookMethod(effect, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (play == null || ready) return;
                ready = true;
                Entry.guard("media play button", () -> {
                    if (none[0] == null) none[0] = constant.invoke(null, (Object) null);
                    Object source = PanelHooks.field(play[7], model);
                    Object art = compose.read(collect.invoke(null, source == null ? none[0] : XposedHelpers.getObjectField(source, "primaryColorFlow"), param.args[3], 0));
                    Integer color = art instanceof Integer ? (Integer) art : null;
                    Resources res = PanelHooks.resources();
                    boolean paused = XposedHelpers.getLongField(play[1], "playBackStateAction") == PLAY;
                    fill = fade.to(PanelHooks.Compose.pack(accent(res, color)), param.args[3]);
                    shape = compose.shape(fade.to(paused ? 0f : 1f, param.args[3]));
                    ink = PanelHooks.Compose.pack(onAccent(res, color));
                });
            }
        });
        Calls.hook(XposedHelpers.findClass("androidx.compose.foundation.BackgroundKt", loader), "background-bw27NRU", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (skip) {
                    param.args[1] = 0L;
                } else if (play != null && ready && shape != null) {
                    param.args[1] = fill;
                    param.args[2] = shape;
                    if (!loggedButton) Entry.log("media play button on screen");
                    loggedButton = true;
                }
            }
        });
        Calls.hook(XposedHelpers.findClass(QS + "SecQSPanelComposeUtilKt", loader), "qsRecoilEffect-cd68TDI", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (play == null || !ready || shape == null) return;
                for (int i = 0; i < param.args.length; i++) if (outline.isInstance(param.args[i])) param.args[i] = shape;
            }
        });
        // The icon is a Lottie animation, which would ignore the colour it's given below.
        Class<?> lottie = XposedHelpers.findClass(QS + "ui.media.components.LottieNoAutoStartWrapper", loader);
        Map<Object, WeakReference<Drawable>> tinted = new WeakHashMap<>();
        Calls.hook(XposedHelpers.findClass("com.android.compose.ui.graphics.painter.DrawablePainterKt", loader), "rememberDrawablePainter", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (play == null || !lottie.isInstance(param.args[0])) return;
                // The same wrapper every time, or Compose would take it for a new icon.
                WeakReference<Drawable> known = tinted.get(param.args[0]);
                Drawable wrapper = known == null ? null : known.get();
                if (wrapper == null) tinted.put(param.args[0], new WeakReference<>(wrapper = new Tinted((Drawable) param.args[0])));
                param.args[0] = wrapper;
            }
        });
        // (painter, description, modifier, alignment, scale, alpha, colour filter, composer, changed, default)
        for (Method image : XposedHelpers.findClass("androidx.compose.foundation.ImageKt", loader).getDeclaredMethods()) {
            if (!image.getName().equals("Image") || image.getParameterCount() != 10 || image.getParameterTypes()[6] != filter) continue;
            XposedBridge.hookMethod(image, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (play == null || !ready || shape == null) return;
                    Entry.guard("media play icon", () -> {
                        param.args[6] = tint.invoke(null, XposedHelpers.getStaticObjectField(filter, "Companion"), ink);
                        // One UI promises Compose this never changes. It does now.
                        param.args[8] = (Integer) param.args[8] & ~(7 << 19);
                    });
                }
            });
            return;
        }
        throw new NoSuchMethodError("media play icon");
    }

    /** (button's id, button, circle, gravity, type, width, ...) */
    private static void olderButtons(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> lottie = XposedHelpers.findClass("com.airbnb.lottie.LottieDrawable", loader), path = XposedHelpers.findClass("com.airbnb.lottie.model.KeyPath", loader);
        Class<?> value = XposedHelpers.findClass("com.airbnb.lottie.value.LottieValueCallback", loader), property = XposedHelpers.findClass("com.airbnb.lottie.LottieProperty", loader);
        Class<?> owner = XposedHelpers.findClass(MEDIA + "SecMediaActionsDelegate", loader);
        Method recolor = Calls.find(lottie, "addValueCallback", path, Object.class, value);
        Constructor<?> everywhere = path.getConstructor(String[].class), constant = value.getConstructor(Object.class);
        XposedHelpers.findField(property, "COLOR_FILTER");
        XposedHelpers.findField(owner, "ACTION_IDS");
        Calls.hook(owner, "updateActionButtonLayout", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guard("older media buttons", () -> {
                    boolean circle = (Boolean) param.args[2], main = (Integer) param.args[0] == ((int[]) XposedHelpers.getObjectField(param.thisObject, "ACTION_IDS"))[2];
                    param.args[2] = false;
                    param.setObjectExtra("play", circle && main);
                });
            }

            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (!Boolean.TRUE.equals(param.getObjectExtra("play"))) return;
                Entry.guard("older media play button", () -> {
                    ImageView button = (ImageView) param.args[1];
                    Object known = button.getTag(SHAPE);
                    if (known == null) button.setTag(SHAPE, known = new Disc(button, (icon, ink) -> {
                        ColorFilter filter = new PorterDuffColorFilter(ink, PorterDuff.Mode.SRC_ATOP);
                        if (!lottie.isInstance(icon)) icon.setColorFilter(filter);
                        else recolor.invoke(icon, everywhere.newInstance((Object) new String[]{"**"}), XposedHelpers.getStaticObjectField(property, "COLOR_FILTER"), constant.newInstance(filter));
                    }));
                    button.setBackground((Drawable) known);
                });
            }
        });
    }

    private interface Recolor { void set(Drawable icon, int ink) throws ReflectiveOperationException; }

    /**
     * The older player swaps its icon from several places, so nothing is pushed here: each time it's drawn, this
     * looks at the button to see what's showing and brings the icon's colour up to date.
     */
    private static final class Disc extends PlayShape {
        private final ImageView button;
        private final Recolor recolor;
        private View bar;
        private Drawable icon;
        private int ink;

        Disc(ImageView button, Recolor recolor) { this.button = button; this.recolor = recolor; }

        /** The progress bar next to it knows the artwork's colour. */
        private Integer art() {
            if (bar == null) {
                int id = button.getResources().getIdentifier("sec_media_progress_bar", "id", ShadeHooks.SYSTEMUI);
                for (ViewParent up = button.getParent(); id != 0 && bar == null && up instanceof View; up = up.getParent()) bar = ((View) up).findViewById(id);
                if (bar != null) bar.setTag(PARTNER, button);
            }
            Object paint = bar == null ? null : XposedHelpers.getObjectField(bar, "customProgressDrawable");
            return paint == null ? null : (Integer) XposedHelpers.getAdditionalInstanceField(paint, COLOR);
        }

        @Override protected boolean playing() { return Long.valueOf(2).equals(button.getTag()); }

        @Override protected int fill() {
            int[] fill = {0};
            Entry.guard("older media play button", () -> {
                Integer art = art();
                fill[0] = accent(button.getResources(), art);
                Drawable now = button.getDrawable();
                int dark = onAccent(button.getResources(), art);
                if (now == null || now == icon && dark == ink) return;
                recolor.set(now, dark);
                icon = now;
                ink = dark;
            });
            if (!loggedOlder) Entry.log("older media play button on screen");
            loggedOlder = true;
            return fill[0];
        }
    }
}

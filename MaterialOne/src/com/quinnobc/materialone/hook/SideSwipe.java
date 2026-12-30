package com.quinnobc.materialone.hook;

import android.graphics.Matrix;
import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * Swiping sideways between notifications and quick settings, for One UI's setting where they're two panels.
 *
 * One UI lets the one fade out while the other fades in, so for a while both are half there, on top of each other. When they're one panel,
 * and you pull from the notifications to all tiles, it's different: the old part goes along with your finger and is gone before the new one
 * comes in, from the side it's pulled from. Now it's the same sideways.
 *
 * Only how far along everything is comes from One UI: your finger, the throw at the end, and what happens there are its own.
 */
final class SideSwipe {
    private static final String ANIMATOR = "com.android.systemui.qs.animator.", SHADE = "com.android.systemui.shade.";
    /** Both travel this far: the old one away with the finger, the new one from the other side to its place. */
    static final float WAY_DP = 96;
    /** The old one is gone at the first number and the new one starts to show at the second. A hair of overlap, so it's never empty. */
    static final float GONE = 0.5f, COMES = 0.36f, THERE = 0.85f;

    private static final Matrix shift = new Matrix();
    private static View tiles;
    private static boolean sideways, told;
    /** Whether One UI moved the panels itself. ShadeSwitch and the like do it in its place, and then this has to stay out of it. */
    private static boolean stock, toldOther;

    private SideSwipe() {}

    static void hook(ClassLoader loader) throws NoSuchMethodException {
        Class<?> between = XposedHelpers.findClass(ANIMATOR + "PanelTransitionAnimator", loader), part = XposedHelpers.findClass(ANIMATOR + "QSAnimView", loader);
        Class<?> helper = XposedHelpers.findClass(SHADE + "SecPanelSplitHelper", loader);
        Field state = XposedHelpers.findField(between, "panelTransitionState"), later = XposedHelpers.findField(between, "secPanelSplitHelper$delegate"), mode = XposedHelpers.findField(between, "secQsUiDisplayModeInteractor");
        Field root = XposedHelpers.findField(helper, "composeRoot"), adapter = XposedHelpers.findField(between, "composeAdapter");
        Field[] notifications = {XposedHelpers.findField(between, "shadeRootView"), XposedHelpers.findField(between, "clockDateContainer"), XposedHelpers.findField(between, "buttonContainer")};
        Method nothing = Calls.find(between, "isThereNoView"), popover = Calls.find(mode.getType(), "isPopOverEnabled"), alpha = Calls.find(part, "setAlpha", float.class), across = Calls.find(part, "setTranslationX", float.class);
        Method value = Calls.find(later.getType(), "getValue");

        // (how far, how much too far, which way, 0 when it's going to quick settings)
        Calls.hook(between, "slide", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                stock = false;
                Entry.guardOnce("side swipe", () -> {
                    String to = param.args[2] == null ? "" : ((Enum<?>) param.args[2]).name();
                    // 2 is on the way from one to the other. A pop-up panel doesn't slide.
                    sideways = state.getInt(param.thisObject) == 2 && (Float) param.args[1] == 0 && (to.equals("LEFT") || to.equals("RIGHT"))
                            && !(Boolean) nothing.invoke(param.thisObject) && !(Boolean) popover.invoke(mode.get(param.thisObject));
                });
            }

            @Override protected void afterHookedMethod(MethodHookParam param) {
                boolean now = sideways;
                sideways = false;
                Entry.guardOnce("side swipe", () -> {
                    if (!now) {
                        rest();
                        return;
                    }
                    float far = (Float) param.args[0];
                    if (!stock) {
                        rest();
                        if (toldOther || far < 0.2f || far > 0.8f) return;
                        toldOther = true;
                        Entry.log("swiping sideways: left to another module");
                        return;
                    }
                    int side = ((Enum<?>) param.args[2]).name().equals("LEFT") ? -1 : 1;
                    boolean toTiles = (Integer) param.args[3] == 0;
                    View found = (View) root.get(value.invoke(later.get(param.thisObject)));
                    if (tiles != found) rest();
                    tiles = found;
                    if (tiles == null) return;
                    float all = WAY_DP * tiles.getResources().getDisplayMetrics().density;
                    for (Field each : notifications) {
                        Object view = each.get(param.thisObject);
                        if (view == null) continue;
                        alpha.invoke(view, toTiles ? leaving(far) : coming(far));
                        across.invoke(view, side * all * (toTiles ? away(far) : -ahead(far)));
                    }
                    tiles.setTransitionAlpha(toTiles ? coming(far) : leaving(far));
                    shift.setTranslate(side * all * (toTiles ? -ahead(far) : away(far)), 0);
                    tiles.setAnimationMatrix(shift);
                    if (told) return;
                    told = true;
                    Entry.log("swiping sideways to " + (toTiles ? "quick settings" : "notifications") + ": one after the other");
                });
            }
        });
        // Tiles that move and fade by themselves would do it twice.
        Calls.hook(adapter.getType(), "setSlideFraction", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (!sideways) return;
                // One UI passes on how far it is. Only at the very end that's 0, and there the panels are where they belong anyway.
                stock |= (Float) param.args[0] != 0;
                param.args[0] = 0f;
            }
        });
        ShadeHooks.unInline(between, "slide");
        // Closed or turned around halfway.
        Calls.hook(between, "clearAnimationState", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("side swipe", () -> { if (state.getInt(param.thisObject) != 2) rest(); });
            }
        });
    }

    private static void rest() {
        if (tiles == null) return;
        tiles.setAnimationMatrix(null);
        tiles.setTransitionAlpha(1);
        tiles = null;
    }

    private static float part(float x, float from, float to) { return Math.max(0, Math.min(1, (x - from) / (to - from))); }

    static float leaving(float far) { return 1 - part(far, 0, GONE); }

    static float coming(float far) { return part(far, COMES, THERE); }

    /** Along with the finger, at an even pace. */
    static float away(float far) { return part(far, 0, GONE); }

    /** What's left of the way, slower towards the end. */
    static float ahead(float far) {
        float left = 1 - part(far, COMES, 1);
        return left * left;
    }
}

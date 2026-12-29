package com.quinnobc.materialone.hook;

import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * How SystemUI moves: the shade comes down with your finger instead of appearing in place, what's behind it goes out of focus
 * as you pull, and the lock screen lights up from the bottom of the screen instead of from the middle.
 *
 * One UI fades the shade in from top to bottom, and that stays. Everything in it now also slides together, by the same
 * amount, so nothing overlaps on the way. It's only drawn somewhere else: sizes, places and touches are One UI's.
 *
 * One UI fades its blur in at nearly full strength, like a sheet of frosted glass with the sharp icons still showing through.
 * Here there's no fading, only more and more blur. And its notifications jump out from three quarters of their size when the
 * shade is almost open already; now they come down with the rest.
 */
final class ShadeMotion {
    private static final String ANIMATOR = "com.android.systemui.qs.animator.", BAR = "com.android.systemui.statusbar.", BLUR = "com.android.systemui.blur.";
    /** How far above its place everything starts. */
    static final float SHIFT_DP = 80;
    /** The blur is all there this early on, and still so weak that nobody sees it arrive. */
    static final float THERE = 0.2f;
    /** While the shade opens from here to there, the notifications come in. The tiles have started by then. */
    private static final float FROM = 0.1f, TO = 0.5f;

    /** Clock, tiles, brightness and what else One UI fades by itself. */
    private static final List<WeakReference<View>> parts = new ArrayList<>();
    private static WeakReference<View> list = new WeakReference<>(null);
    private static final Matrix shift = new Matrix();
    /** Between closed and open, and whether the notifications take part this time. */
    private static boolean moving, withList;
    private static boolean told, toldLight, toldBlur, toldCards;

    private ShadeMotion() {}

    static void hook(ClassLoader loader, boolean sideways) {
        Entry.guard("shade movement", () -> {
            Class<?> open = XposedHelpers.findClass(ANIMATOR + "LegacyQsOpenAnimator", loader);
            Class<?> view = XposedHelpers.findClass(ANIMATOR + "QSAnimView", loader), kinds = XposedHelpers.findClass(ANIMATOR + "QSAnimViewProvider$ViewType", loader);
            Field contents = XposedHelpers.findField(open, "mAnimContents");
            Field provider = XposedHelpers.findField(open, "mViewProvider"), pinned = XposedHelpers.findField(open, "mHeadsUpPinned");
            Field state = XposedHelpers.findField(XposedHelpers.findClass(ANIMATOR + "QsAnimatorState", loader), "state");
            Method real = Calls.find(view, "getView"), get = Calls.find(provider.getType(), "get", kinds);
            Class<?> stack = XposedHelpers.findClass(BAR + "notification.stack.NotificationStackScrollLayout", loader);
            Method tracked = Calls.find(stack, "isHeadsUpTransition");
            Field popup = XposedHelpers.findField(stack, "mInHeadsUpPinnedMode"), leaving = XposedHelpers.findField(stack, "mHeadsUpAnimatingAway");
            Object tiles = null;
            for (Object kind : kinds.getEnumConstants()) if (((Enum<?>) kind).name().equals("QS_HEADER_QQS_TILE_OPEN_ANIM")) tiles = kind;
            if (tiles == null) throw new NoSuchFieldError("QS_HEADER_QQS_TILE_OPEN_ANIM");
            Object row = tiles;
            Field lists = XposedHelpers.findField(provider.getType(), "notificationStackScrollLayoutController"), inner = XposedHelpers.findField(lists.getType(), "mView");

            // One UI looks its views up here, whenever they may have changed.
            Calls.hook(open, "updateAnimators", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("shade movement", () -> {
                        List<View> now = new ArrayList<>();
                        // The row with the battery too: on a Pixel it stays put, but there the clock is in it. Here the clock would slide across it.
                        for (Object part : (List<?>) contents.get(param.thisObject)) add(now, view.isInstance(part) ? real.invoke(part) : part);
                        Object from = provider.get(param.thisObject), more = from == null ? null : get.invoke(from, row);
                        if (more != null) add(now, real.invoke(more));
                        Object owner = from == null ? null : lists.get(from);
                        keep(now, owner == null ? null : (View) inner.get(owner));
                    });
                }
            });
            // (how far open, 0 to 1)
            Calls.hook(open, "onQsClipBoundChanged", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("shade movement", () -> {
                        float now = (Float) param.args[0];
                        View cards = list.get();
                        if (now > 0 && now < 1 && !moving) {
                            moving = true;
                            // On the lock screen the notifications are there already, and so is a pop-up that's pulled down.
                            withList = cards != null && state.getInt(null) != 1 && !pinned.getBoolean(param.thisObject)
                                    && !(Boolean) tracked.invoke(cards) && !popup.getBoolean(cards) && !leaving.getBoolean(cards);
                        }
                        move(now, cards);
                    });
                }
            });
            XC_MethodHook over = new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { Entry.guardOnce("shade movement", () -> move(1, list.get())); }
            };
            Calls.hook(open, "clearAnimationState", over);
            Calls.hook(open, "onPanelClosed$1", over);
            for (String caller : new String[]{"updatePanelExpansion", "onPanelTransitionStateChanged", "onStateChanged", "setQsExpansionPosition"}) ShadeHooks.unInline(open, caller);
        });
        Entry.guard("shade focus", () -> focus(loader));
        Entry.guard("notifications coming in", () -> cards(loader));
        if (sideways) Entry.guard("side swipe", () -> SideSwipe.hook(loader));
        else Entry.log("side swipe: left to One UI");
        Entry.guard("lock screen light", () -> {
            Class<?> scrim = XposedHelpers.findClass(BAR + "LightRevealScrim", loader), lift = XposedHelpers.findClass(BAR + "LiftReveal", loader);
            Field effect = XposedHelpers.findField(lift, "INSTANCE");
            Calls.hook(scrim, "setRevealEffect", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("lock screen light", () -> {
                        if (param.args[0] == null || lift.isInstance(param.args[0])) return;
                        if (!toldLight) Entry.log("lock screen lights up from the bottom, not as a " + param.args[0].getClass().getSimpleName());
                        toldLight = true;
                        param.args[0] = effect.get(null);
                    });
                }
            });
        });
    }

    private static void focus(ClassLoader loader) throws NoSuchMethodException {
        Class<?> binder = XposedHelpers.findClass(BLUR + "ui.viewbinder.SecPanelWindowBlurBinder", loader);
        Field window = XposedHelpers.findField(binder, "view"), mode = XposedHelpers.findField(binder, "secQsUiDisplayModeInteractor");
        Field knows = XposedHelpers.findField(binder, "secPanelWindowBlurInteractor"), keeps = XposedHelpers.findField(knows.getType(), "secPanelWindowBlurRepository");
        Field curve = XposedHelpers.findField(keeps.getType(), "qsColorCurve"), radius = XposedHelpers.findField(curve.getType(), "radius");
        Method popover = Calls.find(mode.getType(), "isPopOverEnabled");
        // (how far, 0 to 1, for what). Right after this One UI reads the radius from there.
        Calls.hook(binder, "setFraction", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("shade focus", () -> {
                    float far = (Float) param.args[0];
                    if (!(far > 0 && far < 1)) return;
                    Drawable back = ((View) window.get(param.thisObject)).getBackground();
                    // A small panel in a corner has a blur of its own, cut to size.
                    if (!NotificationHooks.isBlur(back) || (Boolean) popover.invoke(mode.get(param.thisObject))) return;
                    back.setAlpha(Math.round(255 * Math.min(1, far / THERE)));
                    Object held = curve.get(keeps.get(knows.get(param.thisObject)));
                    float stock = radius.getFloat(held);
                    radius.setFloat(held, stock * far);
                    if (toldBlur || far < 0.3f) return;
                    toldBlur = true;
                    Entry.log("shade blurs more as you pull: " + Math.round(stock * far) + " px at " + Math.round(far * 100) + "%, One UI's " + Math.round(stock));
                });
            }
        });
        ShadeHooks.unInline(XposedHelpers.findClass("com.android.systemui.blur.SecQpBlurController", loader), "doBlur");
    }

    private static void cards(ClassLoader loader) throws NoSuchMethodException {
        Class<?> stack = XposedHelpers.findClass(BAR + "notification.stack.NotificationStackScrollLayout", loader), row = XposedHelpers.findClass(BAR + "notification.row.ExpandableView", loader);
        Field around = XposedHelpers.findField(stack, "mAmbientState"), open = XposedHelpers.findField(around.getType(), "mExpansionFraction"), plan = XposedHelpers.findField(row, "mViewState");
        Class<?> state = XposedHelpers.findClass(BAR + "notification.stack.ViewState", loader);
        Field alpha = XposedHelpers.findField(state, "mAlpha"), why = XposedHelpers.findField(state, "mAlphaReason");
        Field wide = XposedHelpers.findField(state, "mScaleX"), high = XposedHelpers.findField(state, "mScaleY");
        // One UI has worked out where each card goes and is about to put it there.
        XC_MethodHook in = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (!moving || !withList) return;
                Entry.guardOnce("notifications coming in", () -> {
                    ViewGroup list = (ViewGroup) param.thisObject;
                    float seen = Math.max(0, Math.min(1, (open.getFloat(around.get(list)) - FROM) / (TO - FROM)));
                    int changed = 0;
                    for (int i = 0; i < list.getChildCount(); i++) {
                        View card = list.getChildAt(i);
                        Object at = row.isInstance(card) ? plan.get(card) : null;
                        // Its own word for a card that fades only because the shade is opening or closing.
                        if (at == null || !"expansionChanging notif".equals(why.get(at))) continue;
                        alpha.setFloat(at, seen);
                        wide.setFloat(at, 1);
                        high.setFloat(at, 1);
                        changed++;
                    }
                    if (toldCards || changed == 0) return;
                    toldCards = true;
                    Entry.log("notifications come in with the tiles: " + changed);
                });
            }
        };
        Calls.hook(stack, "applyCurrentState", in);
        Calls.hook(stack, "startAnimationToState$1", in);
    }

    private static void add(List<View> to, Object view) { if (view instanceof View && !to.contains(view)) to.add((View) view); }

    private static void keep(List<View> now, View cards) {
        // A view that's no longer in it must not stay halfway up.
        for (WeakReference<View> held : parts) if (held.get() != null && !now.contains(held.get())) held.get().setAnimationMatrix(null);
        parts.clear();
        for (View view : now) parts.add(new WeakReference<>(view));
        if (list.get() == cards) return;
        if (list.get() != null) list.get().setAnimationMatrix(null);
        list = new WeakReference<>(cards);
    }

    private static void move(float open, View cards) {
        boolean still = !(open > 0 && open < 1);
        if (still && !moving) return;
        moving = !still;
        for (WeakReference<View> held : parts) {
            View view = held.get();
            if (view != null) view.setAnimationMatrix(still ? null : up(view, open));
        }
        if (cards != null && withList) cards.setAnimationMatrix(still ? null : up(cards, open));
        if (told || !still) return;
        told = true;
        Entry.log("shade slides: " + parts.size() + " parts" + (withList ? " and the notifications" : ""));
    }

    private static Matrix up(View view, float open) {
        shift.setTranslate(0, (open - 1) * SHIFT_DP * view.getResources().getDisplayMetrics().density);
        return shift;
    }
}

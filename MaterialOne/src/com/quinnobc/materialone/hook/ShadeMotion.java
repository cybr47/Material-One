package com.quinnobc.materialone.hook;

import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * How SystemUI moves: while the shade is pulled down, first what's behind it goes out of focus, then the tiles are uncovered from the top edge
 * down, and then the notifications come in below them. The lock screen lights up from the power button or the bottom of the screen instead of from
 * the middle.
 *
 * It's all one edge: the top of the notifications, which goes from the top of the screen to its place along with your finger. The tiles stay nearly
 * where they are and end there. It's only drawn somewhere else: sizes, places and touches are One UI's. The numbers are Android's own, from
 * ShadeInterpolation, which One UI still has but uses differently.
 */
final class ShadeMotion {
    private static final String ANIMATOR = "com.android.systemui.qs.animator.", BAR = "com.android.systemui.statusbar.", BLUR = "com.android.systemui.blur.";
    /** How far above its place everything starts when it's pulled from the lock screen. */
    static final float SHIFT_DP = 80;
    /** The blur is all there this early on, and still so weak that nobody sees it arrive. */
    static final float THERE = 0.04f;
    /** Up to here the shade has its blur, and from here on its words. */
    private static final float BLURRED = 0.5f, WORDS = 0.3f;
    /** From the last tile or slider to the notifications, in dp. */
    private static final float GAP = 8;
    /** The tiles start a little higher, the lower ones more than the upper ones. */
    private static final float SQUEEZE = 0.1f;
    /** Where a Pixel has its power button, as a part of the screen's height. */
    private static final float BUTTON = 0.27f;

    /** Clock, tiles, brightness and what else One UI fades by itself. */
    private static final List<WeakReference<View>> parts = new ArrayList<>();
    /** The ones with the clock and the battery fade in with the notifications. */
    private static final Set<View> words = Collections.newSetFromMap(new WeakHashMap<>());
    /** What One UI had cut off before. */
    private static final Map<View, Rect> cuts = new WeakHashMap<>();
    private static WeakReference<View> list = new WeakReference<>(null);
    private static final Matrix shift = new Matrix();
    private static final Rect cut = new Rect();
    /** Between closed and open, whether the notifications take part this time, and whether it's over the lock screen. */
    private static boolean moving, withList, locked;
    private static boolean told, toldLight, toldButton, toldBlur, toldCards;

    private ShadeMotion() {}

    static void hook(ClassLoader loader, boolean sideways) {
        Entry.guard("shade movement", () -> {
            Class<?> open = XposedHelpers.findClass(ANIMATOR + "LegacyQsOpenAnimator", loader);
            Class<?> view = XposedHelpers.findClass(ANIMATOR + "QSAnimView", loader), kinds = XposedHelpers.findClass(ANIMATOR + "QSAnimViewProvider$ViewType", loader);
            Field contents = XposedHelpers.findField(open, "mAnimContents"), battery = XposedHelpers.findField(open, "mCarrierAndSystemIconContainer"), clock = XposedHelpers.findField(open, "mHeaderDateSettingContainer");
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
                        words.clear();
                        for (Field each : new Field[]{battery, clock}) {
                            Object part = each.get(param.thisObject);
                            Object one = part == null ? null : real.invoke(part);
                            if (one != null) words.add((View) one);
                        }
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
                            locked = state.getInt(null) == 1;
                            // On the lock screen the notifications are there already, and so is a pop-up that's pulled down.
                            withList = cards != null && !locked && !pinned.getBoolean(param.thisObject)
                                    && !(Boolean) tracked.invoke(cards) && !popup.getBoolean(cards) && !leaving.getBoolean(cards);
                        }
                        // The player on the inner screen isn't one of One UI's, and can come a moment later than its tiles.
                        View player = moving ? InnerShade.Music.view() : null;
                        if (player != null) {
                            boolean there = false;
                            for (WeakReference<View> held : parts) there |= held.get() == player;
                            if (!there) parts.add(new WeakReference<>(player));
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
            Class<?> button = XposedHelpers.findClass(BAR + "PowerButtonReveal", loader);
            Field effect = XposedHelpers.findField(lift, "INSTANCE"), place = XposedHelpers.findField(button, "powerButtonY");
            Constructor<?> at = button.getConstructor(float.class);
            Calls.hook(scrim, "setRevealEffect", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("lock screen light", () -> {
                        if (param.args[0] == null || lift.isInstance(param.args[0])) return;
                        // The light comes from the button that was pressed, as on a Pixel.
                        if (button.isInstance(param.args[0])) {
                            float y = place.getFloat(param.args[0]);
                            int high = ((View) param.thisObject).getHeight();
                            if (!toldButton) Entry.log("lock screen lights up from the power button, " + Math.round(y) + " px from the top");
                            toldButton = true;
                            // Not every phone says where it is.
                            if (y <= 0 && high > 0) param.args[0] = at.newInstance(BUTTON * high);
                            return;
                        }
                        if (!toldLight) Entry.log("lock screen lights up from the bottom, not as a " + param.args[0].getClass().getSimpleName());
                        toldLight = true;
                        param.args[0] = effect.get(null);
                    });
                }
            });
            // (how bright, on whom). One UI's curve starts at once, a Pixel's takes its time.
            Class<?> runes = XposedHelpers.findClass("com.android.systemui.LsRune", loader), helper = XposedHelpers.findClass(BAR + "SecLightRevealScrimHelper", loader);
            Interpolator pixel = new PathInterpolator(0.8f, 0, 0.6f, 1);
            Interpolator[] stock = {null};
            Calls.hook(button, "setRevealAmountOnScrim", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("light from the power button", () -> {
                        // Never earlier than this: LsRune asks the app what phone it's on as soon as anybody looks at it. Before there is an app that fails,
                        // for good, and SystemUI can't start without it.
                        if (stock[0] == null) stock[0] = Boolean.TRUE.equals(XposedHelpers.getStaticObjectField(runes, "AOD_LIGHT_REVEAL"))
                                ? (Interpolator) XposedHelpers.getStaticObjectField(helper, "SEC_LIGHT_REVEAL_INTERPOLATOR") : pixel;
                        if (stock[0] != pixel) param.args[0] = when(stock[0], pixel.getInterpolation((Float) param.args[0]));
                    });
                }
            });
        });
    }

    /** At which point a curve gets to that height. */
    static float when(Interpolator curve, float height) {
        if (height <= 0 || height >= 1) return height;
        float from = 0, to = 1;
        for (int i = 0; i < 12; i++) {
            float middle = (from + to) / 2;
            if (curve.getInterpolation(middle) < height) from = middle;
            else to = middle;
        }
        return (from + to) / 2;
    }

    private static void focus(ClassLoader loader) throws NoSuchMethodException {
        Class<?> binder = XposedHelpers.findClass(BLUR + "ui.viewbinder.SecPanelWindowBlurBinder", loader);
        Field window = XposedHelpers.findField(binder, "view"), mode = XposedHelpers.findField(binder, "secQsUiDisplayModeInteractor");
        Method popover = Calls.find(mode.getType(), "isPopOverEnabled");
        // How strong the blur and the tint over it are for how far the shade is open.
        Calls.hook(binder, "getInterpolation", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("shade focus", () -> {
                    if ((Boolean) popover.invoke(mode.get(param.thisObject))) return;
                    float open = (Float) param.args[0], stock = (Float) param.getResult(), far = ease(open, 0, BLURRED);
                    param.setResult(far);
                    if (toldBlur || open < 0.2f || open >= 1) return;
                    toldBlur = true;
                    Entry.log("shade blurs " + Math.round(100 * far) + "% at " + Math.round(100 * open) + "%, One UI's " + Math.round(100 * stock) + "%");
                });
            }
        });
        ShadeHooks.unInline(XposedHelpers.findClass("com.android.systemui.blur.SecQpBlurController", loader), "getCalculatedFraction");
        // (how far, 0 to 1, for what). One UI fades the blur in on top of that, like a sheet of frosted glass with the sharp icons still showing through.
        Calls.hook(binder, "setFraction", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guardOnce("shade focus", () -> {
                    float far = (Float) param.args[0];
                    if (!(far > 0 && far < 1)) return;
                    Drawable back = ((View) window.get(param.thisObject)).getBackground();
                    // A small panel in a corner has a blur of its own, cut to size.
                    if (!NotificationHooks.isBlur(back) || (Boolean) popover.invoke(mode.get(param.thisObject))) return;
                    back.setAlpha(Math.round(255 * Math.min(1, far / THERE)));
                });
            }
        });
        ShadeHooks.unInline(XposedHelpers.findClass("com.android.systemui.blur.SecQpBlurController", loader), "doBlur");
    }

    private static void cards(ClassLoader loader) throws NoSuchMethodException {
        Class<?> stack = XposedHelpers.findClass(BAR + "notification.stack.NotificationStackScrollLayout", loader), row = XposedHelpers.findClass(BAR + "notification.row.ExpandableView", loader);
        Field plan = XposedHelpers.findField(row, "mViewState");
        Class<?> state = XposedHelpers.findClass(BAR + "notification.stack.ViewState", loader);
        Field why = XposedHelpers.findField(state, "mAlphaReason");
        Field wide = XposedHelpers.findField(state, "mScaleX"), high = XposedHelpers.findField(state, "mScaleY");
        // One UI has worked out where each card goes and is about to put it there. It fades them like Android does, but also has them jump out
        // from three quarters of their size.
        XC_MethodHook in = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (!moving || !withList) return;
                Entry.guardOnce("notifications coming in", () -> {
                    ViewGroup list = (ViewGroup) param.thisObject;
                    int changed = 0;
                    for (int i = 0; i < list.getChildCount(); i++) {
                        View card = list.getChildAt(i);
                        Object at = row.isInstance(card) ? plan.get(card) : null;
                        // Its own word for a card that fades only because the shade is opening or closing.
                        if (at == null || !"expansionChanging notif".equals(why.get(at))) continue;
                        wide.setFloat(at, 1);
                        high.setFloat(at, 1);
                        changed++;
                    }
                    if (toldCards || changed == 0) return;
                    toldCards = true;
                    Entry.log("notifications come in at full size: " + changed);
                });
            }
        };
        Calls.hook(stack, "applyCurrentState", in);
        Calls.hook(stack, "startAnimationToState$1", in);
    }

    private static void add(List<View> to, Object view) { if (view instanceof View && !to.contains(view)) to.add((View) view); }

    /** Android's own curve for this, see {@code ShadeInterpolation}: nothing up to a sixth of the way, then slow at both ends. */
    static float ease(float open, float from, float to) {
        float far = Math.max(0, Math.min(1, (open - from) / (to - from))) * 1.2f - 0.2f;
        return far <= 0 ? 0 : (float) (1 - (1 - Math.cos(Math.PI * (1 - far) * (1 - far))) * 0.5);
    }

    private static void keep(List<View> now, View cards) {
        // A view that's no longer in it must not stay halfway up.
        for (WeakReference<View> held : parts) if (held.get() != null && !now.contains(held.get())) rest(held.get());
        parts.clear();
        for (View view : now) parts.add(new WeakReference<>(view));
        if (list.get() == cards) return;
        if (list.get() != null) list.get().setAnimationMatrix(null);
        list = new WeakReference<>(cards);
    }

    private static void rest(View view) {
        view.setAnimationMatrix(null);
        view.setTransitionAlpha(1);
        if (cuts.containsKey(view)) view.setClipBounds(cuts.remove(view));
    }

    private static void move(float open, View cards) {
        boolean still = !(open > 0 && open < 1);
        if (still && !moving) return;
        moving = !still;
        float end = 0, edge = 0;
        if (moving && !locked) {
            for (WeakReference<View> held : parts) if (held.get() != null && held.get().isShown()) end = Math.max(end, top(held.get()) + held.get().getHeight() + GAP * dp(held.get()));
            edge = open * end;
        }
        for (WeakReference<View> held : parts) {
            View view = held.get();
            if (view == null) continue;
            if (still) rest(view);
            else if (locked) up(view, (open - 1) * SHIFT_DP * dp(view));
            else uncover(view, open, edge);
        }
        if (cards != null && withList) {
            if (still) cards.setAnimationMatrix(null);
            else up(cards, edge - end);
        }
        if (told || !still) return;
        told = true;
        Entry.log("shade opens: " + parts.size() + " parts" + (withList ? " and the notifications" : ""));
    }

    private static void uncover(View view, float open, float edge) {
        int top = top(view);
        float by = (open - 1) * SQUEEZE * top;
        up(view, by);
        if (words.contains(view)) {
            view.setTransitionAlpha(ease(open, WORDS, 1));
            return;
        }
        if (!cuts.containsKey(view)) cuts.put(view, view.getClipBounds());
        // Only the lower end is cut: shadows and the like may stick out everywhere else.
        int wide = view.getWidth();
        cut.set(-wide, -view.getHeight(), 2 * wide, Math.round(edge - top - by - view.getTranslationY()));
        view.setClipBounds(cut);
    }

    private static float dp(View view) { return view.getResources().getDisplayMetrics().density; }

    /** In the window, without what's moving it right now. */
    private static int top(View view) {
        int top = 0;
        for (View v = view; v != null; v = v.getParent() instanceof View ? (View) v.getParent() : null) top += v.getTop() - (v == view ? 0 : v.getScrollY());
        return top;
    }

    private static void up(View view, float by) {
        shift.setTranslate(0, by);
        view.setAnimationMatrix(shift);
    }
}

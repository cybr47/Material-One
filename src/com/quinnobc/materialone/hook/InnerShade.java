package com.quinnobc.materialone.hook;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Outline;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.quinnobc.materialone.core.TopPlan;
import com.quinnobc.materialone.draw.Player;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * The unfolded screen as on a Pixel Fold: quick settings and music on the left, notifications next to them on the right, on one sheet that covers everything.
 *
 * One UI has a small panel there, with both of them in one column, that opens where the finger is. It already moves its two halves, the part with the tiles and
 * the list, from side to side. This moves them apart, and lets the list start at the top instead of under the tiles. Pulled down further, the full panel
 * takes the middle as before. Where One UI has none of this (folded, on its side, with "Separate" on, or on the lock screen) nothing is different.
 */
final class InnerShade {
    private static final String SHADE = "com.android.systemui.shade.", MEDIA = "com.android.systemui.media.";
    /** Google's, in dp: a column with the cards' margins, and from the screen's edges to them. */
    private static final float COLUMN = 440, FROM_LEFT = 8.6f, FROM_RIGHT = 24.6f;
    /** Further down than any screen goes. */
    private static final int NEVER = 100_000;
    /** The least width that has room for both, and One UI's own gap between the status row and the first card. */
    private static final float ROOM = 800, BELOW = 20;
    /** Past the screen's edges, or the sheet's round corners would show there. */
    private static final float OVER = 40;

    /** A setting. */
    static boolean on = true;

    private static boolean apart, told;
    private static float full;
    private static Parts parts;

    private InnerShade() {}

    /** Whether the panel lies over the whole screen now, and the status icons with it. */
    /** How far the shade is open, 0 to 1. */
    private static float opened() throws ReflectiveOperationException { return parts == null || parts.quick == null ? 0 : parts.seen.getFloat(parts.quick); }

    static boolean covers() { return apart; }

    static void hook(ClassLoader loader) {
        if (!on) return;
        Entry.guard("inner screen", () -> {
            parts = new Parts(loader);
            parts.places(loader);
            parts.sheet(loader);
            parts.uncut(loader);
            parts.widths(loader);
        });
        if (PlayerHooks.hooked) Entry.guard("music on the inner screen", () -> new Music(loader).hook(loader));
    }

    /** Whether this screen has room for two, and One UI has both in one panel. */
    static boolean fits(Context context) {
        Configuration now = context.getResources().getConfiguration();
        return on && parts != null && TopPlan.inner(now) && now.screenWidthDp >= ROOM && !parts.separate();
    }

    private static final class Parts {
        private final Field separate, controller, frameOf, panel, state, list, transition, min, max, bar, seen, size, top, sheet, large, small, busy, header;
        private final Method width, padding, fraction, target, cut;
        private final Field panelViews;
        private Object helper, quick, over;
        private View stack, frame;
        private ValueAnimator slide;
        /** 0 while the two halves are where One UI has them, 1 when they're apart. */
        private float moved = 1, cardsFrom, tilesFrom;

        Parts(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> place = XposedHelpers.findClass(SHADE + "SecTabletHorizontalPanelPositionHelper", loader), settings = XposedHelpers.findClass(SHADE + "QuickSettingsControllerImpl", loader);
            Class<?> popover = XposedHelpers.findClass(SHADE + "PanelPopOverManager", loader), picker = XposedHelpers.findClass("com.android.systemui.qs.SecQSPanelResourcePicker", loader);
            separate = XposedHelpers.findField(XposedHelpers.findClass(SHADE + "SecPanelSplitHelper", loader), "isEnabled");
            controller = XposedHelpers.findField(place, "notificationStackScrollLayoutController");
            frameOf = XposedHelpers.findField(place, "qsFrameLayoutSupplier");
            panel = XposedHelpers.findField(place, "panelViewControllerLazy");
            state = XposedHelpers.findField(place, "barStateIntSupplier");
            list = XposedHelpers.findField(controller.getType(), "mView");
            transition = XposedHelpers.findField(XposedHelpers.findClass("com.android.systemui.qs.panelresource.SecQSPanelResourceNormalPicker", loader), "qsTransitionX");
            min = XposedHelpers.findField(settings, "mMinExpansionHeight");
            max = XposedHelpers.findField(settings, "mMaxExpansionHeight");
            bar = XposedHelpers.findField(settings, "mBarState");
            seen = XposedHelpers.findField(settings, "mShadeExpandedFraction");
            size = XposedHelpers.findField(settings, "mSizeChangeAnimator");
            top = XposedHelpers.findField(popover, "blurViewTopMargin");
            sheet = XposedHelpers.findField(popover, "blurView");
            large = XposedHelpers.findField(popover, "largeShadowView");
            small = XposedHelpers.findField(popover, "smallShadowView");
            busy = XposedHelpers.findField(popover, "isAnimating");
            header = XposedHelpers.findField(settings, "mShadeHeaderController");
            width = Calls.find(picker, "getPanelWidth", Context.class);
            target = Calls.find(XposedHelpers.findClass("com.android.systemui.qs.panelresource.SecQSPanelResourcePickHelper", loader), "getTargetPicker");
            padding = Calls.find(XposedHelpers.findClass(SHADE + "NotificationPanelViewController", loader), "requestScrollerTopPaddingUpdate");
            fraction = Calls.find(settings, "computeExpansionFraction");
            cut = Calls.find(settings, "setClippingBounds");
            panelViews = XposedHelpers.findField(settings, "mQs");
        }

        boolean separate() {
            try {
                return separate.getBoolean(null);
            } catch (IllegalAccessException e) {
                return true;
            }
        }

        // ---- where the two halves are

        void places(ClassLoader loader) {
            Class<?> place = XposedHelpers.findClass(SHADE + "SecTabletHorizontalPanelPositionHelper", loader), settings = XposedHelpers.findClass(SHADE + "QuickSettingsControllerImpl", loader);
            // (how far to the side, whether to go there no matter what)
            Calls.hook(place, "setHorizontalPanelTranslation", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("inner screen", () -> {
                        helper = param.thisObject;
                        stack = (View) list.get(controller.get(helper));
                        frame = (View) ((Supplier<?>) frameOf.get(helper)).get();
                        // Back to the middle, for the next pull and for notifications that come in at the top.
                        boolean home = (Boolean) param.args[1] && (Float) param.args[0] == 0;
                        set(!home && ((IntSupplier) state.get(helper)).getAsInt() != 1 && fits(stack.getContext()), false);
                    });
                }
            });
            // Runs with every step the shade moves.
            Calls.hook(settings, "updateExpansion", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("inner screen", () -> {
                        quick = param.thisObject;
                        if (helper == null || stack == null) return;
                        boolean locked = bar.getInt(quick) == 1, open = seen.getFloat(quick) > 0.01f;
                        full = (Float) fraction.invoke(quick);
                        // It can open without a finger on the status bar, too: from the home screen, or a button.
                        if (!apart && open && !locked && fits(stack.getContext())) set(true, seen.getFloat(quick) > 0.1f);
                        else if (apart && locked) set(false, false);
                        else if (apart) apply();
                    });
                }
            });
            // Where the list starts. One UI puts it under the tiles.
            Calls.hook(XposedHelpers.findClass("com.android.systemui.statusbar.QsFrameTranslateImpl", loader), "getNotificationsTopPadding", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (!apart || quick == null || over == null) return;
                    Entry.guardOnce("inner screen's list", () -> {
                        float at = (Float) param.args[0], from = min.getInt(quick), to = max.getInt(quick), t = to > from ? Math.max(0, Math.min(1, (at - from) / (to - from))) : 0;
                        View row = (View) XposedHelpers.getObjectField(header.get(quick), "header");
                        float first = Math.max(top.getInt(over), row == null ? 0 : row.getMeasuredHeight()) + BELOW * stack.getResources().getDisplayMetrics().density, stock = (Float) param.getResult();
                        param.setResult(first + (stock - first) * Math.max(t, 1 - moved));
                    });
                }
            });
            // With the tiles growing or shrinking, One UI makes the list follow them.
            Calls.hook(padding.getDeclaringClass(), "requestScrollerTopPaddingUpdate", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (!apart || quick == null) return;
                    Entry.guardOnce("inner screen's list", () -> {
                        param.setObjectExtra("size", size.get(quick));
                        size.set(quick, null);
                    });
                }

                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Object had = param.getObjectExtra("size");
                    if (had != null) Entry.guardOnce("inner screen's list", () -> size.set(quick, had));
                }
            });
        }

        private void set(boolean now, boolean moving) throws ReflectiveOperationException {
            if (now && apart) {
                apply();
                return;
            }
            if (now == apart) return;
            apart = now;
            if (slide != null) slide.cancel();
            slide = null;
            moved = 1;
            // From wherever they are. The lock screen can have the cards on the right already.
            cardsFrom = stack.getTranslationX();
            tilesFrom = frame.getTranslationX();
            if (now && moving) {
                moved = 0;
                slide = ValueAnimator.ofFloat(0, 1).setDuration(300);
                slide.setInterpolator(new PathInterpolator(0.2f, 0, 0, 1));
                slide.addUpdateListener(animation -> Entry.guardOnce("inner screen", () -> {
                    moved = (Float) animation.getAnimatedValue();
                    if (!apart) return;
                    apply();
                    pad();
                }));
                slide.start();
            }
            if (now) apply();
            else {
                float middle = XposedHelpers.getFloatField(helper, "horizontalPanelTranslation");
                stack.setTranslationX(middle);
                frame.setTranslationX(middle);
                shadows(View.VISIBLE);
            }
            pad();
            if (quick != null && panelViews.get(quick) != null) cut.invoke(quick);
            Music.moved();
            // On the sheet the status icons need its color, and without it the wallpaper's.
            frame.post(() -> Entry.guardOnce("inner screen's status icons", LightPanel::recolor));
            if (!told && now) Entry.log("inner screen: quick settings and notifications side by side");
            told |= now;
        }

        private void pad() throws ReflectiveOperationException { padding.invoke(XposedHelpers.callMethod(panel.get(helper), "get")); }

        private void apply() throws ReflectiveOperationException {
            View parent = (View) stack.getParent();
            int room = parent == null || parent.getWidth() == 0 ? stack.getResources().getDisplayMetrics().widthPixels : parent.getWidth();
            float dp = stack.getResources().getDisplayMetrics().density, half = COLUMN * dp / 2;
            float left = FROM_LEFT * dp + half - room / 2f, right = room / 2f - FROM_RIGHT * dp - half;
            if (stack.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) {
                left = -left;
                right = -right;
            }
            // The full panel comes to the middle while the list fades.
            float tiles = tilesFrom + (left * (1 - full) - tilesFrom) * moved, cards = cardsFrom + (right - cardsFrom) * moved;
            if (stack.getTranslationX() != cards) stack.setTranslationX(cards);
            if (frame.getTranslationX() != tiles) frame.setTranslationX(tiles);
            // Pages behind tiles open where the tiles are.
            Object sizes = XposedHelpers.getObjectField(XposedHelpers.callMethod(XposedHelpers.getObjectField(helper, "resourcePicker$delegate"), "getValue"), "resourcePickHelper");
            transition.setFloat(target.invoke(sizes), tiles);
        }

        /**
         * One UI cuts quick settings off where the notifications start, since those are below them. Here they're next to each other and start at the top,
         * so nothing would be left. The same line says up to where taps are for quick settings.
         */
        void uncut(ClassLoader loader) {
            // (left, top of the notifications, right, bottom, corners, whether there's anything to see, whether it's as wide as the screen)
            Calls.hook(XposedHelpers.findClass("com.android.systemui.qs.QSImpl", loader), "setFancyClipping", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (!apart) return;
                    param.args[1] = Math.max((Integer) param.args[1], NEVER);
                    param.args[3] = Math.max((Integer) param.args[3], NEVER);
                }
            });
        }

        // ---- the sheet

        void sheet(ClassLoader loader) {
            Class<?> popover = XposedHelpers.findClass(SHADE + "PanelPopOverManager", loader);
            Calls.hook(popover, "setBlurArea", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("inner screen's sheet", () -> {
                        over = param.thisObject;
                        // Zero is how One UI puts it away.
                        if (!apart || (Integer) param.args[0] == 0) return;
                        param.setResult(null);
                        View view = (View) sheet.get(over);
                        if (view == null || busy.getBoolean(over) || !(view.getLayoutParams() instanceof FrameLayout.LayoutParams)) return;
                        View around = (View) view.getParent();
                        int out = Math.round(OVER * view.getResources().getDisplayMetrics().density), w = around.getWidth() + 2 * out, h = around.getHeight() + 2 * out;
                        FrameLayout.LayoutParams size = (FrameLayout.LayoutParams) view.getLayoutParams();
                        if (size.width != w || size.height != h || size.topMargin != -out) {
                            size.width = w;
                            size.height = h;
                            size.topMargin = -out;
                            view.setLayoutParams(size);
                        }
                        if (view.getTranslationX() != 0) view.setTranslationX(0);
                        shadows(View.INVISIBLE);
                    });
                }
            });
            // A page behind a tile makes One UI's panel taller or shorter. This one is as large as it gets.
            Calls.hook(popover, "transitionBlurAnim", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) { if (apart) param.setResult(null); }
            });
            // Everything on the screen belongs to the panel, not only a strip in the middle.
            Calls.hook(popover, "setTouchableArea", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (!apart || (Integer) param.args[1] == 0) return;
                    Entry.guardOnce("inner screen's touches", () -> {
                        XposedHelpers.callMethod(param.args[0], "setTouchableInsets", 0);
                        param.setResult(null);
                    });
                }
            });
        }

        private void shadows(int visibility) throws IllegalAccessException {
            if (over == null) return;
            for (Field each : new Field[]{large, small}) {
                View view = (View) each.get(over);
                if (view != null && view.getVisibility() != View.GONE && view.getVisibility() != visibility) view.setVisibility(visibility);
            }
        }

        /** One UI's panel is 405dp wide. */
        void widths(ClassLoader loader) {
            Class<?> sizes = XposedHelpers.findClass("com.android.systemui.qs.panelresource.SecQSPanelResourceWideWalletPicker", loader);
            Calls.hook(sizes, "getPanelWidth", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("inner screen's columns", () -> {
                        Context context = (Context) param.args[0];
                        if (fits(context)) param.setResult(Math.round(COLUMN * context.getResources().getDisplayMetrics().density));
                    });
                }
            });
            // The cards' margins are enough. One UI adds some more for its round tiles.
            Calls.hook(sizes, "getQQSPanelStartEndPadding", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("inner screen's columns", () -> {
                        for (Object each : param.args) if (each instanceof Context && fits((Context) each)) param.setResult(0);
                    });
                }
            });
        }
    }

    // ---- the player under the tiles

    /** One UI's own is a card among the notifications. It stays there, knows the song and has the page for speakers, but isn't shown. */
    static final class Music {
        private static Music now;
        private static final String SONG = "materialone_song", HIDDEN = "materialone_hidden";
        /** What One UI calls the box around its tiles. */
        private static final String TILES = "qqs_expand_anim";

        private final Class<?> row;
        private final Field players, frames;
        private WeakReference<Object> host = new WeakReference<>(null);
        private WeakReference<View> card = new WeakReference<>(null);
        private WeakReference<ViewGroup> panel = new WeakReference<>(null);
        private WeakReference<View> watched = new WeakReference<>(null);
        private Player player;
        private boolean told;

        private final Field plan, gone;

        Music(ClassLoader loader) {
            Class<?> owner = XposedHelpers.findClass(MEDIA + "SecMediaHost", loader);
            row = XposedHelpers.findClass("com.android.systemui.statusbar.notification.row.ExpandableNotificationRow", loader);
            plan = XposedHelpers.findField(row, "mViewState");
            gone = XposedHelpers.findField(XposedHelpers.findClass("com.android.systemui.statusbar.notification.stack.ViewState", loader), "gone");
            players = XposedHelpers.findField(owner, "mMediaPlayerData");
            frames = XposedHelpers.findField(owner, "mMediaFrames");
        }

        void hook(ClassLoader loader) {
            now = this;
            Class<?> owner = XposedHelpers.findClass(MEDIA + "SecMediaHost", loader);
            Calls.hook(owner, "addMediaFrame", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (!PlayerHooks.inShade(param.args[0])) return;
                    Entry.guardOnce("music on the inner screen", () -> {
                        host = new WeakReference<>(param.thisObject);
                        View frame = (View) param.args[1];
                        card = new WeakReference<>(frame);
                        frame.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                            @Override public void onViewAttachedToWindow(View view) { later(view); }

                            @Override public void onViewDetachedFromWindow(View view) { later(view); }
                        });
                        later(frame);
                    });
                }
            });
            Class<?> quick = XposedHelpers.findClass("com.android.systemui.qs.SecQuickQSPanel", loader);
            Field tall = XposedHelpers.findField(quick, "mMeasuredHeightSupplier");
            Calls.hook(quick, "onMeasure", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Entry.guardOnce("music on the inner screen", () -> {
                        if (panel.get() != param.thisObject) {
                            panel = new WeakReference<>((ViewGroup) param.thisObject);
                            player = null;
                        }
                        watch((View) param.thisObject);
                        refresh();
                    });
                }
            });
            // One UI adds up the heights of what it has put there.
            Calls.hook(XposedHelpers.findClass("com.android.systemui.qs.SecQuickQSPanelController$$ExternalSyntheticLambda0", loader), "getAsDouble", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    ViewGroup around = panel.get();
                    if (player == null || player.getVisibility() != View.VISIBLE || around == null) return;
                    Entry.guardOnce("music on the inner screen", () -> {
                        if (tall.get(around) == param.thisObject) param.setResult((Double) param.getResult() + place().height + place().topMargin);
                    });
                }
            });
        }

        private LinearLayout.LayoutParams place() { return (LinearLayout.LayoutParams) player.getLayoutParams(); }

        private void later(View view) { view.post(() -> Entry.guardOnce("music on the inner screen", this::refresh)); }

        /** One UI plans where every card goes and shows them all again when it gets to it, also one that has been hidden since. So this looks before each frame. */
        private void watch(View around) {
            if (watched.get() == around || !around.isAttachedToWindow()) return;
            watched = new WeakReference<>(around);
            ViewTreeObserver.OnPreDrawListener look = () -> {
                if (apart) Entry.guardOnce("music on the inner screen", this::hide);
                Entry.guardOnce("music on the inner screen", this::follow);
                return true;
            };
            around.getViewTreeObserver().addOnPreDrawListener(look);
            around.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View view) {}

                @Override public void onViewDetachedFromWindow(View view) {
                    view.getViewTreeObserver().removeOnPreDrawListener(look);
                    view.removeOnAttachStateChangeListener(this);
                    if (watched.get() == view) watched = new WeakReference<>(null);
                }
            });
        }

        /** The player under the tiles while it can be seen, so it can come in with them. */
        static View view() { return now == null || !apart || now.player == null || now.player.getVisibility() != View.VISIBLE ? null : now.player; }

        /**
         * It's as solid as the tiles, always. One UI has them see-through when a finger touches the closed shade, fades them in while it opens, and out when the
         * full panel comes. Anything else would show for a frame before or after them.
         */
        private void follow() throws ReflectiveOperationException {
            ViewGroup around = panel.get();
            if (player == null || around == null || player.getVisibility() != View.VISIBLE) return;
            float alpha = apart && opened() > 0 ? 1 : 0;
            View box = alpha == 0 ? null : around.findViewWithTag(TILES);
            if (box != null) {
                alpha = box.getAlpha();
                View tiles = ((ViewGroup) box).getChildAt(0);
                if (tiles != null) alpha *= tiles.getAlpha();
                if (player.getTranslationY() != box.getTranslationY()) player.setTranslationY(box.getTranslationY());
            }
            if (player.getAlpha() != alpha) player.setAlpha(alpha);
        }

        static void moved() { if (now != null) Entry.guardOnce("music on the inner screen", now::refresh); }

        /** Another song, or the same one paused. */
        static void bound(Object owner, Player.Song song) {
            XposedHelpers.setAdditionalInstanceField(owner, SONG, song);
            if (now != null) Entry.guardOnce("music on the inner screen", now::refresh);
        }

        /** Whichever One UI shows first. */
        private Player.Song song() throws ReflectiveOperationException {
            Object from = host.get();
            View frame = card.get();
            if (from == null || frame == null || !frame.isAttachedToWindow()) return null;
            for (Map.Entry<?, ?> each : ((Map<?, ?>) players.get(from)).entrySet()) {
                if (!PlayerHooks.inShade(each.getKey())) continue;
                if ((Integer) XposedHelpers.callMethod(each.getValue(), "getSortedMediaPlayersSize") <= 0) return null;
                Object first = XposedHelpers.callMethod(each.getValue(), "getMediaPlayerFromSortedMediaPlayers", 0);
                return first == null ? null : (Player.Song) XposedHelpers.getAdditionalInstanceField(first, SONG);
            }
            return null;
        }

        /** The card among the notifications: gone while the player is under the tiles. */
        private void hide() throws ReflectiveOperationException {
            ViewGroup around = panel.get();
            View frame = card.get();
            if (frame == null) return;
            boolean two = around != null && apart && fits(around.getContext());
            for (ViewParent up = frame.getParent(); up != null; up = up.getParent()) {
                if (!row.isInstance(up)) continue;
                View card = (View) up;
                boolean ours = XposedHelpers.getAdditionalInstanceField(card, HIDDEN) != null;
                if (two && card.getVisibility() != View.GONE) {
                    XposedHelpers.setAdditionalInstanceField(card, HIDDEN, true);
                    card.setVisibility(View.GONE);
                    Object where = plan.get(card);
                    if (where != null) gone.setBoolean(where, true);
                } else if (!two && ours) {
                    XposedHelpers.setAdditionalInstanceField(card, HIDDEN, null);
                    card.setVisibility(View.VISIBLE);
                }
                return;
            }
        }

        private void refresh() throws ReflectiveOperationException {
            ViewGroup around = panel.get();
            hide();
            if (around == null) return;
            Player.Song song = fits(around.getContext()) ? song() : null;
            if (song == null) {
                if (player != null && player.getVisibility() != View.GONE) player.setVisibility(View.GONE);
                return;
            }
            if (player == null) {
                float dp = around.getResources().getDisplayMetrics().density;
                player = new Player(around.getContext());
                player.setOutlineProvider(new ViewOutlineProvider() {
                    @Override public void getOutline(View view, Outline outline) { outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), 32 * dp); }
                });
                player.setClipToOutline(true);
                player.setAlpha(0);
                LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(Player.TALL * dp));
                size.topMargin = Math.round(16 * dp);
                around.addView(player, size);
                if (!told) Entry.log("inner screen: player under the tiles");
                told = true;
            }
            if (player.getVisibility() != View.VISIBLE) player.setVisibility(View.VISIBLE);
            if (XposedHelpers.getAdditionalInstanceField(player, SONG) == song) return;
            XposedHelpers.setAdditionalInstanceField(player, SONG, song);
            player.setOnClickListener(song.open == null ? null : view -> song.open.run());
            player.show(song);
        }
    }
}

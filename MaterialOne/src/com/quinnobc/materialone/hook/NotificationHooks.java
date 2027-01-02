package com.quinnobc.materialone.hook;

import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Method;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Notifications in blocks, the way a Pixel shows them: neighbours sit 2dp apart with 4dp corners between them,
 * and only the ends of a block are fully rounded.
 *
 * One UI still has Android's own code for this. Every card keeps a list of reasons to be rounded and uses the
 * largest. One UI gives every card two permanent reasons, so nothing is ever less than fully round. Those two
 * are turned down here and ours is added; swiping, the shelf and pop-ups keep theirs, so a card you swipe
 * still rounds off by itself. Sizes and gaps are plain resources (see Overrides).
 */
final class NotificationHooks {
    private static final String BASE = "com.android.systemui.statusbar.notification.";
    private static final String STACK = BASE + "stack.", ROW = BASE + "row.";
    /** Pixel's inner corner. The outer one is notification_corner_radius. */
    private static final float INNER_DP = 4;
    /** Added to the 2dp between cards wherever a block ends: in the shade, and on the lock screen. */
    private static final float BREAK_DP = 16, BREAK_LOCKED_DP = 4;
    /** These draw a design of their own. */
    private static final int HIGHLIGHT = 1004;
    private static final String STATE = "materialone_block", COVERED = "materialone_covered";

    private static Class<?> row;
    private static Method top, bottom, bucket, expanded, pinned, media;
    /** The name our reason goes by, made on first use so no SystemUI class is set up early. */
    private static Object ours;
    private static boolean loggedBlock, loggedBlur, loggedCovered, loggedPlayer, noBlurCorners;

    private NotificationHooks() {}

    static void hook(ClassLoader loader) {
        Entry.guard("notification blocks", () -> {
            row = XposedHelpers.findClass(ROW + "ExpandableNotificationRow", loader);
            Class<?> round = XposedHelpers.findClass(BASE + "Roundable", loader), source = XposedHelpers.findClass(BASE + "SourceType", loader);
            Class<?> manager = XposedHelpers.findClass(STACK + "NotificationSectionsManager", loader);
            Class<?> group = XposedHelpers.findClass(STACK + "NotificationChildrenContainer", loader);
            top = Calls.find(round, "requestTopRoundness", float.class, source, boolean.class);
            bottom = Calls.find(round, "requestBottomRoundness", float.class, source, boolean.class);
            expanded = Calls.find(row, "isGroupExpanded");
            pinned = Calls.find(row, "isPinned");
            media = ownTest();
            for (String field : new String[]{"mSmallRoundness", "mEntryAdapter", "mIsBundle", "mIsSummaryWithChildren", "mIsUserSwipingToExpandRow", "mChildrenContainer", "mRoundableState"})
                XposedHelpers.findField(row, field);
            for (String field : new String[]{"mAttachedChildren", "mContainingNotification", "FROM_PARENT"}) XposedHelpers.findField(group, field);
            Method gap = null, content = null;
            for (Method m : XposedHelpers.findClass(STACK + "StackScrollAlgorithm", loader).getDeclaredMethods()) if (m.getName().equals("getGapHeightForChild")) gap = m;
            for (Method m : XposedHelpers.findClass(STACK + "NotificationStackScrollLayout", loader).getDeclaredMethods()) if (m.getName().equals("calculateGapHeight")) content = m;
            if (gap == null || content == null) throw new NoSuchMethodError("gap between cards");

            // Everything has been found, so from here on it's all or nothing.
            // One: the smallest a card's corners may be. One UI uses the full radius.
            XposedBridge.hookAllConstructors(row, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guard("notification corners", () -> XposedHelpers.setFloatField(param.thisObject, "mSmallRoundness", smallest((View) param.thisObject)));
                }
            });
            // Two: "round every card that has a background", which runs after Google's first-and-last pass.
            Calls.hook(XposedHelpers.findClass(STACK + "NotificationSectionsManager$updateFirstAndLastViewsForAllSections$5", loader), "accept", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) { if (row.isInstance(param.args[0])) param.setResult(null); }
            });
            // Three: one more section One UI keeps out of grouping.
            Class<?> set = XposedHelpers.findClass("kotlin.collections.builders.SetBuilder", loader);
            XposedBridge.hookAllConstructors(manager, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guard("notification sections", () -> XposedHelpers.setObjectField(param.thisObject, "groupingDisabledBuckets", set.getConstructor().newInstance()));
                }
            });
            Calls.hook(manager, "updateFirstAndLastViewsForAllSections", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { Entry.guard("notification blocks", () -> blocks((List<?>) param.args[0], source)); }
            });
            // Cards inside a group.
            Calls.hook(group, "applyRoundnessAndInvalidate", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guard("notification groups", () -> children(XposedHelpers.getObjectField(param.thisObject, "mContainingNotification"), param.thisObject));
                }
            });

            // (sections, card, the one above, how far the shade is open, on the lock screen)
            XposedBridge.hookMethod(gap, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args[2] == null) return;
                    Entry.guard("notification gaps", () -> {
                        if (!joined(param.args[2], param.args[1])) param.setResult((Float) param.getResult() + breakSize((View) param.args[1], (Float) param.args[3], (Boolean) param.args[4]));
                    });
                }
            });
            // The list's total height. On the lock screen One UI returns zero here without asking the method above.
            XposedBridge.hookMethod(content, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args[0] == null || param.args[1] == null || (Float) param.getResult() != 0f) return;
                    Entry.guard("notification gaps", () -> { if (!joined(param.args[0], param.args[1])) param.setResult(breakSize((View) param.args[1], 0, true)); });
                }
            });
            // That one is short enough to have been copied into its callers.
            ShadeHooks.unInline(XposedHelpers.findClass(STACK + "NotificationStackSizeCalculator", loader), "calculateGapAndDividerHeight");
            ShadeHooks.unInline(content.getDeclaringClass(), "getPositionInLinearLayout$1");
        });
        // A pop-up starts or ends. Its card may be the same height either way, so ask for the pass above.
        Entry.guard("notification pop-ups", () -> {
            Calls.hook(XposedHelpers.findClass(BASE + "headsup.HeadsUpManagerImpl$HeadsUpEntry", loader), "setRowPinnedStatus", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guard("notification pop-ups", () -> {
                        Object of = XposedHelpers.getObjectField(param.thisObject, "mEntry"), card = of == null ? null : XposedHelpers.getObjectField(of, "row");
                        if (card != null && ((View) card).getParent() instanceof View) ((View) ((View) card).getParent()).requestLayout();
                    });
                }
            });
            // Little more than a setter, so it may have been copied into the one place that calls it.
            ShadeHooks.unInline(XposedHelpers.findClass(BASE + "headsup.HeadsUpManagerImpl", loader), "setEntryPinned");
        });
        Entry.guard("covered notifications", () -> hideCovered(loader));
        // Each card has its own patch of blur, always cut to the full radius.
        Entry.guard("notification blur corners", () -> {
            XC_MethodHook hook = new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (noBlurCorners || row == null || !row.isInstance(param.thisObject)) return;
                    try {
                        blurCorners(param.thisObject);
                    } catch (Throwable t) {
                        noBlurCorners = true;
                        Entry.log("notification blur keeps its corners: " + t);
                    }
                }
            };
            Calls.hook(XposedHelpers.findClass(ROW + "ExpandableNotificationRow", loader), "applyRoundnessAndInvalidate", hook);
            Calls.hook(XposedHelpers.findClass(ROW + "ActivatableNotificationView", loader), "initBlurBackground", hook);
        });
    }

    /**
     * A closed group keeps its second card right behind the first. One UI shows a strip of it; here it's covered
     * completely, and One UI then skips drawing it. But each card's blur is a separate patch on the screen, and
     * one that isn't drawn never gets its size, so it covered everything down to the bottom of the screen.
     */
    private static void hideCovered(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> card = XposedHelpers.findClass(ROW + "ActivatableNotificationView", loader), fill = XposedHelpers.findClass(ROW + "NotificationBackgroundView", loader);
        for (String field : new String[]{"mClipTopAmount", "mClipBottomAmount", "mExpandAnimationRunning"}) XposedHelpers.findField(fill, field);
        for (String field : new String[]{"mBackgroundNormal", "mBlurAlphaFromParent"}) XposedHelpers.findField(card, field);
        Method height = Calls.find(fill, "getActualHeight"), fade = Calls.find(card, "setBlurAlphaFromParent", float.class);
        XC_MethodHook keep = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("covered notifications", () -> {
                    Object under = XposedHelpers.getObjectField(param.thisObject, "mBackgroundNormal");
                    Drawable blur = under == null ? null : ((View) under).getBackground();
                    if (isBlur(blur) && covered(under, height)) blur.setAlpha(0);
                });
            }
        };
        // The places that set how strong the patch is. The first two are short enough to have been copied into others.
        Calls.hook(card, "updateBlurDrawableAlpha", keep);
        Calls.hook(card, "setBlurGradient", keep);
        Calls.hook(card, "setBlurAlphaFromParent", keep);
        for (String caller : new String[]{"setContentAlpha$1", "updateBlurBackgroundGradient", "applyHeadsUpBackground"}) ShadeHooks.unInline(card, caller);
        XC_MethodHook change = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) { Entry.guard("covered notifications", () -> cover((View) param.thisObject, card, height, fade)); }
        };
        Calls.hook(fill, "onDraw", change);
        Calls.hook(XposedHelpers.findClass(STACK + "NotificationChildrenContainer", loader), "updateChildrenClipping", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("covered notifications", () -> {
                    for (Object child : (List<?>) XposedHelpers.getObjectField(param.thisObject, "mAttachedChildren"))
                        cover((View) XposedHelpers.getObjectField(child, "mBackgroundNormal"), card, height, fade);
                });
            }
        });
    }

    /** Asked for every card on every frame it's drawn, so the name is only looked at once for each kind of background. */
    private static final java.util.Map<Class<?>, Boolean> BLURS = new java.util.concurrent.ConcurrentHashMap<>();

    static boolean isBlur(Drawable background) {
        return background != null && BLURS.computeIfAbsent(background.getClass(), c -> c.getSimpleName().equals("BackgroundBlurDrawable"));
    }

    /** One UI's own test for whether there's anything to draw. */
    private static boolean covered(Object under, Method height) throws ReflectiveOperationException {
        int above = Math.max(0, XposedHelpers.getIntField(under, "mClipTopAmount")), below = Math.max(0, XposedHelpers.getIntField(under, "mClipBottomAmount"));
        return above > 0 && above + below >= (Integer) height.invoke(under) && !XposedHelpers.getBooleanField(under, "mExpandAnimationRunning");
    }

    private static void cover(View under, Class<?> cards, Method height, Method fade) throws ReflectiveOperationException {
        if (under == null || !isBlur(under.getBackground())) return;
        boolean now = covered(under, height), before = XposedHelpers.getAdditionalInstanceField(under, COVERED) != null;
        if (now) under.getBackground().setAlpha(0);
        if (now == before) return;
        XposedHelpers.setAdditionalInstanceField(under, COVERED, now ? Boolean.TRUE : null);
        // Back in view, as when a group opens: One UI works out the right strength again.
        if (!now && cards.isInstance(under.getParent())) fade.invoke(under.getParent(), XposedHelpers.getFloatField(under.getParent(), "mBlurAlphaFromParent"));
        if (now && !loggedCovered) Entry.log("covered notification hidden");
        loggedCovered |= now;
    }

    private static float smallest(View card) {
        float full = XposedHelpers.getFloatField(XposedHelpers.getObjectField(card, "mRoundableState"), "maxRadius");
        return full <= 0 ? 1 : Math.min(1, INNER_DP * card.getResources().getDisplayMetrics().density / full);
    }

    /** {@code open} is how far the shade has been pulled over the lock screen. */
    private static float breakSize(View any, float open, boolean locked) {
        float dp = open > 0 ? BREAK_LOCKED_DP + (BREAK_DP - BREAK_LOCKED_DP) * Math.min(1, open) : locked ? BREAK_LOCKED_DP : BREAK_DP;
        return dp * any.getResources().getDisplayMetrics().density;
    }

    /** Whether two neighbours belong to the same block. */
    static boolean joined(Object above, Object below) throws ReflectiveOperationException {
        if (!row.isInstance(above) || !row.isInstance(below)) return false;
        int a = bucket(above);
        return a == bucket(below) && a != HIGHLIGHT && plain(above) && plain(below);
    }

    /** Open groups, bundles, pop-ups and the music player stand on their own. */
    private static boolean plain(Object card) throws ReflectiveOperationException {
        return !XposedHelpers.getBooleanField(card, "mIsBundle") && !(Boolean) pinned.invoke(card) && !open(card) && !player(card);
    }

    /**
     * One UI puts the player next to the live cards, as one of them. It draws its own picture with its own round corners,
     * so a card that joined it had square ones against them.
     *
     * The notification behind it isn't the music app's but an empty one from SystemUI, without a media style, so One UI is asked first.
     */
    private static boolean player(Object card) throws ReflectiveOperationException {
        if (media != null && (Boolean) media.invoke(null, card)) {
            if (!loggedPlayer) Entry.log("music player card on screen");
            return loggedPlayer = true;
        }
        Object entry = XposedHelpers.getObjectField(card, "mEntryAdapter"), sbn = entry == null ? null : XposedHelpers.callMethod(entry, "getSbn");
        Object note = sbn == null ? null : XposedHelpers.callMethod(sbn, "getNotification");
        return note != null && (Boolean) XposedHelpers.callMethod(note, "isMediaNotification");
    }

    /** One UI's own test for a card with the player in it: static, one card in, yes or no out. */
    private static Method ownTest() {
        for (Class<?> c = row; c != null; c = c.getSuperclass())
            for (Method m : c.getDeclaredMethods()) {
                if (!m.getName().startsWith("isMediaNotification") || !java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
                if (m.getReturnType() != boolean.class || m.getParameterCount() != 1 || m.getParameterTypes()[0] != row) continue;
                m.setAccessible(true);
                return m;
            }
        Entry.log("no test for the music player's card");
        return null;
    }

    private static boolean open(Object card) throws ReflectiveOperationException {
        return XposedHelpers.getBooleanField(card, "mIsSummaryWithChildren")
                && ((Boolean) expanded.invoke(card) || XposedHelpers.getBooleanField(card, "mIsUserSwipingToExpandRow"));
    }

    private static int bucket(Object card) throws ReflectiveOperationException {
        Object adapter = XposedHelpers.getObjectField(card, "mEntryAdapter");
        if (adapter == null) return -1;
        if (bucket == null || !bucket.getDeclaringClass().isInstance(adapter)) bucket = Calls.find(adapter.getClass(), "getSectionBucket");
        return (Integer) bucket.invoke(adapter);
    }

    /** Runs on every layout of the list, so a card is only touched when its place in a block has changed. */
    private static void blocks(List<?> cards, Class<?> source) throws ReflectiveOperationException {
        if (cards.isEmpty() || !(((View) cards.get(0)).getParent() instanceof ViewGroup)) return;
        if (ours == null) ours = XposedHelpers.callStaticMethod(source, "from", "MaterialOne");
        ViewGroup list = (ViewGroup) ((View) cards.get(0)).getParent();
        View above = null;
        boolean joinedAbove = false;
        int joins = 0;
        // Headers aren't in the list we're given, but they do split a block.
        for (int i = 0; i < list.getChildCount(); i++) {
            View now = list.getChildAt(i);
            if (now.getVisibility() == View.GONE) continue;
            boolean joined = above != null && joined(above, now);
            if (above != null) place(above, !joinedAbove, !joined);
            if (joined) joins++;
            joinedAbove = joined;
            above = now;
        }
        if (above != null) place(above, !joinedAbove, true);
        if (joins == 0 || loggedBlock) return;
        loggedBlock = true;
        Entry.log("notification blocks on screen: " + cards.size() + " cards, " + joins + " joined");
    }

    private static void place(View card, boolean first, boolean last) throws ReflectiveOperationException {
        if (!row.isInstance(card)) return;
        Integer before = (Integer) XposedHelpers.getAdditionalInstanceField(card, STATE);
        int now = (first ? 1 : 0) | (last ? 2 : 0) | (open(card) ? 4 : 0);
        if (before != null && before == now) return;
        XposedHelpers.setAdditionalInstanceField(card, STATE, now);
        boolean animate = before != null && card.isShown();
        top.invoke(card, first ? 1f : 0f, ours, animate);
        bottom.invoke(card, last ? 1f : 0f, ours, animate);
        // An open group is fully round either way, so its cards wouldn't hear about it otherwise.
        if (XposedHelpers.getBooleanField(card, "mIsSummaryWithChildren")) children(card, XposedHelpers.getObjectField(card, "mChildrenContainer"));
    }

    /** One UI's group has no card of its own: closed, you see the first child; open, a title and all of them. */
    private static void children(Object parent, Object group) throws ReflectiveOperationException {
        if (parent == null || group == null || XposedHelpers.getBooleanField(parent, "mIsBundle")) return;
        List<?> cards = (List<?>) XposedHelpers.getObjectField(group, "mAttachedChildren");
        Object state = XposedHelpers.getObjectField(parent, "mRoundableState"), source = XposedHelpers.getStaticObjectField(group.getClass(), "FROM_PARENT");
        float first = XposedHelpers.getFloatField(state, "topRoundness"), last = XposedHelpers.getFloatField(state, "bottomRoundness");
        boolean open = open(parent);
        int start = -1, end = -1;
        for (int i = 0; i < cards.size(); i++) {
            if (((View) cards.get(i)).getVisibility() == View.GONE) continue;
            if (start < 0) start = i;
            end = i;
        }
        for (int i = Math.max(0, start); i <= end; i++) {
            // A card that used to sit in the list by itself still has our reason from there.
            if (XposedHelpers.getAdditionalInstanceField(cards.get(i), STATE) != null) {
                XposedHelpers.setAdditionalInstanceField(cards.get(i), STATE, null);
                top.invoke(cards.get(i), 0f, ours, false);
                bottom.invoke(cards.get(i), 0f, ours, false);
            }
            top.invoke(cards.get(i), open ? i == start ? 1f : 0f : first, source, false);
            bottom.invoke(cards.get(i), open ? i == end ? 1f : 0f : last, source, false);
        }
    }

    private static void blurCorners(Object card) {
        Object fill = XposedHelpers.getObjectField(card, "mBackgroundNormal");
        Drawable blur = fill == null ? null : ((View) fill).getBackground();
        if (!isBlur(blur)) return;
        Object state = XposedHelpers.getObjectField(card, "mRoundableState");
        float full = XposedHelpers.getFloatField(state, "maxRadius");
        float a = full * XposedHelpers.getFloatField(state, "topRoundness"), b = full * XposedHelpers.getFloatField(state, "bottomRoundness");
        XposedHelpers.callMethod(blur, "setCornerRadius", a, a, b, b);
        if (loggedBlur) return;
        loggedBlur = true;
        Entry.log("notification blur follows the corners");
    }
}

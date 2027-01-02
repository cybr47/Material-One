package com.quinnobc.materialone.hook;

import android.annotation.SuppressLint;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Process;
import android.os.SystemClock;
import android.os.UserHandle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.draw.Sheet;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.robv.android.xposed.XposedHelpers;

/**
 * Turns One UI's A to Z drawer into Pixel's: a sheet with the search bar and menu button on top, a row of
 * suggested apps, and the list under them.
 *
 * One UI places its views through data binding, in classes whose names change with every build. So this leaves
 * that alone and corrects the views themselves, by id, right before a frame is drawn. A frame where something had
 * to move is skipped, so the old place never shows. If a view is missing, One UI's own drawer comes back.
 */
final class Drawer implements ViewTreeObserver.OnPreDrawListener, ViewTreeObserver.OnWindowFocusChangeListener, View.OnAttachStateChangeListener {
    /** View tag. Has to look like an app's resource id. */
    private static final int KEY = 0x7E4D4F31;
    /** Pixel's sizes, in dp. */
    private static final float SHEET_TOP = 6, SEARCH_TOP = 32, SEARCH_SIDE = 16, LIST_GAP = 12, FADE = 18, LIST_BOTTOM = 16, SIDE = 28, BUTTON = 48, COLUMN = 76;
    /** Of the inner screen's width, free on each side of the sheet. */
    private static final float MARGIN = 0.12f;
    /** With Reduce transparency on there's no blur behind it. */
    private static final float SOLID = 0.95f;
    private static final long RECOUNT = 30_000;
    private static final int REST = 0, IN = 1, OUT = 2;

    /** One UI's icon view. A test can put its own here. */
    static Class<?> icon;
    private static final ExecutorService COUNTER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "materialone-usage");
        t.setDaemon(true);
        return t;
    });

    final ViewGroup screen;
    private final Resources res;
    private float density;
    private Sheet sheet;
    private ViewGroup list, holder, bar, wrap, menu;
    private View scroller, popup;
    private SuggestedRow row;
    boolean active;
    private boolean told;

    // Colors.
    private boolean night;
    private int colors, ink, soft, pill;
    private ColorFilter softFilter;
    /** The list fades out under the search bar. Where that starts, or 0 while there's nothing to fade. */
    private int fadedFrom;
    private boolean canFade = true;
    private boolean solid;
    private long solidRead;

    // Movement.
    private int phase, skipped, top, stockTop, stockEnd, ourTop;
    private float from, begin, shift;
    private boolean opening, dressed;
    private long looked;
    /** Whether something was laid out since the last full look, and when that was. */
    private boolean dirty = true;
    private long fitted;
    /** Under the search bar, in pixels. */
    private int searchEnd;
    private final ViewTreeObserver.OnGlobalLayoutListener laidOut = () -> dirty = true;
    /** Everything One UI moves around goes through a layout, which counts as dirty. Colors don't, so there's a look every so often too. */
    private static final long AGAIN = 100;

    // Suggestions.
    private List<String> best = new ArrayList<>();
    private Object rowStyle;
    private int rowSpace, rowCell, rowColumns;
    /** Margins: One UI's, and what this set last. */
    private int[] scrollerWas, scrollerOurs, popupWas, popupOurs;
    private long counted, filled, tried;
    private boolean counting, stale;

    Drawer(ViewGroup screen) {
        this.screen = screen;
        res = screen.getResources();
        size();
        screen.setTag(KEY, this);
        screen.addOnAttachStateChangeListener(this);
        if (screen.isAttachedToWindow()) onViewAttachedToWindow(screen);
    }

    static Drawer of(View view) {
        Object tag = view == null ? null : view.getTag(KEY);
        return tag instanceof Drawer ? (Drawer) tag : null;
    }

    @Override public void onViewAttachedToWindow(View v) {
        screen.getViewTreeObserver().addOnPreDrawListener(this);
        screen.getViewTreeObserver().addOnWindowFocusChangeListener(this);
        screen.getViewTreeObserver().addOnGlobalLayoutListener(laidOut);
        dirty = true;
        colors = 0;
    }

    @Override public void onViewDetachedFromWindow(View v) {
        screen.getViewTreeObserver().removeOnPreDrawListener(this);
        screen.getViewTreeObserver().removeOnWindowFocusChangeListener(this);
        screen.getViewTreeObserver().removeOnGlobalLayoutListener(laidOut);
        phase = REST;
    }

    /** Back on the home screen, or coming from an app: a good time to count, so the row doesn't change while it's open. */
    @Override public void onWindowFocusChanged(boolean focused) {
        if (focused) Entry.guardOnce("suggested apps", this::count);
    }

    @Override public boolean onPreDraw() {
        boolean[] moved = {false};
        // After a restart the list fills up later than the home screen shows. The row should be ready before the first swipe.
        if (best.isEmpty() && SystemClock.uptimeMillis() - tried > 2000) {
            tried = SystemClock.uptimeMillis();
            Entry.guardOnce("suggested apps", this::count);
        }
        Entry.guardOnce("drawer layout", () -> {
            if (screen.getVisibility() != View.VISIBLE || screen.getWidth() == 0) return;
            if (phase != REST) hold();
            // It's there on the home screen too, just invisible. Then a look now and again will do.
            long now = SystemClock.uptimeMillis();
            if (screen.getAlpha() == 0 && now - looked < 400) return;
            looked = now;
            if (dirty || !active || opening || now - fitted >= AGAIN || !list.isAttachedToWindow()) {
                dirty = false;
                fitted = now;
                moved[0] = fit();
            } else {
                // Scrolling brings in new icons without a layout.
                fade(list.canScrollVertically(-1) ? searchEnd : 0);
                labels(list, 0);
            }
            if (active) follow();
        });
        // If One UI ever keeps putting something back, show it rather than nothing.
        skipped = moved[0] ? skipped + 1 : 0;
        return !moved[0] || skipped > 3;
    }

    /** Also after somebody changes the display size. */
    private void size() {
        float now = res.getDisplayMetrics().density;
        if (now == density) return;
        density = now;
        sheet = new Sheet(density);
    }

    private int dp(float v) { return Math.round(v * density); }

    // ---- views

    private static final Map<String, Integer> IDS = new HashMap<>();

    @SuppressLint("DiscouragedApi")
    private <T extends View> T find(View in, String name) {
        int id = IDS.computeIfAbsent(name, n -> res.getIdentifier(n, "id", HomeHooks.HOME));
        return id == 0 || in == null ? null : in.findViewById(id);
    }

    private boolean collect() {
        if (list == null || !list.isAttachedToWindow()) {
            list = find(screen, "vertical_applist_recycler_view");
            holder = list != null && list.getParent() instanceof FrameLayout ? (ViewGroup) list.getParent() : null;
            scroller = find(screen, "vertical_applist_scroller");
            popup = find(screen, "vertical_applist_scroller_popup");
            row = null;
            rowSpace = 0;
            scrollerOurs = popupOurs = popupWas = null;
        }
        if (wrap == null || !wrap.isAttachedToWindow()) {
            bar = find(screen, "appscreen_search_bar_container");
            wrap = find(bar, "app_search_wrapper");
        }
        if (menu == null || !menu.isAttachedToWindow()) menu = find(screen, "more_button_container");
        return list != null && holder != null && wrap != null && bar.getParent() == screen;
    }

    private void paint() {
        boolean dark = Palette.isNight(res);
        int now = Palette.color(res, Role.PRIMARY, dark) | 1;
        if (now == colors && night == dark) return;
        colors = now;
        night = dark;
        ink = Palette.color(res, Role.ON_SURFACE, dark);
        soft = Palette.color(res, Role.ON_SURFACE_VARIANT, dark);
        // Over the dark sheet that alone would hardly show.
        pill = Overrides.exact ? Palette.mix(res, Palette.LAYER, dark) : dark ? Palette.blend(Overrides.row(res, true), Palette.color(res, Role.PRIMARY, true), 0.1f) : Overrides.row(res, false);
        softFilter = new PorterDuffColorFilter(soft, PorterDuff.Mode.SRC_IN);
    }

    /** Puts everything in its place. True when something had to change, so this frame shouldn't be shown. */
    private boolean fit() {
        boolean usable = collect();
        if (usable != active) {
            active = usable;
            if (!usable) release();
        }
        if (!active) {
            // The list may still be there, with labels made for a light sheet.
            if (dressed && list != null) undress(list, 0);
            return false;
        }
        dressed = true;
        size();
        paint();
        if (screen.getBackground() != sheet) screen.setBackground(sheet);
        list.setTag(KEY, this);

        WindowInsets insets = screen.getRootWindowInsets();
        // The full size of the bars, so nothing jumps when an app hid them a moment ago.
        int above = insets == null ? 0 : Math.max(insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()).top, insets.getInsetsIgnoringVisibility(WindowInsets.Type.displayCutout()).top);
        int below = insets == null ? 0 : insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()).bottom;
        top = above + dp(SHEET_TOP);
        int side = list.getPaddingLeft() - dp(SIDE);
        // On the big screen One UI centers the list between wide margins. The sheet keeps to it, as on a Pixel Fold.
        if (side < dp(24)) side = 0;
        long now = SystemClock.uptimeMillis();
        if (solidRead == 0 || now - solidRead > 1000) {
            solidRead = now;
            solid = Settings.System.getInt(screen.getContext().getContentResolver(), "accessibility_reduce_transparency", 0) == 1;
        }
        sheet.set(top, side, solid ? Palette.alpha(Overrides.page(res, night), SOLID) : glass(res, night), Palette.alpha(soft, 0.6f));

        // On a wide sheet it lines up with the icons of the first and last column.
        int edge = screen.getWidth() - 2 * side < dp(600) ? side + dp(SEARCH_SIDE) : Math.max(side + dp(SEARCH_SIDE), list.getPaddingLeft() + inset());
        int width = screen.getWidth() - 2 * edge, searchTop = top + dp(SEARCH_TOP);
        boolean moved = place(bar, width, searchTop, 0, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        // One UI keeps its bar small with wide paddings in here, and the menu button off the edges with some around it.
        moved |= pad(wrap);
        if (menu != null && menu.getParent() instanceof FrameLayout) moved |= pad((View) menu.getParent());
        moved |= search();
        int height = wrap.getHeight() > 0 ? wrap.getHeight() : dp(52);
        searchEnd = searchTop + height;
        if (menu != null) {
            moved |= place(menu, menu.getLayoutParams().width, searchTop + (height - dp(BUTTON)) / 2, edge + dp(4), Gravity.TOP | Gravity.END);
            for (String name : new String[]{"more_button_background_blur", "backgroundContainer"}) hide(find(menu, name));
            tint(menu);
        }

        int listTop = searchEnd + dp(LIST_GAP), listEnd = below + dp(LIST_BOTTOM);
        boolean atTop = !list.canScrollVertically(-1);
        if (list.getPaddingTop() != listTop || list.getPaddingBottom() != listEnd) {
            // Ours again when only the height of the search bar changed.
            if (list.getPaddingTop() != ourTop) {
                stockTop = list.getPaddingTop();
                stockEnd = list.getPaddingBottom();
            }
            ourTop = listTop;
            list.setPadding(list.getPaddingLeft(), listTop, list.getPaddingRight(), listEnd);
            if (atTop) XposedHelpers.callMethod(list, "scrollToPosition", 0);
            moved = true;
        }
        Rect clip = new Rect(0, searchEnd, holder.getWidth(), holder.getHeight());
        if (!clip.equals(holder.getClipBounds())) holder.setClipBounds(clip);
        fade(atTop ? 0 : searchEnd);
        moved |= scroller(listTop, listEnd, side);
        moved |= suggest(atTop);
        labels(list, 0);
        if (row != null) labels(row, 0);
        if (!moved && !told && row != null && menu != null) tell();
        return moved;
    }

    /** For the log, once: where everything ended up. */
    private void tell() {
        told = true;
        Entry.log("app drawer on screen: search bar " + box(wrap) + ", menu button " + box(menu) + ", list from " + list.getPaddingTop() + "px, " + rowColumns + " columns of "
                + rowCell + "px, " + row.getChildCount() + " suggested, sheet " + Integer.toHexString(sheet.color()) + ", " + sheet.side() + "px free at the sides" + (scroller == null ? "" : ", scroller " + box(scroller)));
    }

    private String box(View view) {
        Rect at = new Rect(0, 0, view.getWidth(), view.getHeight());
        screen.offsetDescendantRectToMyCoords(view, at);
        return at.left + "," + at.top + "-" + at.right + "," + at.bottom;
    }

    /** What One UI had, and what replaced it: width, top, end, bottom, gravity, then padding above and below. */
    private final Map<View, int[][]> places = new HashMap<>();

    private boolean place(View view, int width, int top, int end, int gravity) {
        int[] now = spot(view), ours = {width, top, end, 0, gravity, 0, 0};
        if (now == null || Arrays.equals(now, ours)) return false;
        int[][] was = places.get(view);
        // What's there now may be this one's own, from before the search bar changed its height.
        places.put(view, new int[][]{was != null && Arrays.equals(was[1], now) ? was[0] : now, ours});
        put(view, ours);
        return true;
    }

    private static int[] spot(View view) {
        if (!(view.getLayoutParams() instanceof FrameLayout.LayoutParams)) return null;
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) view.getLayoutParams();
        return new int[]{p.width, p.topMargin, p.getMarginEnd(), p.bottomMargin, p.gravity, view.getPaddingTop(), view.getPaddingBottom()};
    }

    private static void put(View view, int[] to) {
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) view.getLayoutParams();
        p.width = to[0];
        p.topMargin = to[1];
        p.setMarginEnd(to[2]);
        p.bottomMargin = to[3];
        p.gravity = to[4];
        view.setLayoutParams(p);
        view.setPadding(view.getPaddingLeft(), to[5], view.getPaddingRight(), to[6]);
    }

    private final Map<View, int[]> paddings = new HashMap<>();

    /** Takes the padding away, and keeps what One UI wants to have there. */
    private boolean pad(View view) {
        int[] now = {view.getPaddingLeft(), view.getPaddingTop(), view.getPaddingRight(), view.getPaddingBottom()};
        if ((now[0] | now[1] | now[2] | now[3]) == 0) return false;
        // It sets one side at a time, so the others are zeros of ours.
        int[] was = paddings.computeIfAbsent(view, v -> new int[4]);
        for (int i = 0; i < 4; i++) if (now[i] != 0) was[i] = now[i];
        view.setPadding(0, 0, 0, 0);
        return true;
    }

    /** The blur behind it is One UI's. The tint is the quick settings panel's, pale in light mode: labels are dark there. */
    static int glass(Resources res, boolean night) {
        return Palette.alpha(Overrides.sheet(res, night), Overrides.sheetStrength(res, night));
    }

    /**
     * On the container around the list: One UI has an effect of its own on the list's direct parent.
     * Below the bar rather than behind it, since it isn't glass any more.
     */
    private void fade(int from) {
        if (from == fadedFrom || !canFade || !(holder.getParent() instanceof ViewGroup)) return;
        ViewGroup around = (ViewGroup) holder.getParent();
        if (around == screen) return;
        try {
            around.setRenderEffect(from == 0 ? null : RenderEffect.createRuntimeShaderEffect(edge(from, from + dp(FADE)), "content"));
            fadedFrom = from;
        } catch (RuntimeException e) {
            canFade = false;
            Entry.log("no soft edge under the drawer's search bar: " + e);
        }
    }

    static RuntimeShader edge(float from, float to) {
        RuntimeShader shader = new RuntimeShader("uniform shader content; uniform float from; uniform float to;"
                + "half4 main(float2 p) { return content.eval(p) * half(smoothstep(from, to, p.y)); }");
        shader.setFloatUniform("from", from);
        shader.setFloatUniform("to", to);
        return shader;
    }

    private static void hide(View view) {
        if (view != null && view.getVisibility() != View.GONE) view.setVisibility(View.GONE);
    }

    /** One flat pill, with the microphone and the menu button inside. */
    private boolean search() {
        boolean moved = false;
        hide(find(wrap, "app_search_bar_background_blur"));
        hide(find(wrap, "app_searchbar_round_stroke_view"));
        for (int i = 0; i < wrap.getChildCount(); i++) {
            View child = wrap.getChildAt(i);
            if (child.getElevation() != 0) child.setElevation(0);
            ViewGroup.LayoutParams p = child.getLayoutParams();
            if (p.width != -1) {
                p.width = -1;
                child.setLayoutParams(p);
                moved = true;
            }
        }
        View back = find(wrap, "backgroundContainer");
        if (back != null) {
            Drawable now = back.getBackground();
            ColorStateList fill = now instanceof GradientDrawable ? ((GradientDrawable) now).getColor() : null;
            if (fill == null || fill.getDefaultColor() != pill) {
                GradientDrawable shape = new GradientDrawable();
                shape.setColor(pill);
                shape.setCornerRadius(dp(28));
                back.setBackground(shape);
            }
        }
        TextView text = find(wrap, "app_search_edit_text");
        if (text != null) {
            if (text.getCurrentTextColor() != soft) text.setTextColor(soft);
            ColorStateList tint = text.getCompoundDrawableTintList();
            if (tint == null || tint.getDefaultColor() != soft) text.setCompoundDrawableTintList(ColorStateList.valueOf(soft));
        }
        ViewGroup voice = find(wrap, "voice_search_button_wrapper");
        if (voice != null && voice.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            tint(voice);
            ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) voice.getLayoutParams();
            int end = menu == null ? 0 : dp(BUTTON + 4);
            if (p.getMarginEnd() != end || voice.getPaddingEnd() != 0) {
                p.setMarginEnd(end);
                voice.setPaddingRelative(voice.getPaddingStart(), voice.getPaddingTop(), 0, voice.getPaddingBottom());
                voice.setLayoutParams(p);
                moved = true;
            }
        }
        return moved;
    }

    private void tint(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof ViewGroup) tint((ViewGroup) child);
            else if (child instanceof ImageView && ((ImageView) child).getColorFilter() != softFilter) ((ImageView) child).setColorFilter(softFilter);
        }
    }

    /** The scroller at the edge, and the letter next to it, which One UI places from the same top. Both stay on the sheet. */
    private boolean scroller(int top, int bottom, int side) {
        int[] now = margins(scroller), letter = margins(popup);
        if (now == null) return false;
        if (!Arrays.equals(now, scrollerOurs)) {
            scrollerWas = now;
            if (!Arrays.equals(letter, popupOurs)) popupWas = letter;
        }
        // One UI has it right next to the last column. With a sheet around it, halfway between that and the sheet's edge.
        int right = side == 0 ? scrollerWas[2] : side + Math.max(0, list.getPaddingRight() - side - scroller.getWidth()) / 2;
        scrollerOurs = new int[]{top, bottom, right};
        if (popupWas != null) popupOurs = new int[]{popupWas[0] + top - scrollerWas[0], popupWas[1], popupWas[2] + right - scrollerWas[2]};
        return margins(scroller, scrollerOurs) | margins(popup, popupOurs);
    }

    /** How far the icons are inside their column. */
    private int inset() {
        if (rowStyle == null || rowColumns == 0) return 0;
        int column = (list.getWidth() - list.getPaddingLeft() - list.getPaddingRight()) / rowColumns, size = (Integer) XposedHelpers.callMethod(rowStyle, "getItemSize");
        return Math.max(0, (column - size) / 2);
    }

    /**
     * One UI's side margin of the list on the inner screen, or more, for a sheet with some of the home screen left
     * and right of it. Not so much that the columns get tighter than on the cover screen.
     */
    static int margin(int width, int columns, int stock, float density) {
        int room = Math.round(width * MARGIN) + Math.round(SIDE * density);
        return Math.max(stock, Math.min(room, (width - columns * Math.round(COLUMN * density)) / 2));
    }

    /** Top, bottom, right. */
    private static int[] margins(View view) {
        if (view == null || !(view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return null;
        ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
        return new int[]{p.topMargin, p.bottomMargin, p.rightMargin};
    }

    private static boolean margins(View view, int[] to) {
        int[] now = margins(view);
        if (now == null || to == null || Arrays.equals(now, to)) return false;
        ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
        p.topMargin = to[0];
        p.bottomMargin = to[1];
        p.rightMargin = to[2];
        view.setLayoutParams(p);
        return true;
    }

    /** Labels were white, for the dark blur One UI puts behind them. */
    private void labels(ViewGroup group, int depth) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (icon != null && icon.isInstance(child)) {
                TextView text = (TextView) child;
                if (text.getCurrentTextColor() != ink) XposedHelpers.callMethod(text, "setCustomLabelColor", ink);
                // Not while One UI fades it.
                if (text.getCurrentTextColor() != ink && text.getCurrentTextColor() >>> 24 == 0xFF) text.setTextColor(ink);
                if (text.getShadowRadius() != 0) text.setShadowLayer(0, 0, 0, 0);
            } else if (depth < 3 && child instanceof ViewGroup) {
                labels((ViewGroup) child, depth + 1);
            }
        }
    }

    /** One UI's own drawer again, for the layouts this one doesn't cover. Whatever One UI has already changed itself stays. */
    private void release() {
        if (screen.getBackground() == sheet) screen.setBackground(null);
        if (holder != null) {
            holder.setClipBounds(null);
            fade(0);
        }
        if (row != null && holder != null) holder.removeView(row);
        row = null;
        rowSpace = 0;
        rowStyle = null;
        filled = 0;
        phase = REST;
        places.forEach((view, was) -> {
            if (Arrays.equals(spot(view), was[1])) put(view, was[0]);
        });
        places.clear();
        paddings.forEach((view, was) -> view.setPadding(was[0], was[1], was[2], was[3]));
        paddings.clear();
        if (list != null) {
            if (list.getPaddingTop() == ourTop) list.setPadding(list.getPaddingLeft(), stockTop, list.getPaddingRight(), stockEnd);
            XposedHelpers.callMethod(list, "markItemDecorInsetsDirty");
            list.requestLayout();
        }
        if (scrollerOurs != null && Arrays.equals(margins(scroller), scrollerOurs)) margins(scroller, scrollerWas);
        if (popupOurs != null && Arrays.equals(margins(popup), popupOurs)) margins(popup, popupWas);
        scrollerOurs = popupOurs = popupWas = null;
    }

    private void undress(ViewGroup group, int depth) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (icon != null && icon.isInstance(child)) {
                if (XposedHelpers.callMethod(child, "getCustomLabelColor") == null) continue;
                XposedHelpers.callMethod(child, "setCustomLabelColor", new Class<?>[]{Integer.class}, (Object) null);
                XposedHelpers.callMethod(child, "setItemStyle", XposedHelpers.callMethod(child, "getItemStyle"));
            } else if (depth < 3 && child instanceof ViewGroup) {
                undress((ViewGroup) child, depth + 1);
            }
        }
    }

    // ---- suggested apps

    /** Room the row takes above the first line of the list. */
    int space(View child) {
        if (!active || rowSpace == 0) return 0;
        int at = position(child);
        return at >= 0 && at < rowColumns ? rowSpace : 0;
    }

    private Method positionOf;

    private int position(View child) {
        try {
            if (positionOf == null) positionOf = Calls.find(list.getClass(), "getChildLayoutPosition", View.class);
            return (Integer) positionOf.invoke(list, child);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private int columns() {
        Object manager = XposedHelpers.callMethod(list, "getLayoutManager");
        return manager == null ? 0 : (Integer) XposedHelpers.callMethod(manager, "getSpanCount");
    }

    private boolean suggest(boolean atTop) {
        View first = null;
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = sample(list.getChildAt(i), 0);
            if (first == null || child != null && child.getClass() == icon) first = child != null ? child : first;
            if (first != null && first.getClass() == icon) break;
        }
        if (first == null || list.getChildAt(0).getHeight() == 0) return false;
        if (best.isEmpty()) count();
        Object style = XposedHelpers.callMethod(first, "getItemStyle");
        int columns = columns(), cell = list.getChildAt(0).getHeight();
        // Not while it can be seen, unless the row has to change size or shape anyway.
        boolean shown = row != null && screen.getAlpha() > 0 && !opening;
        opening = false;
        if (style.equals(rowStyle) && columns == rowColumns && cell == rowCell && (!stale || shown)) return false;
        // With nothing left to suggest the row goes, too.
        if (best.isEmpty() && row == null || columns == 0) return false;
        long now = SystemClock.uptimeMillis();
        if (row == null && filled != 0 && now - filled < 1000) return false;
        filled = now;
        stale = false;
        rowStyle = style;
        rowColumns = columns;
        rowCell = cell;
        List<SuggestedRow.App> apps = new ArrayList<>();
        Map<String, Object> known = items();
        for (String name : best) {
            SuggestedRow.App app = known.containsKey(name) && apps.size() < columns ? app(known.get(name)) : null;
            if (app != null) apps.add(app);
        }
        int wanted = apps.isEmpty() ? 0 : SuggestedRow.height(cell, density);
        if (apps.isEmpty()) {
            if (row != null) holder.removeView(row);
            row = null;
        } else {
            if (row == null) {
                row = new SuggestedRow(list, never);
                holder.addView(row, new FrameLayout.LayoutParams(list.getWidth(), wanted, Gravity.TOP | Gravity.LEFT));
            }
            ViewGroup.LayoutParams p = row.getLayoutParams();
            p.width = list.getWidth();
            p.height = wanted;
            row.setLayoutParams(p);
            int start = list.getPaddingLeft();
            row.fill(icon, style, apps, columns, start, list.getWidth() - start - list.getPaddingRight(), cell);
        }
        if (wanted != rowSpace) {
            rowSpace = wanted;
            XposedHelpers.callMethod(list, "markItemDecorInsetsDirty");
            if (atTop) XposedHelpers.callMethod(list, "scrollToPosition", 0);
            list.requestLayout();
        }
        return true;
    }

    private View sample(View view, int depth) {
        if (icon == null || view == null) return null;
        if (icon.isInstance(view)) return view;
        if (depth < 3 && view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                View found = sample(((ViewGroup) view).getChildAt(i), depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** Keeps the row above the list's first line. */
    private void follow() {
        if (row == null) return;
        View first = null;
        for (int i = 0; i < Math.min(list.getChildCount(), rowColumns) && first == null; i++) if (position(list.getChildAt(i)) == 0) first = list.getChildAt(i);
        float seen = Math.min(list.getAlpha(), bar.getAlpha());
        // One UI shrinks the list while its grid is being changed, and fades the search bar while apps are being picked.
        boolean show = first != null && list.getScaleX() == 1 && seen > 0;
        int visibility = show ? View.VISIBLE : View.INVISIBLE;
        if (row.getVisibility() != visibility) row.setVisibility(visibility);
        if (!show) return;
        row.line(Palette.alpha(soft, 0.5f));
        float y = list.getY() + first.getTop() + first.getTranslationY() - rowSpace;
        if (row.getTranslationY() != y) row.setTranslationY(y);
        if (row.getAlpha() != seen) row.setAlpha(seen);
    }

    private void count() {
        long now = SystemClock.uptimeMillis();
        if (counting || counted != 0 && now - counted < RECOUNT) return;
        if (list == null) collect();
        if (list == null) return;
        Map<String, Object> known = items();
        if (known.isEmpty()) return;
        counting = true;
        counted = now;
        List<String> names = new ArrayList<>(known.keySet());
        names.removeAll(hidden());
        COUNTER.execute(() -> {
            List<String> found = new ArrayList<>();
            Entry.guardOnce("suggested apps", () -> found.addAll(Usage.top(screen.getContext(), new HashSet<>(names), 8)));
            screen.post(() -> {
                counting = false;
                if (found.isEmpty() || found.equals(best)) return;
                best = found;
                stale = true;
                screen.invalidate();
            });
        });
    }

    // ---- apps someone doesn't want suggested, kept in One UI Home's own storage

    private static final String HIDDEN = "never_suggest";

    private SharedPreferences kept() { return screen.getContext().createDeviceProtectedStorageContext().getSharedPreferences("materialone_drawer", Context.MODE_PRIVATE); }

    private Set<String> hidden() { return new HashSet<>(kept().getStringSet(HIDDEN, Collections.emptySet())); }

    private final SuggestedRow.Never never = new SuggestedRow.Never() {
        @Override public void add(SuggestedRow.App app) {
            Set<String> all = hidden();
            all.add(app.component.getPackageName());
            kept().edit().putStringSet(HIDDEN, all).apply();
            best = new ArrayList<>(best);
            best.remove(app.component.getPackageName());
            again();
        }

        @Override public int count() { return hidden().size(); }

        @Override public void forget() {
            kept().edit().remove(HIDDEN).apply();
            again();
        }
    };

    /** Fills the row right away, even while it can be seen, and looks for the next best app. */
    private void again() {
        rowStyle = null;
        filled = 0;
        stale = true;
        counted = 0;
        count();
        screen.invalidate();
    }

    /** What's in the list and its folders, by package. */
    private Map<String, Object> items() {
        Map<String, Object> found = new HashMap<>();
        Object model = null;
        for (java.lang.reflect.Field f : list.getClass().getDeclaredFields()) {
            if (!f.getType().getSimpleName().equals("VerticalApplistViewModel")) continue;
            f.setAccessible(true);
            try {
                model = f.get(list);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        if (model == null) return found;
        for (java.lang.reflect.Field f : model.getClass().getDeclaredFields()) {
            if (!List.class.isAssignableFrom(f.getType())) continue;
            f.setAccessible(true);
            try {
                List<?> items = (List<?>) f.get(model);
                if (items == null) continue;
                for (Object item : new ArrayList<>(items)) {
                    if (!holdsItem(item)) break;
                    add(found, XposedHelpers.callMethod(item, "getItemInfo"));
                }
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        return found;
    }

    private static boolean holdsItem(Object item) {
        if (item == null) return false;
        try {
            item.getClass().getMethod("getItemInfo");
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static void add(Map<String, Object> found, Object item) {
        if (item == null) return;
        String kind = item.getClass().getSimpleName();
        if (kind.equals("FolderItem")) {
            for (Object child : new ArrayList<>(((Map<?, ?>) XposedHelpers.callMethod(item, "getChildren")).keySet())) add(found, child);
            return;
        }
        if (!kind.equals("AppItem")) return;
        Object key = XposedHelpers.callMethod(item, "getComponent");
        ComponentName component = (ComponentName) XposedHelpers.callMethod(key, "getComponentName");
        UserHandle user = (UserHandle) XposedHelpers.callMethod(key, "getUser");
        if (component != null && Process.myUserHandle().equals(user)) found.putIfAbsent(component.getPackageName(), item);
    }

    /** With One UI's own name and icon, since either can be changed in Theme Park or Home Up. */
    private SuggestedRow.App app(Object item) {
        Object key = XposedHelpers.callMethod(item, "getComponent");
        ComponentName component = (ComponentName) XposedHelpers.callMethod(key, "getComponentName");
        UserHandle user = (UserHandle) XposedHelpers.callMethod(key, "getUser");
        Object label = value(item, "getLabel");
        Drawable picture = (Drawable) value(item, "getIcon");
        if (picture == null) {
            Object supplier = value(item, "getSupplier");
            if (supplier instanceof java.util.function.Supplier) picture = (Drawable) ((java.util.function.Supplier<?>) supplier).get();
        }
        // One UI loads some icons only once they're needed, like the ones in folders.
        if (label == null || picture == null) {
            List<LauncherActivityInfo> same = screen.getContext().getSystemService(LauncherApps.class).getActivityList(component.getPackageName(), user);
            if (same.isEmpty()) return null;
            if (label == null) label = same.get(0).getLabel();
            if (picture == null) picture = same.get(0).getBadgedIcon(0);
        }
        return new SuggestedRow.App(label.toString(), copy(picture), component, user);
    }

    private static Object value(Object item, String getter) {
        Object live = XposedHelpers.callMethod(item, getter);
        return live == null ? null : XposedHelpers.callMethod(live, "getValue");
    }

    /** Two views can't share a drawable: each sets its size and listens to it. */
    private Drawable copy(Drawable d) {
        Drawable.ConstantState state = d.getConstantState();
        if (state != null) return state.newDrawable(res).mutate();
        int w = d.getIntrinsicWidth(), h = d.getIntrinsicHeight();
        if (w <= 0 || h <= 0) return d;
        Rect old = d.copyBounds();
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, w, h);
        d.draw(new Canvas(b));
        d.setBounds(old);
        return new BitmapDrawable(res, b);
    }

    // ---- movement

    /** One UI fades and scales the drawer. This slides it instead, from wherever it is when the direction changes. */
    void move(boolean in, float progress) {
        if (!active) return;
        float all = Math.max(1, screen.getHeight() - top);
        int now = in ? IN : OUT;
        if (phase != now) {
            begin = phase == REST ? 0 : Math.min(progress, 0.99f);
            from = phase == REST ? (in ? all : 0) : shift;
            opening |= phase == REST && in;
            phase = now;
        }
        float t = Math.max(0, Math.min(1, (progress - begin) / (1 - begin)));
        shift = from + ((in ? 0 : all) - from) * t;
        // At the ends One UI's own values are right: in place, or gone.
        if (progress >= 0.995f || !in && progress <= 0) {
            phase = REST;
            stale |= !in;
            return;
        }
        slide();
    }

    /** Data binding writes its own values right before the frame. */
    private void hold() {
        boolean plain = screen.getAlpha() == 1 && screen.getScaleX() == 1 && screen.getScaleY() == 1;
        if (plain && screen.getTranslationY() == shift) return;
        // Everything back at zero means One UI called the movement off.
        if (plain && screen.getTranslationY() == 0) phase = REST;
        else slide();
    }

    private void slide() {
        screen.setAlpha(1);
        screen.setScaleX(1);
        screen.setScaleY(1);
        screen.setTranslationY(shift);
    }
}

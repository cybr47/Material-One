package com.quinnobc.materialone.hook;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.draw.Motion;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;

import de.robv.android.xposed.XposedHelpers;

/**
 * The page dots, between the last row of apps and the dock.
 *
 * One UI hides its own as long as the search bar is on, so these are ours: drawn over the home screen, without a view in it. They come when you
 * swipe, follow your finger from page to page, and go again shortly after, as on a Pixel. There's a switch in our app to keep them.
 */
final class HomeDots {
    /** Whether they stay. Changed from our app while this runs. */
    static boolean keep;

    /** In dp: a dot, how much wider the page you're on is, and what's between two. */
    private static final float DOT = 6, MORE = 6, BETWEEN = 4;
    /** In milliseconds: how long they take to come and to go, and how long they wait before that. */
    private static final float COME = 83, GO = 167;
    private static final long STAY = 375;
    /** On the inner screen, from their middle to the search bar in dp. */
    private static final float ABOVE = 16.5f;
    private static final int REST = 128;

    private static boolean told;
    private static WeakReference<HomeDots> now = new WeakReference<>(null);

    private final View bar;
    private final Row row = new Row();
    private ViewGroup pot;
    private View pages, theirs;
    private Method dragging, next;
    private int at = Integer.MIN_VALUE, count;
    /** Another number of pages than before. */
    private boolean fresh;
    private long moved = -STAY, before;
    private float shown;

    HomeDots(View bar) {
        this.bar = bar;
        now = new WeakReference<>(this);
    }

    static void keep(boolean on) {
        if (keep == on) return;
        keep = on;
        HomeDots dots = now.get();
        if (dots != null) dots.bar.invalidate();
    }

    /** Before every frame of the home screen, so there's hardly anything to do while nothing moves. */
    void look() throws ReflectiveOperationException {
        if (!find()) return;
        int x = pages.getScrollX();
        boolean moves = at != Integer.MIN_VALUE && x != at, starts = at == Integer.MIN_VALUE;
        at = x;
        if (!moves && shown == 0 && !keep && !starts) return;
        long time = SystemClock.uptimeMillis();
        boolean held = (Boolean) dragging.invoke(pages);
        if (moves) moved = time;
        float alpha = free();
        count(((ViewGroup) pages).getChildCount());
        // Whatever is different the first time was like that before.
        if (moves || starts || keep || !row.still()) weigh(held, shown == 0 && !moves);
        boolean wanted = count > 1 && alpha > 0 && (keep || held && shown > 0 || time - moved < STAY);
        float gone = Math.min(32, time - before), was = shown;
        before = time;
        shown = Math.max(0, Math.min(1, shown + (wanted ? gone / COME : -gone / GO)));
        if (keep && starts) shown = wanted ? 1 : 0;
        float middle = middle();
        if (Float.isNaN(middle)) alpha = 0;
        if (row.step(pot, alpha * shown, middle, wanted && was == 0) || shown != (wanted ? 1 : 0)) pot.postInvalidateOnAnimation();
        else if (wanted && !keep) {
            pot.removeCallbacks(again);
            pot.postDelayed(again, STAY);
        }
    }

    private final Runnable again = () -> pot.invalidate();

    @SuppressLint("DiscouragedApi")
    private boolean find() {
        if (!(bar.getParent() instanceof ViewGroup)) return false;
        if (pot == bar.getParent()) return pages != null;
        done();
        pot = (ViewGroup) bar.getParent();
        pages = pot.findViewById(Ids.of(pot.getResources(), "id", "workspace_fast_recycler_view", HomeHooks.HOME));
        theirs = pot.findViewById(Ids.of(pot.getResources(), "id", "page_indicator_container", HomeHooks.HOME));
        at = Integer.MIN_VALUE;
        // The search bar is also in other places.
        if (!(pages instanceof ViewGroup)) {
            pages = null;
            return false;
        }
        dragging = XposedHelpers.findMethodExact(pages.getClass().getSuperclass(), "isDragging");
        next = XposedHelpers.findMethodExact(pages.getClass().getSuperclass(), "getNextPage");
        row.dp = pot.getResources().getDisplayMetrics().density;
        pot.getOverlay().add(row);
        return true;
    }

    /** The home screen is going away. */
    void done() {
        if (pot == null) return;
        pot.removeCallbacks(again);
        pot.getOverlay().remove(row);
        pot = null;
        pages = null;
    }

    private void count(int pages) {
        if (count == pages) return;
        count = pages;
        row.size(pages);
        fresh = true;
    }

    /** One UI hides the search bar while pages are being edited, with the app drawer open, and so on. */
    private float free() {
        if (!bar.isShown() || theirs != null && theirs.isShown() && seen(theirs)) return 0;
        return bar.getAlpha() * bar.getTransitionAlpha();
    }

    /** One UI can hide what's in it instead. */
    private static boolean seen(View view) {
        if (view.getVisibility() != View.VISIBLE || view.getAlpha() * view.getTransitionAlpha() < 0.02f) return false;
        if (!(view instanceof ViewGroup)) return true;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) if (seen(((ViewGroup) view).getChildAt(i))) return true;
        return false;
    }

    /** How much of each page is to be seen. When the finger is gone, only where it's going counts. */
    private void weigh(boolean held, boolean jump) throws ReflectiveOperationException {
        ViewGroup all = (ViewGroup) pages;
        int wide = all.getWidth(), left = all.getScrollX(), to = held || jump ? 0 : (Integer) next.invoke(pages);
        row.right = all.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        for (int i = 0; i < count; i++) {
            View page = all.getChildAt(i);
            if (page.getWidth() == 0 || wide == 0) continue;
            if (held || jump) {
                float from = page.getX() - left, seen = Math.min(from + page.getWidth(), wide) - Math.max(from, 0);
                float part = Math.max(0, Math.min(1, seen / page.getWidth()));
                row.weights[i].snap(part);
            } else {
                int together = Math.max(1, Math.round(wide / (float) page.getWidth())), after = Math.floorMod(i - to, count);
                float here = after < together ? 1 : 0;
                if (fresh) row.weights[i].snap(here);
                else row.weights[i].to(here);
            }
        }
        fresh = false;
    }

    /** From the top. */
    private float middle() {
        float ours = DockHooks.betweenAppsAndDock(bar, pot);
        if (!Float.isNaN(ours) || pot.getResources().getConfiguration().smallestScreenWidthDp < 600) return ours;
        return bar.getTop() > 0 ? bar.getTop() - ABOVE * row.dp : Float.NaN;
    }

    private static final class Row extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Motion[] weights = {};
        float dp = 1;
        boolean right;
        private float alpha, middle;
        private int color = Color.WHITE;

        void size(int pages) {
            weights = new Motion[pages];
            for (int i = 0; i < pages; i++) weights[i] = new Motion(0, 2200, 0.5f);
        }

        boolean still() {
            for (Motion each : weights) if (!each.settled()) return false;
            return true;
        }

        /** @return whether there's more to come */
        boolean step(View on, float alpha, float middle, boolean first) {
            boolean more = false, changes = alpha != this.alpha || middle != this.middle;
            for (Motion each : weights) {
                float was = each.value();
                more |= each.step();
                changes |= was != each.value();
            }
            this.alpha = alpha;
            this.middle = middle;
            int top = Math.round(middle), room = Math.round(DOT * dp);
            // What's outside of them doesn't get drawn again.
            setBounds(0, top - room, on.getWidth(), top + room);
            if (first) {
                // Pixel Launcher's are in the wallpaper's color. The other way is One UI's: black or white, whichever suits the wallpaper.
                android.content.res.Resources res = on.getResources();
                if (Overrides.exact) color = res.getColor(Palette.isNight(res) ? android.R.color.system_accent1_200 : android.R.color.system_accent1_600, null) | 0xFF000000;
                else color = Settings.System.getInt(on.getContext().getContentResolver(), "need_dark_font", 0) == 1 ? Color.BLACK : Color.WHITE;
                if (!told) Entry.log("page dots: " + weights.length + " pages, " + Math.round(middle) + " px from the top");
                told = true;
            }
            if (changes || first) invalidateSelf();
            return more;
        }

        @Override public void draw(Canvas canvas) {
            if (alpha <= 0) return;
            float all = -BETWEEN * dp;
            for (Motion each : weights) all += (DOT + BETWEEN + MORE * Math.max(0, each.value())) * dp;
            float x = getBounds().exactCenterX() - all / 2, r = DOT * dp / 2;
            for (int i = 0; i < weights.length; i++) {
                float here = Math.max(0, weights[right ? weights.length - 1 - i : i].value()), wide = (DOT + MORE * here) * dp;
                paint.setColor(color);
                paint.setAlpha(Math.round((REST + (255 - REST) * Math.min(1, here)) * Math.min(1, alpha)));
                canvas.drawRoundRect(x, middle - r, x + wide, middle + r, r, r, paint);
                x += wide + BETWEEN * dp;
            }
        }

        @Override public void setAlpha(int alpha) {}

        @Override public void setColorFilter(ColorFilter filter) {}

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}

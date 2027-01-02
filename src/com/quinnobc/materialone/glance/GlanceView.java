package com.quinnobc.materialone.glance;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.quinnobc.materialone.ui.Fonts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * At a Glance as it's on the home screen, and on the lock screen: one card at a time, more to the side, and dots under the words when there are.
 * Sizes and distances are a Pixel's. Only in a row that's too low for them does everything get smaller.
 */
public final class GlanceView extends FrameLayout {
    /** Told when someone starts or stops looking. */
    public interface Eyes { void on(GlanceView view, boolean seen); }

    /** Told when the words are held. */
    public interface Held { void on(GlanceView view); }

    /** In dp: from the top of the row to the line the title stands on, from there to the second line, and on to the middle of the dots. */
    private static final float TITLE = 29, WORDS = 29, DOTS = 21;
    /** What's below the dots' middle, and how far down the title goes where the row has room to spare. */
    private static final float FOOT = 5, LOWEST = 44;
    /** The second line's height, so it can be hit with a finger. */
    private static final float LINE = 28, DOT = 6, BETWEEN = 4;
    /**
     * On the lock screen, in dp from the top: the line that a single line stands on, the one that the first of two does, the second one, and the
     * middle of the dots. The icon starts at {@link #START}, and so do words without one.
     */
    private static final float ALONE = 30.4f, ABOVE = 27, UNDER = 57.6f, MARKS = 71;
    public static final float HIGH = 90, MIDDLE = 24, START = 32.4f;

    private static final TimeInterpolator SETTLE = new PathInterpolator(0.2f, 0, 0, 1);

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Eyes eyes;
    private final boolean lock;
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<View> pages = new ArrayList<>();
    private final int slop;
    /** Room on both sides, so it's in line with the icons below. */
    private int edge;
    private List<Card> cards = Collections.emptyList();
    /** What came in while someone was swiping. */
    private List<Card> later;
    private boolean laterDark;
    /** While open, nobody knows yet whose touch it is. */
    private boolean dark, seen, dragging, pressed, open, rare;
    private float pressX, pressY;
    private Held held;
    /** Which card is in the middle, with fractions while it moves. */
    private float at;
    private float downX, downY, from, scale = 1, first = TITLE;
    private VelocityTracker speed;
    private ValueAnimator settle;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            boolean any = false;
            for (int i = 0; i < cards.size(); i++) {
                Card card = cards.get(i);
                if (card.count == 0) continue;
                any = true;
                TextView title = pages.get(i).findViewWithTag("title");
                CharSequence words = card.title(rare);
                if (title != null && !TextUtils.equals(title.getText(), words)) title.setText(words);
            }
            if (any && seen && !rare) main.postDelayed(this, 1000 - System.currentTimeMillis() % 1000 + 5);
        }
    };

    private final Runnable press = new Runnable() {
        @Override public void run() {
            if (!isPressable()) return;
            pressed = true;
            // Whatever was under the finger, or being swiped, isn't any more.
            long now = SystemClock.uptimeMillis();
            MotionEvent stop = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, pressX, pressY, 0);
            GlanceView.super.dispatchTouchEvent(stop);
            stop.recycle();
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            held.on(GlanceView.this);
        }
    };

    public GlanceView(Context context, Eyes eyes, boolean lock) {
        super(context);
        this.eyes = eyes;
        this.lock = lock;
        if (lock) edge = dp(START);
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        setWillNotDraw(false);
        setClipChildren(true);
    }

    public void held(Held held) { this.held = held; }

    private boolean isPressable() { return held != null && isAttachedToWindow() && !dragging; }

    /** Whether there's anything in it. */
    public boolean any() { return !cards.isEmpty(); }

    /** A finger is moving the cards. */
    public boolean dragged() { return dragging; }

    /** Always On Display is only drawn again once a minute. */
    public void rare(boolean on) {
        if (on == rare) return;
        rare = on;
        main.removeCallbacks(tick);
        if (seen) tick.run();
    }

    /** A minute is over. */
    public void refresh() {
        main.removeCallbacks(tick);
        if (seen) tick.run();
    }

    /** Where the words of the card in the middle are, with a bit around them. Next to them it's the home screen's. */
    public Rect words() {
        Rect out = new Rect();
        int i = Math.round(at);
        if (i < 0 || i >= pages.size()) return out;
        ViewGroup page = (ViewGroup) pages.get(i);
        for (int n = 0; n < page.getChildCount(); n++) {
            View each = page.getChildAt(n);
            if (each.getWidth() > 0) out.union(each.getLeft(), each.getTop(), each.getRight(), each.getBottom());
        }
        if (out.isEmpty()) return out;
        out.inset(-dp(8), -dp(6));
        if (!out.intersect(0, 0, getWidth(), getHeight())) out.setEmpty();
        return out;
    }

    /** Waits for a long press by itself, since the views in here come from other apps, too. */
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                main.removeCallbacks(press);
                pressed = false;
                pressX = e.getX();
                pressY = e.getY();
                boolean taken = super.dispatchTouchEvent(e);
                if (!isPressable() || !words().contains((int) pressX, (int) pressY)) return taken;
                main.postDelayed(press, ViewConfiguration.getLongPressTimeout());
                return true;
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(e.getX() - pressX, e.getY() - pressY) > slop) main.removeCallbacks(press);
                break;
            default:
                main.removeCallbacks(press);
        }
        // The menu is open, and this is the finger that opened it.
        if (pressed) return true;
        return super.dispatchTouchEvent(e);
    }

    public void inset(int px) {
        if (px == edge) return;
        edge = px;
        build();
    }

    /** Runs only when something is different. */
    public void show(List<Card> next, boolean darkText) {
        if (dragging || settle != null && settle.isRunning()) {
            later = next;
            laterDark = darkText;
            return;
        }
        later = null;
        boolean same = dark == darkText && next.size() == cards.size();
        for (int i = 0; same && i < next.size(); i++) same = next.get(i).same(cards.get(i));
        if (same) return;
        String first = cards.isEmpty() ? null : cards.get(0).key, here = cards.isEmpty() ? null : cards.get(Math.min(cards.size() - 1, Math.max(0, Math.round(at)))).key;
        int to = 0;
        // Something new in front gets shown. Otherwise stay on the card that was being read.
        if (!next.isEmpty() && next.get(0).key.equals(first)) for (int i = 0; i < next.size(); i++) if (next.get(i).key.equals(here)) to = i;
        boolean news = seen && first != null && !next.isEmpty() && !next.get(0).key.equals(here) && to == 0;
        View old = news && cards.get(Math.min(cards.size() - 1, Math.round(at))).view == null ? pages.get(Math.round(at)) : null;
        cards = next;
        dark = darkText;
        at = to;
        build();
        if (old != null) replace(old, pages.get(0));
    }

    /** The one that was there goes up and away, and the new one comes from below. */
    private void replace(View old, View now) {
        float way = dp(24);
        getOverlay().add(old);
        old.animate().translationY(-way).alpha(0).setDuration(200).withEndAction(() -> getOverlay().remove(old)).start();
        now.setTranslationY(way);
        now.setAlpha(0);
        now.animate().translationY(0).alpha(1).setStartDelay(80).setDuration(350).setInterpolator(SETTLE).start();
    }

    private void build() {
        removeAllViews();
        pages.clear();
        for (Card card : cards) {
            View page = card.view != null ? hold(card.view) : page(card);
            pages.add(page);
            addView(page, new LayoutParams(-1, -1));
        }
        place();
        main.removeCallbacks(tick);
        if (seen) tick.run();
    }

    private View hold(View view) {
        if (view.getParent() instanceof ViewGroup) ((ViewGroup) view.getParent()).removeView(view);
        FrameLayout box = new FrameLayout(getContext());
        box.setPaddingRelative(edge, 0, 0, 0);
        box.addView(view, new LayoutParams(-1, -1, Gravity.CENTER_VERTICAL));
        return box;
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private int ink() { return dark ? 0xDE000000 : 0xFFFFFFFF; }

    /** Only an icon and a few words next to it, like a timer on the lock screen. */
    private View line(Card card) {
        LinearLayout page = new LinearLayout(getContext());
        page.setGravity(Gravity.TOP);
        TextView title = text(card.title(rare), 18, 500);
        title.setTag("title");
        title.measure(0, 0);
        int top = dp(ALONE) - title.getBaseline(), size = dp(20);
        page.setPaddingRelative(edge, 0, dp(START), 0);
        Card.Bit bit = card.bits.isEmpty() ? null : card.bits.get(0);
        if (bit != null && bit.icon != null) {
            ImageView icon = icon(bit);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(size, size);
            p.topMargin = dp(MIDDLE) - size / 2;
            p.setMarginEnd(dp(6.6f));
            page.addView(icon, p);
            if (card.tap != null) icon.setOnClickListener(card.tap);
        }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.topMargin = top;
        page.addView(title, p);
        if (card.tap != null) title.setOnClickListener(card.tap);
        return page;
    }

    private ImageView icon(Card.Bit bit) {
        ImageView icon = new ImageView(getContext());
        icon.setImageDrawable(bit.icon);
        if (bit.tint) icon.setImageTintList(android.content.res.ColorStateList.valueOf(ink()));
        return icon;
    }

    private View page(Card card) {
        if (lock && (card.count != 0 || card.bits.isEmpty())) return line(card);
        float stands = lock ? ABOVE : first * scale, under = lock ? UNDER : (first + WORDS) * scale;
        LinearLayout page = new LinearLayout(getContext());
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.START | Gravity.TOP);
        TextView title = text(card.title(rare), 18 * scale, 500);
        title.setTag("title");
        // The end is the part that counts: "Design review … in 25 min".
        if (card.key.startsWith("event")) title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        page.addView(title, new LinearLayout.LayoutParams(-2, -2));
        // Both lines are placed by the line they stand on, whichever font it is.
        TextView small = text("0", 14 * scale, 500);
        title.measure(0, 0);
        small.measure(0, 0);
        int line = dp(LINE * scale), top = Math.max(0, dp(stands) - title.getBaseline()), second = dp(under) - small.getBaseline() - (line - small.getMeasuredHeight()) / 2;
        page.setPaddingRelative(edge, top, dp(10 * scale), 0);
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < card.bits.size(); i++) {
            Card.Bit bit = card.bits.get(i);
            LinearLayout one = new LinearLayout(getContext());
            one.setGravity(Gravity.CENTER_VERTICAL);
            one.setPadding(0, 0, dp(12 * scale), 0);
            if (bit.icon != null) {
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(20 * scale), dp(20 * scale));
                p.setMarginEnd(dp(6 * scale));
                one.addView(icon(bit), p);
            }
            if (!TextUtils.isEmpty(bit.words)) one.addView(text(bit.words, 14 * scale, 500), new LinearLayout.LayoutParams(-2, -2));
            if (bit.tap != null) one.setOnClickListener(bit.tap);
            // The first one gives way when it gets tight. The weather after it stays whole.
            row.addView(one, i == 0 && card.bits.size() > 1 ? new Giving() : new LinearLayout.LayoutParams(-2, -1));
        }
        if (row.getChildCount() > 0) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, line);
            p.topMargin = second - top - title.getMeasuredHeight();
            page.addView(row, p);
        }
        if (card.tap != null) {
            // Next to the words, the lock screen is there to be unlocked.
            if (!lock) page.setOnClickListener(card.tap);
            title.setOnClickListener(card.tap);
        }
        return page;
    }

    private static final class Giving extends LinearLayout.LayoutParams {
        Giving() { super(-2, -1, 1); }
    }

    private TextView text(CharSequence words, float sp, int weight) {
        TextView v = new TextView(getContext());
        v.setText(words);
        v.setSingleLine();
        v.setEllipsize(TextUtils.TruncateAt.END);
        // Everything on the lock screen has its place, and larger words would run into what's next to them.
        v.setTextSize(lock ? TypedValue.COMPLEX_UNIT_DIP : TypedValue.COMPLEX_UNIT_SP, sp);
        v.setTextColor(ink());
        v.setTypeface(Fonts.face(weight));
        v.setLetterSpacing(0.01f);
        v.setIncludeFontPadding(false);
        // Like the labels under the icons, so it can be read on any wallpaper.
        if (!dark) v.setShadowLayer(dp(2), 0, dp(0.5f), 0x80000000);
        return v;
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (lock) {
            place();
            return;
        }
        float under = WORDS + DOTS + FOOT, now = Math.max(0.7f, Math.min(1, h / (float) dp(TITLE + under)));
        float start = Math.max(TITLE, Math.min(LOWEST, h * 100f / dp(100 * now) - under));
        if (Math.abs(now - scale) > 0.01f || Math.abs(start - first) > 0.5f) {
            scale = now;
            first = start;
            // Not in the middle of a layout.
            post(this::build);
        } else {
            place();
        }
    }

    // ---- moving between cards

    private void place() {
        for (int i = 0; i < pages.size(); i++) {
            View page = pages.get(i);
            float off = i - at;
            page.setTranslationX(off * getWidth());
            page.setAlpha(Math.max(0, 1 - Math.abs(off) * 0.6f));
            page.setVisibility(Math.abs(off) < 1 ? VISIBLE : INVISIBLE);
        }
        invalidate();
    }

    /** There's a card that way, so the home screen shouldn't take the swipe. */
    private boolean goes(float dx) { return dx < 0 ? at < cards.size() - 1 : at > 0; }

    /**
     * The home screen's pages start to move after the very same distance as these cards, and as the parent they'd be asked
     * first. So nobody else may take the finger until it's clear which way it goes.
     */
    private void mine(boolean yes) {
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(yes);
    }

    /** Someone's holding an empty part of the row. One UI's edit mode is about to open, and has to get the finger. */
    private final Runnable leave = () -> {
        if (!open) return;
        open = false;
        mine(false);
    };

    private boolean follow(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                // A finger on moving cards holds them.
                dragging = at != Math.round(at);
                if (settle != null) settle.cancel();
                open = !dragging;
                mine(true);
                main.removeCallbacks(leave);
                if (held == null || !words().contains((int) downX, (int) downY)) main.postDelayed(leave, ViewConfiguration.getLongPressTimeout() * 3L / 4);
                from = at;
                if (speed != null) speed.recycle();
                speed = VelocityTracker.obtain();
                speed.addMovement(e);
                return dragging;
            case MotionEvent.ACTION_MOVE:
                if (speed != null) speed.addMovement(e);
                float dx = e.getX() - downX, dy = e.getY() - downY;
                if (open && Math.hypot(dx, dy) > slop) {
                    open = false;
                    if (Math.abs(dx) > Math.abs(dy) * 1.2f && goes(dx)) {
                        dragging = true;
                        downX = e.getX();
                        dx = 0;
                        // One UI Home waits for a long press, and would no longer see that the finger has moved.
                        for (ViewParent parent = getParent(); parent instanceof View; parent = parent.getParent()) ((View) parent).cancelLongPress();
                    } else {
                        // Up, down, or no card that way: the home screen's.
                        mine(false);
                    }
                }
                if (dragging && getWidth() > 0) {
                    at = Math.max(0, Math.min(cards.size() - 1, from - dx / getWidth()));
                    place();
                }
                return dragging;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                main.removeCallbacks(leave);
                boolean was = dragging;
                dragging = open = false;
                if (was) {
                    float v = 0;
                    if (speed != null) {
                        speed.computeCurrentVelocity(1000);
                        v = speed.getXVelocity();
                    }
                    int to = Math.abs(v) > dp(300) ? (int) (v < 0 ? Math.ceil(at) : Math.floor(at)) : Math.round(at);
                    slide(Math.max(0, Math.min(cards.size() - 1, to)));
                }
                if (speed != null) speed.recycle();
                speed = null;
                return was;
            default:
                return dragging;
        }
    }

    private void slide(int to) {
        settle = ValueAnimator.ofFloat(at, to);
        settle.setDuration(250);
        settle.setInterpolator(SETTLE);
        settle.addUpdateListener(a -> {
            at = (Float) a.getAnimatedValue();
            place();
        });
        settle.addListener(new AnimatorListenerAdapter() {
            private boolean held;

            @Override public void onAnimationCancel(Animator a) { held = true; }

            @Override public void onAnimationEnd(Animator a) {
                if (settle == a) settle = null;
                if (held) return;
                at = to;
                place();
                List<Card> next = later;
                if (next != null) show(next, laterDark);
            }
        });
        settle.start();
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) { return cards.size() > 1 && follow(e); }

    @SuppressWarnings("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (cards.size() < 2) return super.onTouchEvent(e);
        follow(e);
        return true;
    }

    @Override public boolean canScrollHorizontally(int direction) { return direction > 0 ? at < cards.size() - 1 : at > 0; }

    // ---- dots

    @Override protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        int n = cards.size();
        if (n < 2) return;
        float size = dp(DOT) * scale, x = edge + dp(1) * scale, y = (lock ? dp(MARKS) : dp(first + WORDS + DOTS) * scale) - size / 2;
        for (int i = 0; i < n; i++) {
            // The one you're on is twice as long.
            float near = Math.max(0, 1 - Math.abs(i - at)), wide = size * (1 + near);
            dot.setColor(ink());
            dot.setAlpha(Math.round((dark ? 0xDE : 0xFF) * (0.5f + 0.5f * near)));
            canvas.drawRoundRect(x, y, x + wide, y + size, size / 2, size / 2, dot);
            x += wide + dp(BETWEEN) * scale;
        }
    }

    // ---- only while someone's looking

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        look(visible && isAttachedToWindow());
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        look(isShown());
    }

    @Override protected void onDetachedFromWindow() {
        main.removeCallbacks(press);
        main.removeCallbacks(leave);
        look(false);
        if (settle != null) settle.cancel();
        at = Math.round(at);
        dragging = open = false;
        super.onDetachedFromWindow();
    }

    private void look(boolean now) {
        if (now == seen) return;
        seen = now;
        main.removeCallbacks(tick);
        if (now) tick.run();
        eyes.on(this, now);
    }
}

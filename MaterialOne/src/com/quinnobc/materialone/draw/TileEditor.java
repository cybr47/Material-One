package com.quinnobc.materialone.draw;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.TopPlan;
import com.quinnobc.materialone.ui.Fonts;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Where the tiles above the notifications are picked, sorted and made wide or small: the two rows as they'll look, with everything else that's there below them.
 *
 * It only knows names and icons. Whoever shows it asks for the result.
 */
public final class TileEditor extends LinearLayout {
    public static final class Item {
        public final String spec;
        public final CharSequence label;
        public final Drawable icon;
        /** One UI's icons have a wide margin in the picture itself. Those from apps don't. */
        final boolean margin;

        public Item(String spec, CharSequence label, Drawable icon, boolean margin) {
            this.spec = spec;
            this.label = label == null ? "" : label.toString().replace("-\n", "").replace('\n', ' ').trim();
            this.icon = icon;
            this.margin = margin;
        }
    }

    public interface Look extends TopTile.Colors {
        int sheet();

        int text();

        int faint();
    }

    private static final float SIDE = 16, NAMES = 40, UNDER = 34, BADGE = 24, OUT = 5;
    private static final PathInterpolator MOVE = new PathInterpolator(0.2f, 0, 0, 1);

    private final float dp;
    private final Look look;
    private final Board board;
    private final ScrollView scroll;
    private List<String> usual = new ArrayList<>();
    private String before;

    /** @param done closes it. What has been changed is asked for with {@link #changed}. */
    public TileEditor(Context context, Look look, float corner, Runnable done) {
        super(context);
        this.look = look;
        dp = getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);
        GradientDrawable sheet = new GradientDrawable();
        sheet.setColor(look.sheet() | 0xFF000000);
        sheet.setCornerRadius(corner * dp);
        setBackground(sheet);
        setClipToOutline(corner > 0);
        setClickable(true);

        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(px(SIDE + 4), px(12), px(SIDE), px(8));
        TextView title = text(22, 500, look.text());
        title.setText("Edit tiles");
        title.setAccessibilityHeading(true);
        top.addView(title, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        top.addView(button("Reset", look.box(), look.offInk(), view -> reset()), new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(40)));
        LayoutParams last = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, px(40));
        last.setMarginStart(px(8));
        top.addView(button("Done", look.on(), look.onInk(), view -> done.run()), last);
        addView(top);

        TextView hint = text(14, 400, look.faint());
        hint.setText("Tap a tile to make it wide or small. Hold and drag to move it.");
        hint.setPadding(px(SIDE + 4), 0, px(SIDE + 4), px(12));
        addView(hint);

        board = new Board(context);
        scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setVerticalFadingEdgeEnabled(true);
        scroll.setFadingEdgeLength(px(12));
        scroll.addView(board, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        addView(scroll, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
    }

    private int px(float value) { return Math.round(value * dp); }

    private TextView text(float sp, int weight, int color) {
        TextView view = new TextView(getContext());
        view.setTextSize(sp);
        view.setTypeface(Fonts.face(weight));
        view.setTextColor(color);
        return view;
    }

    private TextView button(String words, int fill, int ink, OnClickListener click) {
        TextView view = text(14, 500, ink);
        view.setText(words);
        view.setGravity(Gravity.CENTER);
        view.setPadding(px(18), 0, px(18), 0);
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(fill);
        pill.setCornerRadius(px(20));
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(Palette.alpha(ink, 0.16f)), pill, null));
        view.setOnClickListener(click);
        view.setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.Button");
            }
        });
        return view;
    }

    // ---- what goes in and what comes out

    /** @param usual the ones to go back to */
    public void now(List<Item> tiles, Set<String> wide, List<String> usual) {
        board.on.clear();
        for (Item each : tiles) board.on.add(board.cell(each, wide.contains(each.spec), true));
        this.usual = new ArrayList<>(usual);
        before = state();
        board.arrange(false);
    }

    /** They take a moment to find, so they come later. */
    public void rest(List<Item> tiles) {
        for (Cell each : board.off) board.removeView(each);
        board.off.clear();
        Set<String> there = new HashSet<>();
        for (Cell each : board.on) there.add(each.item.spec);
        for (Item each : tiles) if (there.add(each.spec)) board.off.add(board.cell(each, false, false));
        board.arrange(false);
    }

    private String state() { return order() + " " + new java.util.TreeSet<>(wide()); }

    public boolean changed() { return before != null && !before.equals(state()); }

    public List<String> order() {
        List<String> out = new ArrayList<>();
        for (Cell each : board.on) out.add(each.item.spec);
        return out;
    }

    public Set<String> wide() {
        Set<String> out = new HashSet<>();
        for (Cell each : board.on) if (each.wide) out.add(each.item.spec);
        return out;
    }

    private void reset() {
        List<Cell> all = new ArrayList<>(board.on), next = new ArrayList<>();
        all.addAll(board.off);
        for (String spec : usual) for (Cell each : all) if (each.item.spec.equals(spec)) next.add(each);
        if (next.isEmpty()) return;
        List<String> specs = new ArrayList<>();
        for (Cell each : next) specs.add(each.item.spec);
        Set<String> wide = TopPlan.usual(specs);
        board.on.clear();
        for (String spec : TopPlan.usualOrder(specs, wide)) for (Cell each : next) if (each.item.spec.equals(spec)) board.on.add(each);
        all.removeAll(board.on);
        board.off.clear();
        board.off.addAll(all);
        for (Cell each : board.on) each.size(wide.contains(each.item.spec));
        for (Cell each : board.off) each.size(false);
        board.arrange(true);
    }

    // ---- the tiles

    /** One tile. In the lower half its name is under it. */
    private final class Cell extends View {
        final Item item;
        final TopTile tile = new TopTile(dp, getResources().getConfiguration().fontScale, true, look);
        final Drawable icon, sign = Symbol.of(getContext(), "remove"), plus = Symbol.of(getContext(), "add");
        boolean wide, on;
        /** While it changes: how wide the tile is drawn, and how much of its name is under it. */
        float width, under;
        private ValueAnimator grow;
        private StaticLayout name;
        private final TextPaint pen = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);

        Cell(Context context, Item item, boolean wide, boolean on) {
            super(context);
            this.item = item;
            this.wide = wide;
            this.on = on;
            under = on ? 0 : 1;
            Drawable own = item.icon;
            if (own != null && own.getConstantState() != null) own = own.getConstantState().newDrawable(getResources()).mutate();
            icon = own;
            tile.set(TopTile.OFF, item.label, null);
            tile.size(wide, false);
            pen.setTextSize(12 * dp * Math.min(1.3f, getResources().getConfiguration().fontScale));
            pen.setTypeface(Fonts.face(500));
            pen.setColor(look.text());
            setOnClickListener(view -> tapped());
            setFocusable(true);
        }

        private void tapped() {
            if (!on) {
                board.add(this);
                return;
            }
            size(!wide);
            board.arrange(true);
            announceForAccessibility(wide ? "Wide" : "Small");
        }

        void size(boolean wide) { this.wide = wide; }

        void set(boolean on) {
            this.on = on;
            describe();
        }

        void describe() { setContentDescription(item.label + (on ? wide ? ", wide" : ", small" : ", not in use")); }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.Button");
            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, on ? wide ? "make it small" : "make it wide" : "add it"));
            if (!on) return;
            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(REMOVE, "Remove"));
            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(EARLIER, "Move forward"));
            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(LATER, "Move back"));
        }

        @Override public boolean performAccessibilityAction(int action, Bundle arguments) {
            if (on && action == REMOVE) board.drop(this);
            else if (on && (action == EARLIER || action == LATER)) board.move(this, board.on.indexOf(this) + (action == LATER ? 1 : -1));
            else return super.performAccessibilityAction(action, arguments);
            return true;
        }

        /** From how it's drawn now to how it should be. */
        void settle(float to, boolean move) {
            float from = width, had = under, will = on ? 0 : 1;
            if (grow != null) grow.cancel();
            if (!move || from <= 0 || from == to && had == will) {
                width = to;
                under = will;
                tile.size(wide, false);
                invalidate();
                return;
            }
            // Its name appears once there's room for it, and goes before there isn't.
            if (!wide) tile.size(false, false);
            grow = ValueAnimator.ofFloat(0, 1).setDuration(300);
            grow.setInterpolator(MOVE);
            grow.addUpdateListener(animation -> {
                float t = (Float) animation.getAnimatedValue();
                width = from + (to - from) * t;
                under = had + (will - had) * t;
                if (wide && t > 0.6f) tile.size(true, false);
                invalidate();
            });
            grow.start();
        }

        @Override protected void drawableStateChanged() {
            super.drawableStateChanged();
            if (tile != null && tile.setState(getDrawableState())) invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            boolean mirror = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            int w = Math.round(width), h = px(TopTile.TALL), x = mirror ? getWidth() - px(OUT) - w : px(OUT), y = px(OUT);
            tile.setLayoutDirection(getLayoutDirection());
            tile.setBounds(x, y, x + w, y + h);
            tile.draw(canvas);
            if (icon != null) {
                float half = (item.margin ? 44 : 24) * dp / 2, middle = TopTile.icon(wide, w / dp) * dp, cx = mirror ? x + w - (wide ? middle : w / 2f) : x + (wide ? middle : w / 2f), cy = y + h / 2f;
                // On its way from one to the other the icon goes along with the tile's edge.
                icon.setBounds(Math.round(cx - half), Math.round(cy - half), Math.round(cx + half), Math.round(cy + half));
                icon.setTint(look.offInk());
                icon.draw(canvas);
            }
            if (under > 0.02f) {
                if (name == null || name.getWidth() != w && under == 1) name = StaticLayout.Builder.obtain(item.label, 0, item.label.length(), pen, Math.max(1, w)).setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build();
                canvas.save();
                canvas.translate(x + (w - name.getWidth()) / 2f, y + h + px(6));
                pen.setColor(Palette.alpha(look.text(), under));
                name.draw(canvas);
                canvas.restore();
            }
            // The badge sits on the corner.
            float r = BADGE / 2 * dp, bx = mirror ? x + r - px(OUT) + 1 : x + w - r + px(OUT) - 1, by = y + r - px(OUT) + 1;
            fill.setColor(look.sheet() | 0xFF000000);
            canvas.drawCircle(bx, by, r, fill);
            fill.setColor(look.on());
            canvas.drawCircle(bx, by, r - 2 * dp, fill);
            Drawable mark = on ? sign : plus;
            int side = Math.round(7 * dp);
            mark.setTint(look.onInk());
            mark.setBounds(Math.round(bx) - side, Math.round(by) - side, Math.round(bx) + side, Math.round(by) + side);
            mark.draw(canvas);
        }

        /** The badge is small, so anything near the corner counts. */
        boolean onBadge(float px, float py) {
            boolean mirror = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            float fromEnd = mirror ? px : getWidth() - px;
            return on && fromEnd < 34 * dp && py < 34 * dp;
        }
    }

    private static final int REMOVE = 0x7d0b0011, EARLIER = 0x7d0b0012, LATER = 0x7d0b0013;

    /** Both halves. Finds the place for each tile and moves them there. */
    private final class Board extends ViewGroup {
        final List<Cell> on = new ArrayList<>(), off = new ArrayList<>();
        private final Paint empty = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextView more, inner;
        private boolean animate;
        private float cell;
        private int[] places = {};
        private int foot;
        private Cell held;
        private float heldX, heldY, downX, downY, grabX, grabY;
        private boolean badge;
        private final Runnable hold = this::grab, creep = this::creep;

        Board(Context context) {
            super(context);
            setWillNotDraw(false);
            setClipChildren(false);
            empty.setStyle(Paint.Style.STROKE);
            empty.setStrokeWidth(1.5f * dp);
            empty.setColor(Palette.alpha(look.faint(), 0.35f));
            more = text(14, 500, look.text());
            more.setText("Tap to add");
            more.setAccessibilityHeading(true);
            inner = text(12, 500, look.faint());
            inner.setText("Only on the inner screen");
            addView(more);
            addView(inner);
        }

        Cell cell(Item item, boolean wide, boolean on) {
            Cell made = new Cell(getContext(), item, wide, on);
            made.describe();
            addView(made);
            return made;
        }

        void arrange(boolean move) {
            for (Cell each : on) each.set(true);
            for (Cell each : off) each.set(false);
            animate = move;
            requestLayout();
            invalidate();
        }

        private boolean fits(List<Cell> cells) {
            boolean[] wide = new boolean[cells.size()];
            for (int i = 0; i < wide.length; i++) wide[i] = cells.get(i).wide;
            for (int each : TopPlan.places(wide, TopPlan.COLUMNS, TopPlan.MORE_ROWS)) if (each < 0) return false;
            return true;
        }

        void add(Cell each) {
            List<Cell> all = new ArrayList<>(on);
            all.add(each);
            if (!fits(all)) {
                Toast.makeText(getContext(), "There's no room for more. Remove a tile or make one small.", Toast.LENGTH_SHORT).show();
                return;
            }
            off.remove(each);
            on.add(each);
            arrange(true);
            announceForAccessibility(each.item.label + " added");
        }

        void drop(Cell each) {
            if (on.size() < 2) return;
            on.remove(each);
            each.size(false);
            off.add(0, each);
            arrange(true);
            announceForAccessibility(each.item.label + " removed");
        }

        void move(Cell each, int to) {
            if (to < 0 || to >= on.size()) return;
            on.remove(each);
            on.add(to, each);
            arrange(true);
        }

        private float rowTop(int row) { return (OUT + row * (TopTile.TALL + TopTile.GAP) + (row >= TopPlan.ROWS ? 28 : 0)) * dp; }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            cell = (width - 2 * SIDE * dp - (TopPlan.COLUMNS - 1) * TopTile.GAP * dp) / TopPlan.COLUMNS;
            boolean[] wide = new boolean[on.size()];
            for (int i = 0; i < wide.length; i++) wide[i] = on.get(i).wide;
            places = TopPlan.places(wide, TopPlan.COLUMNS, TopPlan.MORE_ROWS);
            // Made wide with no room left: the last ones have to go back to small.
            for (int i = on.size() - 1; i >= 0 && last(places) < 0; i--) {
                if (!on.get(i).wide) continue;
                on.get(i).size(false);
                wide[i] = false;
                places = TopPlan.places(wide, TopPlan.COLUMNS, TopPlan.MORE_ROWS);
            }
            int rows = Math.max(TopPlan.ROWS, TopPlan.rows(places, TopPlan.COLUMNS));
            foot = Math.round(rowTop(rows) + 12 * dp);
            int free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            more.measure(free, free);
            inner.measure(free, free);
            for (int i = 0; i < on.size(); i++) measure(on.get(i), wide[i], TopTile.TALL);
            for (Cell each : off) measure(each, false, TopTile.TALL + NAMES);
            int down = (off.size() + TopPlan.COLUMNS - 1) / TopPlan.COLUMNS;
            setMeasuredDimension(width, Math.round(foot + 32 * dp + down * (TopTile.TALL + NAMES + TopTile.GAP) * dp + 24 * dp));
        }

        private int last(int[] places) {
            int out = 0;
            for (int each : places) out = Math.min(out, each);
            return out;
        }

        private float wide(boolean wide) { return wide ? 2 * cell + TopTile.GAP * dp : cell; }

        private void measure(Cell each, boolean wide, float tall) {
            each.measure(MeasureSpec.makeMeasureSpec(Math.round(wide(wide)) + 2 * px(OUT), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(px(tall) + 2 * px(OUT), MeasureSpec.EXACTLY));
        }

        private float left(int column) { return (SIDE - OUT) * dp + column * (cell + TopTile.GAP * dp); }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            for (int i = 0; i < on.size(); i++) if (places[i] >= 0) put(on.get(i), left(places[i] % TopPlan.COLUMNS), rowTop(places[i] / TopPlan.COLUMNS) - px(OUT));
            float under = foot + 32 * dp;
            for (int i = 0; i < off.size(); i++) put(off.get(i), left(i % TopPlan.COLUMNS), under + i / TopPlan.COLUMNS * (TopTile.TALL + NAMES + TopTile.GAP) * dp - px(OUT));
            label(more, foot);
            boolean third = TopPlan.rows(places, TopPlan.COLUMNS) > TopPlan.ROWS;
            inner.setVisibility(third ? VISIBLE : INVISIBLE);
            label(inner, Math.round(rowTop(TopPlan.ROWS) - 24 * dp));
            animate = false;
        }

        private void label(View view, int top) {
            int left = px(SIDE + 4), w = view.getMeasuredWidth();
            if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) left = getWidth() - left - w;
            view.layout(left, top, left + w, top + view.getMeasuredHeight());
        }

        private void put(Cell each, float x, float y) {
            int w = each.getMeasuredWidth(), left = Math.round(getLayoutDirection() == LAYOUT_DIRECTION_RTL ? getWidth() - x - w : x), top = Math.round(y);
            boolean known = each.width > 0;
            float fromX = each.getLeft() + each.getTranslationX(), fromY = each.getTop() + each.getTranslationY();
            each.layout(left, top, left + w, top + each.getMeasuredHeight());
            each.settle(wide(each.wide), animate && known);
            if (each == held) {
                follow();
                return;
            }
            if (animate && known && (fromX != left || fromY != top)) {
                each.setTranslationX(fromX - left);
                each.setTranslationY(fromY - top);
                each.animate().translationX(0).translationY(0).setDuration(300).setInterpolator(MOVE).start();
            } else if (!animate) {
                each.animate().cancel();
                each.setTranslationX(0);
                each.setTranslationY(0);
            }
        }

        /** The cover screen's two rows, where there's nothing yet. */
        @Override protected void onDraw(Canvas canvas) {
            boolean[] taken = new boolean[TopPlan.COLUMNS * TopPlan.ROWS + 1];
            for (int i = 0; i < places.length; i++) {
                if (places[i] < 0 || places[i] >= TopPlan.COLUMNS * TopPlan.ROWS) continue;
                taken[places[i]] = true;
                if (i < on.size() && on.get(i).wide) taken[places[i] + 1] = true;
            }
            boolean mirror = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            for (int at = 0; at < taken.length - 1; at++) {
                if (taken[at]) continue;
                float x = left(at % TopPlan.COLUMNS) + OUT * dp, y = rowTop(at / TopPlan.COLUMNS), tall = TopTile.TALL * dp;
                if (mirror) x = getWidth() - x - cell;
                canvas.drawRoundRect(x + dp, y + dp, x + cell - dp, y + tall - dp, tall / 2, tall / 2, empty);
            }
        }

        // ---- moving them

        private Cell at(float x, float y) {
            for (Cell each : on) if (x >= each.getLeft() && x < each.getRight() && y >= each.getTop() && y < each.getBottom()) return each;
            return null;
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent event) {
            float x = event.getX(), y = event.getY();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = heldX = x;
                    downY = heldY = y;
                    removeCallbacks(hold);
                    Cell under = at(x, y);
                    badge = under != null && under.onBadge(x - under.getLeft(), y - under.getTop());
                    if (badge) return true;
                    if (under != null) postDelayed(hold, android.view.ViewConfiguration.getLongPressTimeout());
                    return false;
                case MotionEvent.ACTION_MOVE:
                    heldX = x;
                    heldY = y;
                    if (held == null && Math.hypot(x - downX, y - downY) > 10 * dp) removeCallbacks(hold);
                    return held != null;
                default:
                    removeCallbacks(hold);
                    boolean had = held != null;
                    release();
                    return had;
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            heldX = event.getX();
            heldY = event.getY();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: return badge;
                case MotionEvent.ACTION_MOVE:
                    if (badge && Math.hypot(heldX - downX, heldY - downY) > 16 * dp) badge = false;
                    if (held != null) {
                        follow();
                        sort();
                        removeCallbacks(creep);
                        post(creep);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (badge) {
                        Cell under = at(downX, downY);
                        if (under != null) drop(under);
                    }
                    // and let go
                default:
                    badge = false;
                    release();
                    return true;
            }
        }

        private void grab() {
            Cell under = at(downX, downY);
            if (under == null) return;
            held = under;
            grabX = downX - held.getLeft();
            grabY = downY - held.getTop();
            held.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            held.bringToFront();
            held.setPressed(false);
            held.cancelPendingInputEvents();
            held.animate().cancel();
            held.animate().scaleX(1.06f).scaleY(1.06f).setDuration(150).start();
            // Only the page around this has to stand still. This still wants to see every touch.
            getParent().requestDisallowInterceptTouchEvent(true);
            // What the tile under the finger has got so far is not a tap anymore.
            MotionEvent cancel = MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, 0, 0, 0);
            held.dispatchTouchEvent(cancel);
            cancel.recycle();
            follow();
        }

        private void follow() {
            if (held == null) return;
            held.setTranslationX(heldX - grabX - held.getLeft());
            held.setTranslationY(heldY - grabY - held.getTop());
        }

        /** The one whose place the middle of the held one is over makes room. */
        private void sort() {
            float x = heldX - grabX + held.getWidth() / 2f, y = heldY - grabY + held.getHeight() / 2f;
            int from = on.indexOf(held), to = from;
            Cell over = at(x, y);
            if (over != null && over != held) {
                // Over a wide one, only its nearer half counts, or the two would swap back and forth.
                to = on.indexOf(over);
                if (over.wide && !held.wide) {
                    boolean second = x > (over.getLeft() + over.getRight()) / 2f ^ getLayoutDirection() == LAYOUT_DIRECTION_RTL;
                    if (to > from ? !second : second) return;
                }
            } else if (over == null && y > rowTop(TopPlan.rows(places, TopPlan.COLUMNS) - 1) && y < foot) {
                to = on.size() - 1;
            }
            if (to != from) {
                held.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                move(held, to);
            }
        }

        /** Near the edge the page goes along. */
        private void creep() {
            if (held == null) return;
            float y = heldY - scroll.getScrollY(), edge = 48 * dp;
            int by = y < edge ? -px(6) : y > scroll.getHeight() - edge ? px(6) : 0, had = scroll.getScrollY();
            if (by == 0) return;
            scroll.scrollBy(0, by);
            heldY += scroll.getScrollY() - had;
            follow();
            sort();
            if (scroll.getScrollY() != had) postOnAnimation(creep);
        }

        private void release() {
            removeCallbacks(creep);
            if (held == null) return;
            Cell let = held;
            held = null;
            let.animate().translationX(0).translationY(0).scaleX(1).scaleY(1).setDuration(250).setInterpolator(MOVE).start();
        }
    }
}

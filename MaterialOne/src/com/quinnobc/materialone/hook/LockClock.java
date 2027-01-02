package com.quinnobc.materialone.hook;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.TextView;

import com.quinnobc.materialone.draw.Face;
import com.quinnobc.materialone.draw.Ink;
import com.quinnobc.materialone.draw.Motion;

import de.robv.android.xposed.XposedHelpers;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * The Pixel's clock inside One UI's, for the inner screen with One UI's widgets on it. It takes the place of the digits there and is as large as the small clock, so the date,
 * widgets and notifications keep their order. The large one is drawn from here too, in the middle of the screen and far outside this view. That way it
 * does whatever One UI does with its clock: fade, move a little on Always On Display, or go away.
 *
 * Everywhere else everything has a fixed place, see {@link LockPage}. There this one only waits.
 */
@SuppressLint("ViewConstructor")
final class LockClock extends View implements ViewTreeObserver.OnPreDrawListener {
    static final String PLUGIN = "com.samsung.android.app.aodservice";
    /** In dp: what's above and below the small clock's digits, how large they are at least while the other one is there, and from the large ones to the date. */
    private static final float ABOVE = 4, BELOW = 6, WAITING = 24, DATE = 18;
    /** One UI's clock with two rows has slightly smaller digits than the other one. */
    private static final float IN_ROWS = 0.94f;
    /** How much larger the large one is than on the cover screen, if there's room, and parts of the screen: all of it, and where its middle is. */
    private static final float LARGER = 1.27f, TALL = 0.4f, WIDE = 0.8f, MIDDLE = 0.46f;
    /** On a screen that's lower than this, there's no room for the large one. */
    private static final int LOWEST = 560;

    /** One UI puts a new clock in place every now and then. It goes on the way the last one was. */
    private static boolean wasLarge = true;
    private static float wasDozing;
    /** Where One UI has the clock while the screen is on. On Always On Display it moves away from there, and so does the large one. */
    private static float restX = Float.NaN, restY = Float.NaN;

    private final ViewGroup clock, around, inner, dates;
    private final TextView[] digits = new TextView[4];
    private final Motion grow = new Motion(0, 380, 1);
    private final Face.Spot spot = new Face.Spot();
    private final float dp;
    /** One UI has clocks that are only for Always On Display. Nobody tells them that the screen is dark. */
    private final boolean dozes;
    /** One UI's own is the one with two rows. The small one here has them, too. */
    private final boolean rows;
    private final RectF room = new RectF(), other = new RectF();
    private final int[] at = new int[2];
    private final float[] map = new float[3];
    private final Matrix move = new Matrix();
    private Method white, scale, onKeyguard, item, first;
    /** The lock screen. */
    private ViewGroup root;
    private View moved, stack, icons;
    /** What else can be between the clock and the notifications. */
    private final View[] below = new View[3];
    private Face.Time time = new Face.Time(0, 0);
    private boolean large, media, looked, placed, dateFirst, waiting;
    /** Why it's small, for the log. Only the first few times. */
    private String said = "";
    private static int says;
    private float doze = wasDozing, size, top, dateX, dateY, iconX, iconY, dim = 1;
    private Ink ink = new Ink(0xFFFFFFFF, 0xFFFFFFFF, 0xFF000000);
    /** What One UI has its date in. */
    private Object painted;
    private int given;
    /** One UI's digits, and how large they were. */
    private final Map<View, int[]> hidden = new HashMap<>();
    private ViewTreeObserver frames;

    /** @return null if it's not built the way it should be */
    static LockClock in(ViewGroup clock, boolean rows, boolean dozes) {
        ViewGroup around = part(clock, "common_time_area_container"), inner = part(clock, "common_time_date_container"), dates = part(clock, "common_date_container");
        if (around == null || inner == null || dates == null) return null;
        for (int i = 0; i < around.getChildCount(); i++) if (around.getChildAt(i) instanceof LockClock) return (LockClock) around.getChildAt(i);
        LockClock made = new LockClock(clock, around, inner, dates, rows, dozes);
        for (TextView digit : made.digits) if (digit == null) return null;
        around.addView(made, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        made.read();
        return made;
    }

    private LockClock(ViewGroup clock, ViewGroup around, ViewGroup inner, ViewGroup dates, boolean rows, boolean dozes) {
        super(clock.getContext());
        this.clock = clock;
        this.around = around;
        this.inner = inner;
        this.dates = dates;
        this.rows = rows;
        this.dozes = dozes;
        if (dozes) doze = 1;
        dp = getResources().getDisplayMetrics().density;
        String[] names = {"common_hour10th", "common_hour1st", "common_minute10th", "common_minute1st"};
        for (int i = 0; i < 4; i++) digits[i] = part(clock, names[i]);
        if (digits[3] != null) {
            // The last one that One UI fills in.
            digits[3].addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}

                @Override public void afterTextChanged(Editable s) { Entry.guardOnce("lock screen clock's time", () -> read()); }
            });
        }
        white = method(clock, "getCurrentWhiteWallpaperState");
        scale = method(around, "getScale");
        item = method(clock, "getPaletteItem");
        first = method(clock, "isShowDateInfoFirst");
    }

    static Method method(Object of, String name) {
        try {
            return of.getClass().getMethod(name);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    @SuppressLint("DiscouragedApi")
    static <T extends View> T part(View in, String name) {
        int id = in.getResources().getIdentifier(name, "id", PLUGIN);
        return id == 0 ? null : in.findViewById(id);
    }

    /** It still gets the time and everything else, but takes no room and isn't seen. Its visibility is One UI's to change. */
    private void hide(View view) {
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        ViewGroup.MarginLayoutParams m = lp instanceof ViewGroup.MarginLayoutParams ? (ViewGroup.MarginLayoutParams) lp : null;
        if (view.getTransitionAlpha() == 0 && lp.width == 0 && lp.height == 0) return;
        // For another font One UI may have put them in order again.
        hidden.put(view, m == null ? new int[]{lp.width, lp.height} : new int[]{lp.width, lp.height, m.leftMargin, m.topMargin, m.rightMargin, m.bottomMargin});
        view.setTransitionAlpha(0);
        lp.width = lp.height = 0;
        if (m != null) m.setMargins(0, 0, 0, 0);
        view.setLayoutParams(lp);
    }

    private void read() {
        int[] now = new int[4];
        for (int i = 0; i < 4; i++) {
            CharSequence words = digits[i].getText();
            // Some languages have digits of their own. A hour below ten has no first one.
            now[i] = words.length() == 0 || i == 0 && digits[0].getVisibility() != VISIBLE ? 0 : Math.max(0, Character.digit(words.charAt(words.length() - 1), 10));
        }
        Face.Time told = new Face.Time(now[0] * 10 + now[1], now[2] * 10 + now[3]);
        if (told.equals(time)) return;
        time = told;
        setContentDescription(told.toString());
        requestLayout();
        invalidate();
    }

    // ---- told by One UI

    void doze(float amount) {
        amount = Math.max(0, Math.min(1, amount));
        if (amount == doze || dozes) return;
        doze = wasDozing = amount;
        // The screen may stop at any moment now.
        if (doze == 1) grow.snap(large ? 1 : 0);
        invalidate();
    }

    void media(boolean open) {
        media = open;
        invalidate();
    }

    void show() {
        for (int i = 0; i < around.getChildCount(); i++) if (around.getChildAt(i) != this) hide(around.getChildAt(i));
    }

    /** One UI turns its digits down a little on Always On Display, to go easy on the screen. */
    float dimmed() { return digits[3].getAlpha(); }

    private Face face() { return ClockHooks.face(); }

    /** Something about it is different, or where it may be. */
    void restyle() {
        requestLayout();
        looked = false;
        painted = null;
        invalidate();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        root = null;
        moved = null;
        for (View view = around; ; ) {
            if (view instanceof ViewGroup) {
                ((ViewGroup) view).setClipChildren(false);
                ((ViewGroup) view).setClipToPadding(false);
            }
            String name = LockPage.name(view);
            if ("keyguard_status_view".equals(name)) {
                root = (ViewGroup) view;
                break;
            }
            if ("facewidget_clock_container".equals(name)) moved = view;
            // Otherwise it's drawn into a picture of its own size while it fades, and the large one is cut off.
            view.forceHasOverlappingRendering(false);
            ViewParent parent = view.getParent();
            if (!(parent instanceof View)) break;
            view = (View) parent;
        }
        if (moved == null) root = null;
        frames = (root == null ? this : root).getViewTreeObserver();
        frames.addOnPreDrawListener(this);
        if (root == null) return;
        if (!placed) {
            placed = true;
            large = wasLarge;
            grow.snap(large ? 1 : 0);
            if (!dozes) doze = wasDozing;
        }
        icons = part(root, "common_notification_widget");
        LockPage.between(moved, below);
        stack = LockPage.stack(this);
        onKeyguard = stack == null ? null : method(stack, "onKeyguard");
        if (attached++ < 4) Entry.log("lock screen clock in place" + (dozes ? ", for Always On Display" : "") + ", notifications " + (stack == null ? "not found" : "found"));
    }

    private static int attached;

    @Override protected void onDetachedFromWindow() {
        if (frames != null && frames.isAlive()) frames.removeOnPreDrawListener(this);
        else getViewTreeObserver().removeOnPreDrawListener(this);
        still();
        super.onDetachedFromWindow();
    }

    /** One UI's own parts are where One UI has them. */
    private void still() {
        if (dateX != 0 || dateY != 0) dates.setAnimationMatrix(null);
        if (icons != null && (iconX != 0 || iconY != 0)) icons.setAnimationMatrix(null);
        dateX = dateY = iconX = iconY = 0;
    }

    @Override protected void onMeasure(int width, int height) {
        if (LockPage.covers(root)) {
            // Nobody sees it, and what One UI puts below its clock has to fit in where that is.
            setMeasuredDimension(Math.round(WAITING * dp), Math.round(WAITING * dp));
            return;
        }
        float s = small();
        setMeasuredDimension((int) Math.ceil((rows ? face().wide(time) : face().width(time)) * s), (int) Math.ceil(high() * s + (ABOVE + BELOW) * dp));
    }

    /** The small one, in its size. */
    private float high() { return rows ? face().high() : 1; }

    /** One UI makes everything about its clock a little larger on the inner screen. */
    private float small() {
        float s = 1;
        try {
            if (scale != null) s = (float) scale.invoke(around);
        } catch (ReflectiveOperationException e) {
            scale = null;
        }
        // Two rows take as much room as those of the plain style, whatever they're made of.
        return (rows ? 62 * IN_ROWS * 2.09f / face().high() : face().small()) * dp * Math.max(0.5f, Math.min(2, s));
    }

    // ---- before every frame

    @Override public boolean onPreDraw() {
        Entry.guardOnce("lock screen clock's place", this::look);
        return true;
    }

    private void look() throws ReflectiveOperationException {
        boolean wait = LockPage.covers(root);
        if (wait != waiting) {
            waiting = wait;
            looked = false;
            still();
            requestLayout();
        }
        if (wait) return;
        // The clock can be off with the date still there.
        boolean seen = around.getVisibility() == VISIBLE;
        if (seen && !isShown()) return;
        color();
        if (dimmed() != dim) {
            dim = dimmed();
            invalidate();
        }
        if (root == null) return;
        if (doze == 0 || Float.isNaN(restX)) {
            restX = moved.getTranslationX();
            restY = moved.getTranslationY();
        }
        String why = !seen ? "it's off" : !ClockHooks.look.large ? "that's the setting" : media ? "the player is open" : !measure() ? "the screen is too low" : inTheWay();
        boolean fits = why == null;
        if (!Objects.equals(why, said) && says < 12) {
            says++;
            Entry.log("lock screen clock: " + (fits ? "large" : "small, " + why));
        }
        said = why;
        if (fits != large || !looked) {
            large = wasLarge = fits;
            // The first time it's just there.
            if (doze == 1 || !looked) grow.snap(large ? 1 : 0);
            else grow.to(large ? 1 : 0);
            looked = true;
            invalidate();
        }
        follow();
    }

    /** @return whether the screen is large enough. If so, {@link #room} is what the large clock needs there, with the date. */
    private boolean measure() throws ReflectiveOperationException {
        float w = root.getWidth(), h = root.getHeight();
        if (h < LOWEST * dp || w <= 0) return false;
        Face face = face();
        size = Math.min(Math.min(LARGER * face.large() * dp, TALL * h / face.high()), WIDE * w / face.wide(time));
        map(dates);
        dateFirst = first != null && (boolean) first.invoke(clock);
        float block = face.high() * size, half = Math.max(face.wide(time) * size, dates.getWidth() * map[0]) / 2 + 12 * dp, date = DATE * dp + dates.getHeight() * map[0];
        top = h * MIDDLE - block / 2;
        room.set(w / 2 - half, top - (dateFirst ? date : 8 * dp), w / 2 + half, top + block + (dateFirst ? 8 * dp : date));
        return true;
    }

    /** What's where the large clock would be, or null. */
    private String inTheWay() throws ReflectiveOperationException {
        for (View view : below) if (view != null && view.isShown() && view.getHeight() > 8 * dp && hit(view)) return LockPage.name(view) + " is there";
        if (!(stack instanceof ViewGroup)) return null;
        // With the shade open the notifications are in front of it, and the clock is on its way out.
        if (onKeyguard != null && !(boolean) onKeyguard.invoke(stack)) return large ? null : said;
        if (!stack.isShown() || stack.getAlpha() < 0.05f) return null;
        ViewGroup all = (ViewGroup) stack;
        for (int i = 0; i < all.getChildCount(); i++) if (LockPage.notification(all.getChildAt(i)) && hit(all.getChildAt(i))) return "a notification is there";
        return null;
    }

    private boolean hit(View view) {
        root.getLocationInWindow(at);
        int x = at[0], y = at[1];
        view.getLocationInWindow(at);
        other.set(at[0] - x, at[1] - y, at[0] - x + view.getWidth(), at[1] - y + view.getHeight());
        return RectF.intersects(room, other);
    }

    /**
     * How to get from a view's own coordinates to {@link #root}'s: times map[0], plus map[1] or map[2]. One UI's sizes count, and so does where the
     * clock rests. Everything else that One UI does to it on the way is left out, so the large clock joins in.
     */
    private void map(View from) {
        float s = 1, x = 0, y = 0;
        for (View view = from; view != root; view = (View) view.getParent()) {
            if (view == clock || view == inner) {
                float k = view.getScaleX();
                x = view.getPivotX() + (x - view.getPivotX()) * k;
                y = view.getPivotY() + (y - view.getPivotY()) * k;
                s *= k;
            }
            x += view.getLeft();
            y += view.getTop();
            if (view == moved) {
                x += restX;
                y += restY;
            }
            if (view.getParent() == null) break;
        }
        map[0] = s <= 0 ? 1 : s;
        map[1] = x;
        map[2] = y;
    }

    /** The date goes along, and so do the notification icons if they'd be in the way. */
    private void follow() {
        float t = Math.max(0, Math.min(1, grow.value())), x = 0, y = 0, ix = 0, iy = 0;
        if (t > 0 && size > 0) {
            map(dates);
            float to = dateFirst ? top - DATE * dp - dates.getHeight() * map[0] : top + face().high() * size + DATE * dp;
            // From its own top left corner to there.
            x = (root.getWidth() / 2f - map[1]) / map[0] - dates.getWidth() / 2f;
            y = (to - map[2]) / map[0];
            if (icons != null && icons.isShown() && icons.getWidth() > 0 && icons.getHeight() > 0) {
                float left = icons.getX(), up = icons.getY();
                // Next to it is in the way, too: the date isn't there anymore either.
                if (up < room.bottom && up + icons.getHeight() > room.top) {
                    ix = root.getWidth() / 2f - icons.getWidth() / 2f - left + moved.getTranslationX() - restX;
                    iy = room.bottom + 8 * dp - up + moved.getTranslationY() - restY;
                }
            }
        }
        x *= t;
        y *= t;
        ix *= t;
        iy *= t;
        // Setting it asks for another frame, even when it's the same.
        if (Math.abs(x - dateX) > 0.1f || Math.abs(y - dateY) > 0.1f) shift(dates, dateX = x, dateY = y);
        if (icons != null && (Math.abs(ix - iconX) > 0.1f || Math.abs(iy - iconY) > 0.1f)) shift(icons, iconX = ix, iconY = iy);
    }

    private void shift(View view, float x, float y) {
        move.setTranslate(x, y);
        view.setAnimationMatrix(x == 0 && y == 0 ? null : move);
    }

    /** The date is One UI's own on the inner screen, so it has to be told. It mixes in Always On Display's color by itself. */
    private void color() throws ReflectiveOperationException {
        boolean light = white != null && (boolean) white.invoke(clock);
        Ink now = ClockHooks.ink(this, light, doze);
        if (!now.equals(ink)) {
            ink = now;
            invalidate();
        }
        Object has = item == null ? null : item.invoke(clock);
        int day = ClockHooks.ink(this, light, 0).main;
        if (doze != 0 || has == null || has == painted && day == given) return;
        XposedHelpers.callMethod(clock, "setColorThemeAdaptiveColor", given = day);
        painted = item.invoke(clock);
    }

    @Override protected void onDraw(Canvas canvas) { if (!waiting) Entry.guardOnce("lock screen clock", () -> paint(canvas)); }

    private void paint(Canvas canvas) {
        boolean more = grow.step();
        float t = Math.max(0, Math.min(1, grow.value())), one = 1 - 2 * t, two = 2 * t - 1;
        Face face = face();
        if (one > 0) {
            float s = small() * (0.94f + 0.06f * one), y = ABOVE * dp + high() * (small() - s) / 2;
            face.draw(canvas, time, rows ? spot.large(getWidth() / 2f, y, s).at(1) : spot.small(0, y, s).at(0), doze, ink, dim * one, dp);
        }
        if (two > 0 && root != null && size > 0) {
            map(this);
            float part = 0.94f + 0.06f * two;
            face.draw(canvas, time, spot.large((root.getWidth() / 2f - map[1]) / map[0], (top + face.high() * size * (1 - part) / 2 - map[2]) / map[0], size * part / map[0]).at(1), doze, ink, dim * two, dp);
        }
        if (more) postInvalidateOnAnimation();
    }
}

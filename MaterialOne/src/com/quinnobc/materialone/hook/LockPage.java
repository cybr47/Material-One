package com.quinnobc.materialone.hook;

import android.annotation.SuppressLint;
import android.app.AndroidAppHelper;
import android.app.Application;
import android.app.KeyguardManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.quinnobc.materialone.core.Status;
import com.quinnobc.materialone.draw.Face;
import com.quinnobc.materialone.draw.Ink;
import com.quinnobc.materialone.draw.LockPlan;
import com.quinnobc.materialone.draw.Motion;
import com.quinnobc.materialone.glance.Card;
import com.quinnobc.materialone.glance.Feed;
import com.quinnobc.materialone.glance.GlanceView;
import com.quinnobc.materialone.ui.Fonts;

import de.robv.android.xposed.XposedHelpers;

import static com.quinnobc.materialone.draw.LockPlan.*;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.Calendar;
import java.util.Objects;

/**
 * The lock screen, the way a Pixel has it. On the cover screen there are four of them: the large clock in the middle or the small one in the corner,
 * each with or without At a Glance. Which one it is depends on what else is there, and nothing can be moved.
 *
 * The inner screen has two more: with notifications the clock stays large and goes to the middle of the left half, and the cards are in the right one.
 *
 * It lies on top of One UI's clock, which can't be seen anymore but still does everything it does: whenever One UI fades it, moves it a little on Always
 * On Display or lets it shrink because someone's unlocking the phone, all of this here does the same. One UI also still finds out where notifications
 * and widgets go, only that {@link #above} gets to say where they start.
 *
 * What goes where is in {@link LockPlan}.
 */
@SuppressLint("ViewConstructor")
final class LockPage extends FrameLayout implements ViewTreeObserver.OnPreDrawListener {
    /** Larger than this, and it's the inner screen. From the second one on there's room for two halves. */
    private static final int COVER = 600, HALVES = 800;
    /** One UI can have cards that are too wide for one half. This much of the screen is still fine next to a clock. */
    private static final float HALF = 0.56f, EDGE = 8;
    /** Further than One UI ever moves things against burn-in. */
    private static final float FAR = 60;
    private static final String CARDS_THERE = "a notification is there";
    /** How long there has to be room before the clock grows, in milliseconds. */
    private static final long WAIT = 300;

    @SuppressLint("StaticFieldLeak")
    private static Feed feed;
    private static WeakReference<LockPage> now = new WeakReference<>(null);
    /** Whatever One UI's clock was told last. One UI makes new ones, and the page may only come after that. */
    private static float dozed;
    private static boolean media;
    /** One UI's newest clock, which knows about the wallpaper. */
    private static WeakReference<View> clock = new WeakReference<>(null);
    /** SystemUI's part that knows about the plugin, and through that everything else. */
    private static WeakReference<Object> manager = new WeakReference<>(null);
    /** Where One UI last put its clock, without Always On Display's little moves. */
    private static float restY;
    private static boolean wasLarge = true;
    /** For the app, see {@link com.quinnobc.materialone.core.Status#CLOCK}. */
    static volatile String last;

    private final ViewGroup root;
    private final View moved, theirs;
    private final View[] below = new View[3];
    private final float dp;
    private final TextView date;
    private final LinearLayout sky, alarm;
    private final GlanceView glance;
    /** From small to large, from next to the clock to under it, and where notifications start. */
    private final Motion grow = new Motion(1, 380, 1), low = new Motion(0, 380, 1), start = new Motion(FIRST, 380, 1), side = new Motion(0, 380, 1);
    private final Face.Spot spot = new Face.Spot();
    private Face face;
    private Face.Time time = time();
    private Ink ink = new Ink(0xFFFFFFFF, 0xFFFFFFFF, 0xFF000000);
    private View stack, icons;
    private Method onKeyguard, white;
    private Object asked;
    /** Whether there are two halves, and whether the right one has cards in it. */
    private boolean halves, beside;
    /** How much further in and down everything is here than on the cover screen, and how much larger the large clock. */
    private float in, lower, more = 1;
    /** Where One UI's clock is from side to side while the screen is on, and how far its cards have been moved. */
    private float restX, shifted;
    /** The first card. */
    private View card;
    private boolean on, large, light, looked, stale = true;
    private float doze, dim = 1, pushed = Float.NaN;
    private String said = "";
    /** Which minute it was at the last look at the time, when that was, and since when there has been room for the large clock. */
    private long checked, told, room;
    private static int says, failures;
    private ViewTreeObserver frames;

    // ---- where it belongs

    /** One UI's lock screen is in place. */
    static void put(ViewGroup root, Context context) {
        for (int i = 0; i < root.getChildCount(); i++) if (root.getChildAt(i) instanceof LockPage) return;
        View moved = LockClock.part(root, "facewidget_clock_container"), theirs = LockClock.part(root, "keyguard_clock_container");
        if (moved == null || theirs == null || moved.getParent() != root) {
            Entry.logOnce("lock screen: One UI's is built in another way, so nothing has a fixed place");
            return;
        }
        LockPage page = new LockPage(context, root, moved, theirs);
        root.addView(page, root.indexOfChild(moved) + 1, new LayoutParams(-1, -1));
        now = new WeakReference<>(page);
        Entry.log("lock screen: fixed places are ready");
    }

    private LockPage(Context context, ViewGroup root, View moved, View theirs) {
        super(context);
        this.root = root;
        this.moved = moved;
        this.theirs = theirs;
        dp = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClipChildren(false);
        date = text();
        sky = row();
        alarm = row();
        for (View each : new View[]{date, sky, alarm}) addView(each, new LayoutParams(-2, -2));
        if (feed == null) {
            Application app = AndroidAppHelper.currentApplication();
            feed = new Feed(app == null ? context.getApplicationContext() : app, Entry.LOG, new Behind());
        }
        glance = feed.view(context);
        addView(glance, new LayoutParams(-1, px(GlanceView.HIGH)));
        setVisibility(GONE);
    }

    /** The feed stays for as long as SystemUI runs. The pages come and go. */
    private static final class Behind implements Feed.Lock {
        @Override public void open(Intent intent) { XposedHelpers.callMethod(starter(), "postStartActivityDismissingKeyguard", intent, 0); }

        @Override public void send(PendingIntent intent) { XposedHelpers.callMethod(starter(), "postStartActivityDismissingKeyguard", intent); }

        @Override public void day(CharSequence date, OnClickListener calendar, Card.Bit weather, Card.Bit alarm, boolean wanted) {
            LockPage page = now.get();
            if (page != null) page.day(date, calendar, weather != null || !wanted ? weather : page.weather(), alarm);
        }

        @Override public boolean dark() { return now.get() != null && now.get().dark(); }

        @Override public boolean open() { return now.get() == null || now.get().open(); }

        private static Object starter() { return LockPage.starter(manager.get() == null ? LockPage.class.getClassLoader() : manager.get().getClass().getClassLoader()); }
    }

    private static Object starter(ClassLoader loader) {
        Class<?> all = XposedHelpers.findClass("com.android.systemui.Dependency", loader);
        return XposedHelpers.callMethod(XposedHelpers.getStaticObjectField(all, "sDependency"), "getDependencyInner", XposedHelpers.findClass("com.android.systemui.plugins.ActivityStarter", loader));
    }

    /** Opens something from the shade or the lock screen, the way SystemUI does it. */
    static void start(Intent intent, ClassLoader loader) { XposedHelpers.callMethod(starter(loader), "postStartActivityDismissingKeyguard", intent, 0); }

    /** Whether this lock screen has a page that's in charge. */
    static boolean covers(View root) {
        LockPage page = now.get();
        return page != null && root != null && page.root == root && page.on;
    }

    /** The lock screen that a view is on, or null. */
    static View root(View view) {
        for (View each = view; each != null; each = each.getParent() instanceof View ? (View) each.getParent() : null) if ("keyguard_status_view".equals(name(each))) return each;
        return null;
    }

    private static LockPage active() {
        LockPage page = now.get();
        return page != null && page.on ? page : null;
    }

    static String name(View view) {
        if (view.getId() == NO_ID) return null;
        try {
            return view.getResources().getResourceEntryName(view.getId());
        } catch (Resources.NotFoundException e) {
            return null;
        }
    }

    /** What One UI can have between its clock and the notifications. */
    static void between(View moved, View[] to) {
        to[0] = LockClock.part(moved, "keyguard_complication_container");
        to[1] = LockClock.part(moved, "keyguard_additional_info_container");
        to[2] = LockClock.part(moved, "keyguard_aod_ui_container");
    }

    static View stack(View in) {
        View all = in.getRootView();
        return all.findViewById(Ids.of(all.getResources(), "id", "notification_stack_scroller", ShadeHooks.SYSTEMUI));
    }

    static boolean notification(View row) {
        return row.getVisibility() == VISIBLE && row.getHeight() > 0 && row.getAlpha() > 0.05f && row.getClass().getSimpleName().equals("ExpandableNotificationRow");
    }

    // ---- told by One UI

    static void manager(Object systemui) { manager = new WeakReference<>(systemui); }

    static void clock(View view) { clock = new WeakReference<>(view); }

    static void doze(float amount) {
        dozed = Math.max(0, Math.min(1, amount));
        LockPage page = active();
        if (page != null) page.invalidate();
    }

    static void media(boolean open) {
        media = open;
        LockPage page = active();
        if (page != null) page.invalidate();
    }

    /** One UI is about to move its clock there, or on Always On Display close to it. */
    static void placed(float rest) { restY = rest; }

    /**
     * How far down One UI has to put its clock, so that what comes after it starts in the right place.
     *
     * @param high how much room One UI has for its clock
     * @return below zero to leave it as it is
     */
    static int above(int high) {
        LockPage page = active();
        return page == null ? -1 : Math.max(0, Math.round(page.start.value() * page.dp) - high);
    }

    /** Where cards start when they have a half of their own, or below zero. One UI wouldn't go higher than its clock is. */
    static int cards() {
        LockPage page = active();
        return page == null || !page.halves || !page.beside ? -1 : Math.round(page.start.value() * page.dp);
    }

    /** One of the settings is different. */
    static void restyle() {
        LockPage page = now.get();
        if (page == null) return;
        page.face = null;
        page.stale = true;
        page.invalidate();
        if (feed != null) feed.changed();
    }

    static Feed feed() { return feed; }

    // ---- what the feed wants to know

    /** Light words would be lost on a light wallpaper. Always On Display is black. */
    private boolean dark() { return light && dozed < 0.5f; }

    private boolean open() {
        KeyguardManager guard = getContext().getSystemService(KeyguardManager.class);
        return !guard.isDeviceLocked() || Settings.Secure.getInt(getContext().getContentResolver(), "lock_screen_allow_private_notifications", 1) != 0;
    }

    private void day(CharSequence words, OnClickListener calendar, Card.Bit weather, Card.Bit next) {
        if (!TextUtils.equals(date.getText(), words)) date.setText(words);
        date.setOnClickListener(calendar);
        fill(sky, weather);
        fill(alarm, next);
        paint();
        stale = true;
        invalidate();
    }

    /** What One UI has next to its own date, if it has. */
    private Card.Bit weather() {
        TextView degrees = LockClock.part(theirs, "common_weather_temperature");
        ImageView icon = LockClock.part(theirs, "common_weather_icon");
        // It can be on a clock that's hidden as a whole, so only what's between the two counts.
        for (View each = degrees; each != null && each != theirs; each = each.getParent() instanceof View ? (View) each.getParent() : null) if (each.getVisibility() != VISIBLE) return null;
        if (degrees == null || TextUtils.isEmpty(degrees.getText())) return null;
        Drawable picture = icon == null || icon.getDrawable() == null || icon.getDrawable().getConstantState() == null ? null : icon.getDrawable().getConstantState().newDrawable(getResources());
        return new Card.Bit(picture, true, degrees.getText().toString(), null);
    }

    private void fill(LinearLayout row, Card.Bit bit) {
        row.setVisibility(bit == null ? GONE : VISIBLE);
        if (bit == null) return;
        ImageView icon = (ImageView) row.getChildAt(0);
        TextView words = (TextView) row.getChildAt(1);
        icon.setVisibility(bit.icon == null ? GONE : VISIBLE);
        if (!Objects.equals(icon.getDrawable(), bit.icon)) icon.setImageDrawable(bit.icon);
        icon.setTag(bit.tint);
        if (!TextUtils.equals(words.getText(), bit.words)) words.setText(bit.words);
        row.setOnClickListener(bit.tap);
    }

    // ---- its views

    private int px(float v) { return Math.round(v * dp); }

    private TextView text() {
        TextView v = new TextView(getContext());
        v.setSingleLine();
        v.setTextSize(TypedValue.COMPLEX_UNIT_DIP, TEXT);
        v.setTypeface(Fonts.face(600));
        v.setLetterSpacing(0.01f);
        v.setIncludeFontPadding(false);
        return v;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(px(ICON), px(ICON));
        p.setMarginEnd(px(6.6f));
        row.addView(new ImageView(getContext()), p);
        row.addView(text(), new LinearLayout.LayoutParams(-2, -2));
        row.setVisibility(GONE);
        return row;
    }

    private void paint() {
        int color = dark() ? 0xDE000000 : 0xFFFFFFFF;
        for (TextView each : new TextView[]{date, (TextView) sky.getChildAt(1), (TextView) alarm.getChildAt(1)}) {
            each.setTextColor(color);
            // So it can be read on any wallpaper.
            if (dark() || dozed == 1) each.setShadowLayer(0, 0, 0, 0);
            else each.setShadowLayer(3 * dp, 0, 0.5f * dp, 0x66000000);
        }
        for (LinearLayout each : new LinearLayout[]{sky, alarm}) ((ImageView) each.getChildAt(0)).setImageTintList(Boolean.TRUE.equals(each.getChildAt(0).getTag()) ? ColorStateList.valueOf(color) : null);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        between(moved, below);
        icons = LockClock.part(root, "common_notification_widget");
        stack = stack(this);
        onKeyguard = stack == null ? null : LockClock.method(stack, "onKeyguard");
        if (stack == null) Entry.logOnce("lock screen: no notifications found, so the clock stays large");
        looked = false;
        frames = root.getViewTreeObserver();
        frames.addOnPreDrawListener(this);
        now = new WeakReference<>(this);
    }

    @Override protected void onDetachedFromWindow() {
        if (frames != null && frames.isAlive()) frames.removeOnPreDrawListener(this);
        else getViewTreeObserver().removeOnPreDrawListener(this);
        on(false);
        super.onDetachedFromWindow();
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        // All of them are at the top left, and moved from there.
        stale = true;
    }

    // ---- before every frame

    @Override public boolean onPreDraw() {
        try {
            look();
        } catch (Throwable t) {
            // One UI's own lock screen is better than half of this one.
            if (++failures == 1) Entry.guardOnce("lock screen's places", () -> { throw t; });
            if (failures > 3) on(false);
        }
        return true;
    }

    private void on(boolean now) {
        if (now == on) return;
        on = now;
        theirs.setTransitionAlpha(now ? 0 : 1);
        if (!now && icons != null) icons.setTranslationX(0);
        if (!now) shift(false);
        setVisibility(now ? VISIBLE : GONE);
        looked = false;
        stale = true;
        // One UI has to measure its own again, and then everything else has another place.
        root.requestLayout();
        push(true);
    }

    private void look() throws ReflectiveOperationException {
        int w = root.getWidth(), h = root.getHeight();
        if (w == 0 || h == 0) return;
        boolean cover = w < COVER * dp;
        halves = w >= HALVES * dp && w > h;
        in = cover ? 0 : halves ? IN : IN_TALL;
        lower = cover ? 0 : halves ? HIGHER : LOWER_TALL;
        more = cover || halves ? 1 : MORE_TALL;
        // On its side the cover screen is too low for this. On the inner one, One UI's widgets are in the middle, where it has put the clock for them.
        on(failures <= 3 && (cover ? h > w : widget() == null));
        if (!on) return;
        int wide = halves ? w / 2 : LayoutParams.MATCH_PARENT;
        if (glance.getLayoutParams().width != wide) {
            glance.getLayoutParams().width = wide;
            glance.requestLayout();
        }
        // One UI has effects of its own that end with this.
        if (theirs.getTransitionAlpha() != 0) theirs.setTransitionAlpha(0);
        if (!root.isShown()) {
            // Whatever is different the next time is just there. And notifications that come in now do that in the middle.
            looked = false;
            shift(false);
            return;
        }
        // Whether it's 12 or 24 hours, or another time zone, can wait a moment.
        long minute = System.currentTimeMillis() / 60_000, up = SystemClock.uptimeMillis();
        if (minute != checked || up - told > 400) {
            checked = minute;
            told = up;
            Face.Time then = time();
            if (!then.equals(time)) {
                time = then;
                stale = true;
                setContentDescription(then.toString());
                glance.refresh();
            }
        }
        Face wanted = ClockHooks.face();
        if (wanted != face) {
            face = wanted;
            stale = true;
        }
        color();
        with();
        line();
        boolean had = beside;
        String there = inTheWay();
        // With the shade open the cards are somewhere else, and nobody sees whether this one is still where it was.
        if (shade()) there = halves && beside ? CARDS_THERE : there;
        beside = halves && CARDS_THERE.equals(there) && card.getWidth() <= HALF * w;
        if (beside) there = null;
        String why = !ClockHooks.look.large ? Status.CLOCK_OFF : media ? "the player is open" : there;
        if (why != null) room = 0;
        else if (room == 0) room = up;
        // When the screen turns on, One UI takes the icons away a moment before the notifications come.
        if (why == null && looked && !large && (up - room < WAIT || dozed > 0 && dozed < 1)) {
            why = said;
            removeCallbacks(again);
            postDelayed(again, WAIT);
        }
        boolean fits = why == null, under = under();
        if ((had != beside || !Objects.equals(why, said)) && says < 30) {
            says++;
            Entry.log("lock screen: " + (fits ? "large" : "small, " + why) + (beside ? ", cards next to it" : "") + (glance.any() ? ", with At a Glance" : ""));
        }
        said = why;
        last = why == null ? "" : why;
        large = wasLarge = fits;
        to(grow, fits ? 1 : 0);
        to(low, under ? 1 : 0);
        to(side, beside ? 1 : 0);
        to(start, beside ? CARDS : FIRST + lower + (under ? LOWER : 0) + (glance.any() ? MORE : 0));
        // Cards come in where they'll stay.
        if (had != beside) start.snap(beside ? CARDS : FIRST + lower + (under ? LOWER : 0) + (glance.any() ? MORE : 0));
        shift(beside);
        looked = true;
        boolean moving = grow.step() | low.step() | start.step() | side.step();
        if (moving || stale) {
            stale = false;
            place();
            invalidate();
        }
        push(false);
        if (moving) postInvalidateOnAnimation();
    }

    private final Runnable again = this::invalidate;

    private void to(Motion motion, float value) {
        if (looked && dozed < 1) motion.to(value);
        else if (motion.value() != value || !motion.settled()) {
            motion.snap(value);
            stale = true;
        }
    }

    private Face.Time time() {
        Calendar at = Calendar.getInstance();
        int hour = at.get(Calendar.HOUR_OF_DAY);
        return new Face.Time(DateFormat.is24HourFormat(getContext()) ? hour : (hour + 11) % 12 + 1, at.get(Calendar.MINUTE));
    }

    private void color() throws ReflectiveOperationException {
        View one = clock.get();
        if (one != asked) {
            asked = one;
            white = one == null ? null : LockClock.method(one, "getCurrentWhiteWallpaperState");
        }
        boolean was = dark();
        float before = doze;
        light = white != null && (boolean) white.invoke(one);
        doze = dozed;
        Ink next = ClockHooks.ink(this, light, doze);
        float dimmed = ClockHooks.dimmed();
        if (!next.equals(ink) || dimmed != dim || before != doze) {
            ink = next;
            dim = dimmed;
            invalidate();
        }
        if (was != dark() || before != doze && (before == 1 || doze == 1)) {
            paint();
            feed.changed();
        }
        if (before > 0 != doze > 0) glance.rare(doze > 0);
    }

    /** Does what One UI does with its clock. */
    private void with() {
        float alpha = 1;
        boolean seen = true;
        for (View view = theirs; view != root && view != null; view = view.getParent() instanceof View ? (View) view.getParent() : null) {
            alpha *= view.getAlpha() * (view == theirs ? 1 : view.getTransitionAlpha());
            seen &= view.getVisibility() == VISIBLE;
        }
        if (!seen) alpha = 0;
        if (alpha != getAlpha()) setAlpha(alpha);
        // Its rest is where One UI wants it, and on Always On Display a little to the side of that.
        // On the cover screen its rest is the edge. On the inner one it can be anywhere.
        if (in == 0) restX = 0;
        else if (dozed == 0 || Math.abs(moved.getX() - restX) > FAR * dp) restX = moved.getX();
        float x = moved.getX() - restX, y = moved.getY() - restY;
        if (Math.abs(x - getTranslationX()) > 0.1f) setTranslationX(x);
        if (Math.abs(y - getTranslationY()) > 0.1f) setTranslationY(y);
        if (moved.getScaleX() == getScaleX() && moved.getScaleY() == getScaleY()) return;
        setPivotX(moved.getPivotX() + restX);
        setPivotY(moved.getPivotY() + restY);
        setScaleX(moved.getScaleX());
        setScaleY(moved.getScaleY());
    }

    /** What One UI has between its clock and the notifications, or null. */
    private String widget() {
        for (View view : below) if (view != null && view.isShown() && view.getHeight() > 8 * dp && full(view)) return name(view) + " is there";
        return null;
    }

    private boolean shade() throws ReflectiveOperationException { return onKeyguard != null && stack instanceof ViewGroup && !(boolean) onKeyguard.invoke(stack); }

    /** Takes the cards to the right half, or back to where One UI has them. In the shade that's not up to this one. */
    private void shift(boolean right) {
        if (!(stack instanceof ViewGroup)) return;
        boolean open;
        try {
            open = shade();
        } catch (ReflectiveOperationException e) {
            open = true;
        }
        if (open && InnerShade.covers()) {
            shifted = 0;
            return;
        }
        // The shade is about to take over, and it starts from where they are.
        if (open && shifted != 0 && root.isShown() && InnerShade.fits(getContext())) return;
        float want = 0;
        if (right && !open && card != null && stack.getParent() instanceof View) {
            float all = ((View) stack.getParent()).getWidth(), half = card.getWidth() / 2f, most = Math.min(0.75f * all, all - half - EDGE * dp);
            want = (stack.getLayoutDirection() == LAYOUT_DIRECTION_RTL ? all - most : most) - (stack.getLeft() + card.getLeft() + half);
        }
        if (want != 0) {
            if (Math.abs(stack.getTranslationX() - want) > 0.5f) stack.setTranslationX(want);
        } else if (shifted != 0 && Math.abs(stack.getTranslationX() - shifted) < 1) stack.setTranslationX(0);
        shifted = want;
    }

    /** Why there's no room for the large clock, or null. */
    private String inTheWay() throws ReflectiveOperationException {
        String widget = widget();
        if (widget != null) return widget;
        if (rowBelow() != null) return "the notifications' icons are there";
        if (!(stack instanceof ViewGroup)) return null;
        // With the shade open the notifications are in front of it, and the clock is on its way out.
        if (onKeyguard != null && !(boolean) onKeyguard.invoke(stack)) return wasLarge ? null : said == null || said.isEmpty() ? "the shade is open" : said;
        if (!stack.isShown() || stack.getAlpha() < 0.05f) return null;
        ViewGroup all = (ViewGroup) stack;
        for (int i = 0; i < all.getChildCount(); i++) {
            if (!notification(all.getChildAt(i))) continue;
            card = all.getChildAt(i);
            return CARDS_THERE;
        }
        return null;
    }

    /** One UI's boxes for widgets and the like can take up room with nothing in them. */
    private static boolean full(View view) {
        if (view.getVisibility() != VISIBLE || view.getAlpha() < 0.05f || view.getWidth() == 0 || view.getHeight() == 0) return false;
        // Compose draws without having any views in it.
        if (!(view instanceof ViewGroup) || view.getClass().getName().contains("Compose")) return !(view instanceof android.widget.Space);
        ViewGroup all = (ViewGroup) view;
        for (int i = 0; i < all.getChildCount(); i++) if (full(all.getChildAt(i))) return true;
        return false;
    }

    /**
     * One UI has three ways to show notifications here. With cards, Always On Display has a row with their icons below the clock instead. With icons or
     * a dot, those are up in the status bar, and there are no cards. The row's view is always there, also when there's nothing in it.
     *
     * @return the row below the clock, if there's one to be seen
     */
    private View rowBelow() {
        if (icons == null || !icons.isShown() || icons.getAlpha() < 0.05f || LockClock.part(icons, "notification_icononly_area") != null || LockClock.part(icons, "notification_dot_area") != null) return null;
        View row = LockClock.part(icons, "keyguard_icononly_container_view");
        return row instanceof ViewGroup && row.isShown() && row.getAlpha() > 0.05f && row.getWidth() > 0 && ((ViewGroup) row).getChildCount() > 0 ? row : null;
    }

    /** That row goes below the date, wherever One UI's own clock would have it. */
    private void line() {
        View row = rowBelow();
        if (row == null) return;
        float x = row.getPaddingLeft() - icons.getTranslationX();
        for (View view = row; view != root && view != null; view = view.getParent() instanceof View ? (View) view.getParent() : null) x += view.getX();
        x = (START + in) * dp + getTranslationX() - x;
        if (Math.abs(x - icons.getTranslationX()) > 0.5f) icons.setTranslationX(x);
    }

    private float small() { return face.small() * dp; }

    /** Whether the date has to go below the small clock. */
    private boolean under() { return (LEFT + in + NEXT) * dp + face.width(time) * small() + Math.max(wide(date), wide(sky) + (alarm.getVisibility() == VISIBLE ? BETWEEN * dp + wide(alarm) : 0)) > WIDEST * root.getWidth() / (halves ? 2 : 1); }

    private static float wide(View view) { return view.getVisibility() == VISIBLE ? view.getWidth() : 0; }

    /** Everything's place, right now. */
    private void place() {
        float w = root.getWidth(), h = root.getHeight(), t = clamp(grow.value()), u = clamp(low.value()), s = clamp(side.value()), room = halves ? w / 2 : w;
        boolean mirror = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float size = Math.min(face.large() * more * dp, WIDE * room / face.wide(time)), high = face.high() * size, centre = mix(w / 2, mirror ? 0.75f * w : w / 4, s), top = h * MIDDLE - high / 2, foot = top + high + FOOT * dp;
        if (halves) foot = Math.max(foot, h * MIDDLE + DATE_BELOW * dp);
        float edge = (LEFT + in) * dp, down = lower * dp;
        spot.small(edge, CLOCK * dp + down - small() / 2, small()).large(centre, top, size).at(t);
        float gap = BETWEEN * dp, words = wide(date), all = words;
        for (View each : new View[]{sky, alarm}) if (each.getVisibility() == VISIBLE) all += gap + wide(each);
        float next = edge + face.width(time) * small() + NEXT * dp, first = (START + in) * dp, middle = centre - all / 2;
        // In one line under it, next to the clock in two, and in the middle in one again.
        float x = words + gap;
        put(date, mix(mix(next, first, u), middle, t), mix(mix(DATE, UNDER, u) * dp + down, foot, t));
        put(sky, mix(mix(next, first + x, u), middle + x, t), mix(mix(SKY, UNDER, u) * dp + down, foot, t));
        float beside = sky.getVisibility() == VISIBLE ? wide(sky) + gap : 0;
        put(alarm, mix(mix(next + beside, first + x + beside, u), middle + x + beside, t), mix(mix(SKY, UNDER, u) * dp + down, foot, t));
        glance.setTranslationX(in * dp);
        glance.setTranslationY((mix(GLANCE_SMALL + LOWER * u, GLANCE_LARGE, t) - GlanceView.MIDDLE) * dp + down);
    }

    private static float clamp(float t) { return Math.max(0, Math.min(1, t)); }

    private static float mix(float a, float b, float t) { return a + (b - a) * t; }

    /** @param y where the middle of a large letter goes */
    private static void put(View view, float x, float y) {
        view.setTranslationX(x);
        if (view instanceof TextView) view.setTranslationY(y + ((TextView) view).getTextSize() * CAPITAL / 2 - view.getBaseline());
        else view.setTranslationY(y - view.getHeight() / 2f);
    }

    /** One UI only looks where things go when something of its own changes. */
    private void push(boolean anyway) {
        float to = start.value() * dp;
        if (!anyway && Math.abs(to - pushed) < 0.5f) return;
        pushed = to;
        Entry.guardOnce("where notifications start", () -> {
            Object panel = manager.get() == null ? null : XposedHelpers.getObjectField(manager.get(), "mNPVController");
            if (panel == null) return;
            // Outside of what it's in the middle of right now.
            post(() -> Entry.guardOnce("where notifications start", () -> XposedHelpers.callMethod(panel, "positionClockAndNotifications", true)));
        });
    }

    @Override protected void onDraw(Canvas canvas) { if (face != null) Entry.guardOnce("lock screen's clock", () -> face.draw(canvas, time, spot, doze, ink, dim, dp)); }

    // ---- touches

    private boolean mine, passed;
    private float downX, downY;
    private MotionEvent down;

    /** Whether something here wants a finger that's there, on the lock screen's own scale. */
    static boolean wants(float x, float y) {
        LockPage page = active();
        return page != null && page.hit(x - page.getTranslationX(), y - page.getTranslationY());
    }

    private boolean hit(float x, float y) {
        if (!isShown() || getAlpha() < 0.5f || dozed > 0) return false;
        float more = 8 * dp;
        for (View each : new View[]{date, sky, alarm}) {
            if (each.getVisibility() == VISIBLE && x > each.getX() - more && x < each.getX() + each.getWidth() + more && y > each.getY() - more && y < each.getY() + each.getHeight() + more) return true;
        }
        if (!glance.any()) return false;
        Rect words = glance.words();
        words.offset(Math.round(glance.getX()), Math.round(glance.getY()));
        return words.contains(Math.round(x), Math.round(y));
    }

    /**
     * A tap opens something, and a swipe to the side goes through the cards. Any other swipe is for unlocking, and One UI has to get all of it: it
     * leaves fingers that start on something like this alone.
     */
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            mine = hit(e.getX(), e.getY());
            passed = false;
            downX = e.getX();
            downY = e.getY();
            if (!mine) return false;
            if (down != null) down.recycle();
            down = MotionEvent.obtain(e);
            super.dispatchTouchEvent(e);
            return true;
        }
        if (!mine) return false;
        if (!passed) super.dispatchTouchEvent(e);
        if (!passed && action == MotionEvent.ACTION_MOVE && !glance.dragged() && Math.hypot(e.getX() - downX, e.getY() - downY) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
            passed = true;
            MotionEvent stop = MotionEvent.obtain(SystemClock.uptimeMillis(), SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, downX, downY, 0);
            super.dispatchTouchEvent(stop);
            stop.recycle();
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            unlock(down, true);
        }
        if (passed) unlock(e, false);
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) mine = false;
        return true;
    }

    /** One UI's own way of following a finger that's unlocking the phone. */
    private void unlock(MotionEvent e, boolean first) {
        Entry.guardOnce("swiping up from the date", () -> {
            Object panel = manager.get() == null ? null : XposedHelpers.getObjectField(manager.get(), "mNPVController"), swipe = panel == null ? null : XposedHelpers.getObjectField(panel, "mKeyguardTouchAnimator");
            if (swipe == null) return;
            if (first) XposedHelpers.callMethod(swipe, "setIntercept", true);
            MotionEvent there = MotionEvent.obtain(e);
            there.offsetLocation(getTranslationX() + root.getX(), getTranslationY() + root.getY());
            XposedHelpers.callMethod(swipe, "onTouchEvent", there);
            there.recycle();
            if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) XposedHelpers.callMethod(swipe, "setIntercept", false);
        });
    }
}

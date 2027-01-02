package com.quinnobc.materialone.draw;

import android.app.WallpaperColors;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.OvalShape;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;

import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.core.Tone;
import com.quinnobc.materialone.ui.Fonts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The music player as a Pixel lays it out: the app and where the sound goes at the top, title and artist with the play button next to them, and one row with
 * back, the bar, forward and what else the app offers.
 *
 * It has no opinion on where it is. Whoever puts it somewhere tells it what's playing; the time comes from the app that plays. Taps outside of
 * the buttons aren't taken, so the card's own tap and long press still work.
 */
public final class Player extends ViewGroup {
    /** Something the app offers. */
    public static final class Action {
        /** PlaybackState's numbers for what it does, or -1. */
        public static final long PLAY = PlaybackState.ACTION_PLAY, PAUSE = PlaybackState.ACTION_PAUSE, BACK = PlaybackState.ACTION_SKIP_TO_PREVIOUS, FORWARD = PlaybackState.ACTION_SKIP_TO_NEXT;

        public final Drawable icon;
        public final CharSequence name;
        public final Runnable run;
        public final long kind;

        public Action(Drawable icon, CharSequence name, Runnable run, long kind) {
            this.icon = icon;
            this.name = name;
            this.run = run;
            this.kind = kind;
        }
    }

    public static final class Song {
        public CharSequence title, artist, device;
        public boolean explicit;
        /** The app's sign, and whether it's in one color, so it can be tinted. */
        public Drawable app, deviceIcon;
        public boolean appPlain;
        public Action play, back, forward;
        /** Whatever else there is, in the order it's shown. */
        public List<Action> more = Collections.emptyList();
        public Icon art;
        public MediaSession.Token token;
        /** How far it was when the app that played it closed, from 0 to 1. -1 when the app itself can say. */
        public float stopped = -1;
        /** Opens the app, or null. */
        public Runnable open;
        /** Opens the list of speakers and headphones, or null. */
        public Runnable output;
    }

    /** Google's numbers, in dp. Heights are for a card of 184dp; others keep the top and the bottom and share out what's between. */
    public static final float TALL = 184;
    private static final float SIDE = 16, SIGN = 24, TOUCH = 48, PLAY_W = 58, PLAY_H = 41, PLAY_SLOT = 72, SQUARE = 16, EXTRA = 22, INSET = 15, LINE = 19;
    /** Flatter than this it's a single row, and narrower than the other it has no room for the bar. */
    private static final float ROW = 100, NARROW = 260;

    private static final ExecutorService LOADER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "materialone-art");
        thread.setDaemon(true);
        return thread;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private final float dp;
    private final ImageView app, explicit;
    private final TextView title, artist, chip, passed, whole;
    private final Play play;
    private final Tap back, forward;
    private final List<Tap> more = new ArrayList<>();
    private final Bar bar;
    private final List<Rect> places = new ArrayList<>();
    private final Paint shade = new Paint();

    private Song song;
    private MediaController controller;
    private Icon wanted;
    private Drawable art, before;
    private final Motion fade = new Motion(1, 60, 1);
    /** From the artwork: buttons, what's on them, and what the artwork is dimmed with. */
    private int accent, ink, ground, fromAccent, fromInk, fromGround;
    private int shaded, shadedW, shadedH;
    private int arranged;
    private boolean scrubbing;

    public Player(Context context) {
        super(context);
        dp = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        plain();
        app = new ImageView(context);
        explicit = new ImageView(context);
        explicit.setImageDrawable(Symbol.of(context, "explicit"));
        explicit.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        title = text(16, 600);
        artist = text(14, 400);
        chip = text(12, 500);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setBackground(new Chip());
        passed = text(12, 500);
        whole = text(12, 500);
        passed.setGravity(Gravity.CENTER);
        whole.setGravity(Gravity.CENTER);
        play = new Play(context);
        back = new Tap(context);
        forward = new Tap(context);
        bar = new Bar(context);
        for (View each : new View[]{app, title, explicit, artist, chip, bar, back, forward, passed, whole, play}) addView(each);
        passed.setVisibility(INVISIBLE);
        whole.setVisibility(INVISIBLE);
    }

    private TextView text(float sp, int weight) {
        TextView view = new TextView(getContext());
        // One UI doesn't let the player's text grow without end, either.
        float scale = Math.min(1.3f, getResources().getConfiguration().fontScale);
        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, sp * scale * dp);
        view.setTypeface(Fonts.face(weight));
        view.setTextColor(Color.WHITE);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setIncludeFontPadding(false);
        return view;
    }

    // ---- what's playing

    public void show(Song now) {
        boolean same = song != null && TextUtils.equals(song.title, now.title);
        song = now;
        title.setText(now.title);
        artist.setText(now.artist);
        artist.setVisibility(TextUtils.isEmpty(now.artist) ? GONE : VISIBLE);
        explicit.setVisibility(now.explicit && artist.getVisibility() == VISIBLE ? VISIBLE : GONE);
        app.setImageDrawable(now.app);
        chip.setText(now.device);
        chip.setContentDescription(now.device);
        chip.setVisibility(now.output == null || TextUtils.isEmpty(now.device) ? GONE : VISIBLE);
        chip.setOnClickListener(now.output == null ? null : view -> now.output.run());
        play.setVisibility(now.play == null ? GONE : VISIBLE);
        play.set(now.play, same);
        back.set(now.back, Action.BACK, "skip_previous");
        forward.set(now.forward, Action.FORWARD, "skip_next");
        while (more.size() < now.more.size()) {
            Tap extra = new Tap(getContext());
            more.add(extra);
            addView(extra);
        }
        for (int i = 0; i < more.size(); i++) more.get(i).set(i < now.more.size() ? now.more.get(i) : null, 0, null);
        paint();
        follow(now.token);
        load(now.art);
        requestLayout();
        invalidate();
    }

    private void load(Icon icon) {
        if (icon == wanted && (icon != null || art == null)) return;
        wanted = icon;
        if (icon == null) {
            arrive(null, null);
            return;
        }
        Context context = getContext();
        LOADER.execute(() -> {
            Drawable drawable = null;
            Integer seed = null;
            try {
                drawable = icon.loadDrawable(context);
                if (drawable != null) seed = seed(WallpaperColors.fromDrawable(drawable));
            } catch (RuntimeException e) {
                // A picture that can't be read: the card is plain then.
            }
            Drawable ready = drawable;
            Integer color = seed;
            MAIN.post(() -> { if (icon == wanted) arrive(ready, color); });
        });
    }

    /** The first of its main colors that is one. */
    static Integer seed(WallpaperColors colors) {
        if (colors == null) return null;
        Color[] all = {colors.getPrimaryColor(), colors.getSecondaryColor(), colors.getTertiaryColor()};
        for (Color each : all) if (each != null && Tone.strength(each.toArgb()) >= 5) return each.toArgb();
        return all[0] == null ? null : all[0].toArgb();
    }

    private void arrive(Drawable picture, Integer seed) {
        fromAccent = accent();
        fromInk = ink();
        fromGround = ground();
        before = art;
        art = picture == null ? null : picture.mutate();
        // Google's "content" colors: as strong as in the picture, at a fixed lightness.
        float strength = seed == null ? 0 : Tone.strength(seed);
        if (seed == null) plain();
        else {
            accent = Tone.of(seed, 90, strength);
            ink = Tone.of(seed, 10, strength);
            ground = Tone.of(seed, 10, strength / 8);
        }
        fade.snap(0);
        if (isShown()) fade.to(1);
        else fade.snap(1);
        paint();
        invalidate();
    }

    /** Without a picture it's the wallpaper's colors. */
    private void plain() {
        accent = Palette.color(getResources(), Role.PRIMARY_CONTAINER, false);
        ink = Palette.color(getResources(), Role.ON_PRIMARY_CONTAINER, false);
        int own = Palette.color(getResources(), Role.PRIMARY_CONTAINER, true);
        ground = Tone.of(own, 14, Tone.strength(own) / 3);
    }

    private float faded() { return Math.max(0, Math.min(1, fade.value())); }

    public int accent() { return Palette.blend(fromAccent, accent, faded()); }

    private int ink() { return Palette.blend(fromInk, ink, faded()); }

    private int ground() { return Palette.blend(fromGround, ground, faded()); }

    private void paint() {
        int accent = accent(), ink = ink();
        if (song != null && song.app != null) app.setImageTintList(song.appPlain ? ColorStateList.valueOf(accent) : null);
        chip.setTextColor(ink);
        Drawable sign = song == null ? null : song.deviceIcon;
        if (sign == null) sign = Symbol.of(getContext(), "mobile");
        else if (sign.getConstantState() != null) sign = sign.getConstantState().newDrawable(getResources());
        sign = sign.mutate();
        sign.setTint(ink);
        int side = Math.round(16 * dp);
        sign.setBounds(0, 0, side, side);
        chip.setCompoundDrawablesRelative(sign, null, null, null);
        chip.setCompoundDrawablePadding(Math.round(4 * dp));
        chip.invalidate();
        play.invalidate();
    }

    private boolean live = true, aside;

    /** While the panel is being rearranged it's only a picture. */
    public void live(boolean on) { live = on; }

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) { return live && !aside && super.dispatchTouchEvent(event); }

    /** Makes room for something else on the card. The picture stays. */
    public void aside(boolean on) {
        if (aside == on) return;
        aside = on;
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).animate().alpha(on ? 0 : 1).setDuration(on ? 100 : 200);
    }

    // ---- where everything goes

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec), h = MeasureSpec.getSize(heightSpec);
        if (MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED) h = Math.round(TALL * dp);
        else if (MeasureSpec.getMode(heightSpec) == MeasureSpec.AT_MOST) h = Math.min(h, Math.round(TALL * dp));
        arrange(w, h);
        setMeasuredDimension(w, h);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            Rect place = i < places.size() ? places.get(i) : null;
            if (place == null) continue;
            getChildAt(i).layout(place.left, place.top, place.right, place.bottom);
        }
    }

    private void arrange(int pw, int ph) {
        places.clear();
        while (places.size() < getChildCount()) places.add(new Rect());
        arranged = pw;
        float w = pw / dp, h = ph / dp;
        boolean flat = h < ROW, narrow = w < NARROW, roomy = h >= 168;
        boolean plays = play.getVisibility() == VISIBLE, chips = chip.getVisibility() == VISIBLE;
        int extras = song == null ? 0 : song.more.size();
        float top = roomy ? SIDE : 12, foot = h - (roomy ? 36 : 28);

        if (flat) {
            float mid = h / 2, right = w - SIDE;
            if (plays) {
                put(play, right + (PLAY_SLOT - PLAY_W) / 2 - PLAY_SLOT, mid - TOUCH / 2, PLAY_SLOT, TOUCH, true);
                right -= PLAY_W + 4;
            }
            boolean next = !narrow && song != null && song.forward != null, last = !narrow && w > 400 && song != null && song.back != null;
            show(forward, next);
            show(back, last);
            if (next) put(forward, right -= TOUCH, mid - TOUCH / 2, TOUCH, TOUCH, true);
            if (last) put(back, right -= TOUCH, mid - TOUCH / 2, TOUCH, TOUCH, true);
            show(app, !narrow);
            float left = SIDE;
            if (!narrow) {
                put(app, SIDE, mid - SIGN / 2, SIGN, SIGN, true);
                left += SIGN + SIDE;
            }
            hide(chip);
            hide(bar);
            for (Tap each : more) hide(each);
            words(left, right - 8 - left, mid - (artist.getVisibility() == VISIBLE ? 3 : -6));
            return;
        }

        show(app, true);
        put(app, SIDE, top, SIGN, SIGN, true);
        if (chips) {
            // Under a finger it's larger than it looks.
            CharSequence label = narrow || song == null ? "" : song.device;
            if (!TextUtils.equals(chip.getText(), label)) chip.setText(label);
            float side = 8 * dp;
            chip.setPaddingRelative(Math.round(side), 0, Math.round(narrow ? side - 4 * dp : side + 4 * dp), 0);
            chip.measure(MeasureSpec.makeMeasureSpec(Math.round((w - 2 * SIDE - SIGN - 16) * dp), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(Math.round(TOUCH * dp), MeasureSpec.EXACTLY));
            float wide = chip.getMeasuredWidth() / dp;
            put(chip, w - SIDE - wide, top - (TOUCH - SIGN) / 2, wide, TOUCH, true);
        }
        float mid = (top + SIGN + foot - 12) / 2 - (roomy ? 4 : 2);
        if (narrow) {
            words(SIDE, w - 2 * SIDE, mid);
            hide(bar);
            for (Tap each : more) hide(each);
            show(back, song != null && song.back != null);
            show(forward, song != null && song.forward != null);
            float step = (PLAY_SLOT + TOUCH) / 2;
            if (plays) put(play, w / 2 - PLAY_SLOT / 2, foot - TOUCH / 2, PLAY_SLOT, TOUCH, false);
            put(back, w / 2 - step - TOUCH / 2, foot - TOUCH / 2, TOUCH, TOUCH, false);
            put(forward, w / 2 + step - TOUCH / 2, foot - TOUCH / 2, TOUCH, TOUCH, false);
            return;
        }
        if (plays) put(play, w - SIDE - PLAY_SLOT, mid - TOUCH / 2, PLAY_SLOT, TOUCH, true);
        words(SIDE, w - 2 * SIDE - (plays ? PLAY_SLOT + 8 : 0), mid);

        // The time goes from left to right everywhere, so this row does, too.
        float left = 0, right = w, y = foot - TOUCH / 2;
        for (int i = extras - 1; i >= 0; i--) {
            boolean fits = right - TOUCH > 2 * TOUCH;
            show(more.get(i), fits);
            if (fits) put(more.get(i), right -= TOUCH, y, TOUCH, TOUCH, false);
        }
        boolean last = song != null && song.back != null, next = song != null && song.forward != null, moves = bar.known;
        show(back, last);
        show(forward, next);
        if (last) put(back, 0, y, TOUCH, TOUCH, false);
        left = last ? TOUCH : SIDE - INSET;
        if (next) put(forward, moves ? right -= TOUCH : left, y, TOUCH, TOUCH, false);
        else if (extras == 0) right = w - SIDE + INSET;
        put(passed, 0, y, TOUCH, TOUCH, false);
        put(whole, next ? right : Math.max(right - TOUCH, left), y, TOUCH, TOUCH, false);
        show(bar, moves && right - left > 2 * TOUCH);
        put(bar, left, y, right - left, TOUCH, false);
        bar.setPadding(Math.round(INSET * dp), 0, Math.round(INSET * dp), 0);
    }

    /** Title and artist. {@code line} is where the title's letters stand. */
    private void words(float left, float wide, float line) {
        boolean two = artist.getVisibility() == VISIBLE;
        word(title, left, wide, two ? line : line + LINE / 2 - 3);
        if (!two) return;
        float inset = 0, scale = title.getTextSize() / (16 * dp);
        if (explicit.getVisibility() == VISIBLE) {
            float side = 13 * scale;
            put(explicit, left, line + LINE * scale - side + 1, side, side, true);
            inset = side + 8;
        }
        word(artist, left + inset, wide - inset, line + LINE * scale);
    }

    private void word(TextView view, float left, float wide, float line) {
        view.measure(MeasureSpec.makeMeasureSpec(Math.max(0, Math.round(wide * dp)), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        put(view, left, line - view.getBaseline() / dp, wide, view.getMeasuredHeight() / dp, true);
    }

    private void put(View view, float left, float top, float wide, float tall, boolean mirror) {
        int w = Math.round(wide * dp), h = Math.round(tall * dp), x = Math.round(left * dp), y = Math.round(top * dp);
        view.measure(MeasureSpec.makeMeasureSpec(Math.max(0, w), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(Math.max(0, h), MeasureSpec.EXACTLY));
        if (mirror && getLayoutDirection() == LAYOUT_DIRECTION_RTL) x = arranged - x - w;
        places.get(indexOfChild(view)).set(x, y, x + w, y + h);
    }

    private static void show(View view, boolean on) { if ((view.getVisibility() == VISIBLE) != on) view.setVisibility(on ? VISIBLE : GONE); }

    private static void hide(View view) { show(view, false); }

    // ---- the picture behind it

    @Override protected void onDraw(Canvas canvas) {
        boolean more = fade.step();
        float mix = faded();
        if (mix < 1 && before != null) picture(canvas, before, 1);
        else canvas.drawColor(ground());
        if (art != null) picture(canvas, art, before == null || mix >= 1 ? 1 : mix);
        else if (mix < 1) canvas.drawColor(Palette.alpha(ground(), mix));
        int w = getWidth(), h = getHeight(), ground = ground();
        if ((art != null || before != null && mix < 1) && w > 0 && h > 0) {
            if (shade.getShader() == null || shaded != ground || shadedW != w || shadedH != h) {
                shade.setShader(new RadialGradient(w / 2f, h / 2f, Math.max(w, h) / 2f, Palette.alpha(ground, 0.65f), Palette.alpha(ground, 0.75f), Shader.TileMode.CLAMP));
                shaded = ground;
                shadedW = w;
                shadedH = h;
            }
            canvas.drawRect(0, 0, w, h, shade);
        }
        if (more) {
            paint();
            postInvalidateOnAnimation();
        } else if (mix >= 1) {
            before = null;
        }
    }

    /** As large as it has to be to cover everything. */
    private void picture(Canvas canvas, Drawable picture, float alpha) {
        int iw = picture.getIntrinsicWidth(), ih = picture.getIntrinsicHeight(), w = getWidth(), h = getHeight();
        if (iw <= 0 || ih <= 0) {
            iw = w;
            ih = h;
        }
        if (iw <= 0 || ih <= 0) return;
        float k = Math.max(w / (float) iw, h / (float) ih);
        int pw = Math.round(iw * k), ph = Math.round(ih * k);
        picture.setBounds((w - pw) / 2, (h - ph) / 2, (w + pw + 1) / 2, (h + ph + 1) / 2);
        picture.setAlpha(Math.round(255 * alpha));
        int save = canvas.save();
        canvas.clipRect(0, 0, w, h);
        picture.draw(canvas);
        canvas.restoreToCount(save);
    }

    // ---- time

    private final MediaController.Callback news = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState state) { bar.take(state); }

        @Override public void onMetadataChanged(MediaMetadata data) { bar.length(data); }

        @Override public void onSessionDestroyed() { follow(null); }
    };

    private void follow(MediaSession.Token token) {
        if (controller != null && token != null && token.equals(controller.getSessionToken())) return;
        if (controller != null) controller.unregisterCallback(news);
        controller = null;
        if (token != null && isAttachedToWindow()) {
            controller = new MediaController(getContext(), token);
            controller.registerCallback(news, MAIN);
        }
        bar.length(controller == null ? null : controller.getMetadata());
        bar.take(controller == null ? null : controller.getPlaybackState());
        if (controller == null) bar.stopped(song == null ? -1 : song.stopped);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (song != null) follow(song.token);
        bar.invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        follow(null);
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible) bar.invalidate();
    }

    private void scrub(boolean on) {
        if (scrubbing == on) return;
        scrubbing = on;
        passed.setVisibility(on ? VISIBLE : INVISIBLE);
        whole.setVisibility(on ? VISIBLE : INVISIBLE);
        back.setAlpha(on ? 0f : 1f);
        forward.setAlpha(on ? 0f : 1f);
    }

    private static CharSequence time(long millis) { return DateUtils.formatElapsedTime(Math.max(0, millis) / 1000); }

    /** The wavy bar. It is a real SeekBar, so dragging in a list that scrolls and TalkBack work as they do everywhere. */
    private final class Bar extends SeekBar implements SeekBar.OnSeekBarChangeListener {
        private final Motion wave = new Motion(0, 200, 1);
        private final Runnable look = this::invalidate;
        private PlaybackState state;
        private long length;
        boolean known;

        Bar(Context context) {
            super(context);
            setThumb(null);
            setProgressDrawable(null);
            setBackground(null);
            setSplitTrack(false);
            setMinHeight(0);
            setOnSeekBarChangeListener(this);
        }

        void length(MediaMetadata data) {
            length = data == null ? 0 : data.getLong(MediaMetadata.METADATA_KEY_DURATION);
            if (length > 0) setMax((int) Math.min(length, Integer.MAX_VALUE));
            update();
        }

        /** The app isn't there anymore: only show where it was. */
        void stopped(float at) {
            if (at < 0) return;
            boolean was = known;
            known = true;
            setEnabled(false);
            setMax(1000);
            setProgress(Math.round(1000 * Math.min(1, at)));
            if (!was) Player.this.requestLayout();
        }

        void take(PlaybackState now) {
            state = now;
            update();
        }

        private void update() {
            boolean was = known;
            known = length > 0 && state != null && state.getState() != PlaybackState.STATE_NONE;
            setEnabled(movable());
            if (known && !scrubbing) setProgress((int) Math.min(position(), Integer.MAX_VALUE));
            if (was != known) Player.this.requestLayout();
            invalidate();
        }

        private boolean movable() { return known && state != null && (state.getActions() & PlaybackState.ACTION_SEEK_TO) != 0; }

        private boolean running() { return state != null && state.getState() == PlaybackState.STATE_PLAYING; }

        private long position() {
            long at = state.getPosition(), since = state.getLastPositionUpdateTime();
            if (running() && since > 0) at += (long) ((SystemClock.elapsedRealtime() - since) * state.getPlaybackSpeed());
            return Math.max(0, Math.min(length, at));
        }

        /** Whether anybody could see it. Parts of the shade that are faded out are still drawn. */
        private boolean seen() {
            if (!isShown() || getWindowVisibility() != VISIBLE) return false;
            for (ViewParent up = getParent(); up instanceof View; up = up.getParent()) {
                View view = (View) up;
                if (view.getAlpha() * view.getTransitionAlpha() < 0.02f || view.getScaleX() == 0) return false;
            }
            return true;
        }

        @Override protected synchronized void onDraw(Canvas canvas) {
            if (!known) return;
            if (!scrubbing && running()) setProgress((int) Math.min(position(), Integer.MAX_VALUE));
            boolean seen = seen();
            float target = running() && !scrubbing ? 1 : 0;
            if (seen) wave.to(target);
            else wave.snap(target);
            boolean more = wave.step();
            float wide = getWidth() - getPaddingLeft() - getPaddingRight();
            canvas.save();
            canvas.translate(getPaddingLeft(), 0);
            Squiggle.draw(canvas, getHeight() / 2f, wide, getProgress() / (float) Math.max(1, getMax()), Math.max(0, wave.value()), SystemClock.uptimeMillis(), Color.WHITE,
                    Palette.alpha(Color.WHITE, 0.3f), movable(), getHeight() / 2f, dp);
            canvas.restore();
            removeCallbacks(look);
            if (!running() && !more) return;
            if (seen) postInvalidateOnAnimation();
            // Have a look now and then whether it can be seen again.
            else if (getWindowVisibility() == VISIBLE) postDelayed(look, 400);
        }

        @Override public CharSequence getAccessibilityClassName() { return SeekBar.class.getName(); }

        @Override public void onProgressChanged(SeekBar bar, int progress, boolean mine) {
            if (mine && scrubbing) passed.setText(time(progress));
        }

        @Override public void onStartTrackingTouch(SeekBar bar) {
            passed.setText(time(getProgress()));
            whole.setText(time(length));
            scrub(true);
            invalidate();
        }

        @Override public void onStopTrackingTouch(SeekBar bar) {
            MediaController now = controller;
            if (now != null && movable()) now.getTransportControls().seekTo(getProgress());
            // Until the app answers, count from here.
            if (state != null) state = new PlaybackState.Builder(state).setState(state.getState(), getProgress(), state.getPlaybackSpeed(), SystemClock.elapsedRealtime()).build();
            scrub(false);
            invalidate();
        }
    }

    // ---- buttons

    private static final class Tap extends ImageView {
        private Action action;

        Tap(Context context) {
            super(context);
            setScaleType(ScaleType.CENTER_INSIDE);
            setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), null, new ShapeDrawable(new OvalShape())));
            setImageTintList(ColorStateList.valueOf(Color.WHITE));
            setImageTintMode(PorterDuff.Mode.SRC_IN);
        }

        /** Going back and forward have Google's signs, whatever the app sends. Everything else keeps its own. */
        void set(Action now, long usual, String symbol) {
            Action old = action;
            action = now;
            if (now == null) {
                setVisibility(GONE);
                setOnClickListener(null);
                return;
            }
            float dp = getResources().getDisplayMetrics().density;
            boolean known = symbol != null && now.kind == usual;
            if (known) {
                if (old == null || old.kind != usual || getDrawable() == null) setImageDrawable(Symbol.of(getContext(), symbol));
            } else if (old == null || old.icon != now.icon || getDrawable() == null) {
                Drawable icon = now.icon;
                if (icon != null && icon.getConstantState() != null) icon = icon.getConstantState().newDrawable(getResources()).mutate();
                setImageDrawable(icon);
            }
            int pad = Math.round((TOUCH - (known ? SIGN : EXTRA)) / 2 * dp);
            setPadding(pad, pad, pad, pad);
            setScaleType(ScaleType.FIT_CENTER);
            setContentDescription(now.name);
            setEnabled(now.run != null);
            setImageAlpha(now.run != null ? 255 : 97);
            setOnClickListener(view -> { if (now.run != null) now.run.run(); });
            setVisibility(VISIBLE);
        }
    }

    /** Round while paused, a rounded square while playing. The sign changes with it. */
    private final class Play extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Motion square = new Motion(0, 500, 0.75f), press = new Motion(0, 1400, 0.9f);
        private final Drawable go, stop;
        private Action action;

        Play(Context context) {
            super(context);
            go = Symbol.of(context, "play");
            stop = Symbol.of(context, "pause");
        }

        void set(Action now, boolean same) {
            action = now;
            if (now == null) return;
            setContentDescription(now.name);
            setOnClickListener(view -> { if (now.run != null) now.run.run(); });
            setEnabled(now.run != null);
            float target = playing() ? 1 : 0;
            if (same && isShown()) square.to(target);
            else square.snap(target);
            invalidate();
        }

        /** The button says what it will do. */
        private boolean playing() { return action != null && action.kind != Action.PLAY; }

        @Override protected void drawableStateChanged() {
            super.drawableStateChanged();
            if (press == null) return;
            press.to(isPressed() ? 1 : 0);
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            boolean more = square.step() | press.step();
            float s = Math.max(0, Math.min(1.2f, square.value())), p = Math.max(0, Math.min(1, press.value()));
            float half = PLAY_W * dp / 2 * (1 - 0.04f * p), tall = PLAY_H * dp / 2 * (1 - 0.04f * p), round = tall + (SQUARE * dp - tall) * Math.min(s, 1.2f), x = getWidth() / 2f, y = getHeight() / 2f;
            fill.setColor(Palette.over(Palette.alpha(0xFF000000 | ink(), 0.12f * p), accent()));
            canvas.drawRoundRect(x - half, y - tall, x + half, y + tall, round, round, fill);
            float mix = Math.max(0, Math.min(1, s));
            boolean other = action != null && action.kind != Action.PLAY && action.kind != Action.PAUSE && action.icon != null;
            if (other) sign(canvas, action.icon, 1, x, y);
            else {
                sign(canvas, go, 1 - mix, x, y);
                sign(canvas, stop, mix, x, y);
            }
            if (more) postInvalidateOnAnimation();
        }

        private void sign(Canvas canvas, Drawable icon, float there, float x, float y) {
            if (there < 0.02f) return;
            float side = SIGN * dp / 2 * (0.7f + 0.3f * there);
            icon.setBounds(Math.round(x - side), Math.round(y - side), Math.round(x + side), Math.round(y + side));
            icon.setTint(ink());
            icon.setAlpha(Math.round(255 * there));
            icon.draw(canvas);
        }
    }

    /** What the sound's destination stands on: 24dp tall in a view that's larger, for the finger. */
    private final class Chip extends Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            float half = SIGN * dp / 2, y = b.exactCenterY();
            fill.setColor(accent());
            canvas.drawRoundRect(b.left, y - half, b.right, y + half, 12 * dp, 12 * dp, fill);
        }

        @Override public void setAlpha(int alpha) {}

        @Override public void setColorFilter(android.graphics.ColorFilter filter) {}

        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }
}

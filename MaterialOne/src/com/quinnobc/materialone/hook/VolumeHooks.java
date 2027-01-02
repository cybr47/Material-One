package com.quinnobc.materialone.hook;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.media.AudioManager;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.draw.RoundButton;
import com.quinnobc.materialone.draw.StatusIcons;
import com.quinnobc.materialone.draw.Symbol;
import com.quinnobc.materialone.draw.VolumeTrack;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Pixel's volume panel, built from One UI's own parts.
 *
 * One UI shows a lone slider floating over the screen, with its icon and a "more" button drawn on top of it. Google
 * puts them on a solid card instead: sound mode on top, then the slider, then live captions if there are any, then
 * "more". The slider, icon and "more" here are still One UI's, so mute, swiping out to all the sliders, headphones and
 * the safe volume warning work as before. We only move them, draw the slider, and add the other two buttons.
 *
 * The larger panel with every slider keeps its layout and gets the same sliders. Colours are in Overrides.
 * The always-on display's slider is left alone apart from its colours, since nothing else may light up there.
 */
final class VolumeHooks {
    private static final String V = "com.android.systemui.volume.";
    private static final String PANEL = V + "view.standard.VolumePanelView";
    private static final String WINDOW = V + "view.standard.VolumePanelWindow";
    private static final String ROW = V + "view.VolumeRowView";
    private static final String LEVEL = V + "view.SecRoundedCornerSeekBarDrawable";
    private static final String MOTION = V + "view.VolumePanelMotion";
    private static final String BLUR = V + "util.BlurEffect";
    private static final String ICON = V + "view.icon.VolumeIcon";
    private static final String PANEL_ICON = V + "view.icon.VPVolumeIcon";
    private static final String ACTION = "com.samsung.systemui.splugins.volume.VolumePanelAction";
    private static final String STATE = "com.samsung.systemui.splugins.extensions.VolumePanelStateExt";

    /** Google's sizes, in dp. */
    private static final int CARD = 60, CORNER = 30, EDGE = 6, GAP = 4, BUTTON = 48, LONGEST = 254, SHORTEST = 128;
    /** An icon at the top of a slider: its size, how far from the end, and how far from the next one. */
    private static final int SIGN = 20, INSET = 10, BETWEEN = 4;
    /** Room around the card. One UI grows and slides the whole window, so it can't fit tightly. */
    private static final int LEFT = 12, TOP = 18, RIGHT = 12, BOTTOM = 24;
    /** One UI's slider: how far down its window it starts, and how long it is. */
    private static final int STOCK_TOP = 18, STOCK_LENGTH = 210;

    private static final String OURS = "materialone_volume", SOLID = "materialone_card";
    private static boolean loggedPanel, loggedSlider;

    private static Class<?> motion, action, actionType, states;

    private VolumeHooks() {}

    static void hook(ClassLoader loader) {
        Entry.guard("volume slider", () -> {
            Class<?> level = XposedHelpers.findClass(LEVEL, loader);
            motion = XposedHelpers.findClass(MOTION, loader);
            Calls.hook(level, "draw", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Object slider = XposedHelpers.getAdditionalInstanceField(param.thisObject, OURS);
                    if (slider == null) return;
                    ((Slider) slider).draw((Canvas) param.args[0], ((Drawable) param.thisObject).getLevel() / 10000f);
                    param.setResult(null);
                }
            });
            Calls.hook(XposedHelpers.findClass(ROW, loader), "initialize", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guard("volume slider", () -> row((ViewGroup) param.thisObject, param.args[3]));
                }
            });
        });
        Entry.guard("volume icon", () -> {
            Class<?> ours = XposedHelpers.findClass(PANEL_ICON, loader);
            XposedBridge.hookAllConstructors(XposedHelpers.findClass(ICON, loader), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    // One UI's orange for "loud enough to hurt" was picked for a white slider.
                    if (ours.isInstance(param.thisObject)) Entry.guard("volume icon", () -> {
                        Resources res = ((View) param.thisObject).getResources();
                        XposedHelpers.setIntField(param.thisObject, "iconEarShockColor", Palette.color(res, Role.ERROR, !Palette.isNight(res)));
                    });
                }
            });
        });
        Entry.guard("volume panel", () -> {
            Class<?> panel = XposedHelpers.findClass(PANEL, loader), window = XposedHelpers.findClass(WINDOW, loader);
            action = XposedHelpers.findClass(ACTION + "$Builder", loader);
            actionType = XposedHelpers.findClass(ACTION + "$ActionType", loader);
            states = XposedHelpers.findClass(STATE, loader);
            Calls.hook(panel, "addVolumeRows", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Entry.guard("volume panel", () -> Card.of((ViewGroup) param.thisObject, true).arrange(param.args[0]));
                }
            });
            Calls.hook(panel, "dispatchTouchEvent", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    Entry.guard("volume touch", () -> {
                        Card card = Card.of((ViewGroup) param.thisObject, false);
                        if (card != null && card.touch((MotionEvent) param.args[0])) param.setResult(true);
                    });
                }
            });
            Calls.hook(panel, "onChanged", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guard("volume panel", () -> {
                        Card card = Card.of((ViewGroup) param.thisObject, false);
                        if (card == null) return;
                        card.showMode();
                        card.showCaptions(param.args[0]);
                    });
                }
            });
            Calls.hook(window, "onChanged", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guard("volume panel", () -> {
                        Card card = Card.of((ViewGroup) XposedHelpers.getObjectField(param.thisObject, "panelView"), false);
                        if (card != null) card.place((Dialog) param.thisObject);
                    });
                }
            });
            ShadeHooks.unInline(window, "onChanged");
            ShadeHooks.unInline(panel, "onChanged");
        });
        Entry.guard("volume blur", () -> {
            Class<?> blur = XposedHelpers.findClass(BLUR, loader);
            // One UI blurs behind the lone slider, or on phones that can't, takes a picture of what's there. The card is solid.
            XC_MethodHook none = new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args[0] != null && XposedHelpers.getAdditionalInstanceField(param.args[0], SOLID) != null) param.setResult(null);
                }
            };
            Calls.hook(blur, "setRealTimeBlur", none);
            Calls.hook(blur, "setCapturedBlur", none);
            ShadeHooks.unInline(XposedHelpers.findClass(PANEL + "$bind$3$1$1", loader), "run");
        });
    }

    static int track(Resources res) { return Overrides.groove(res, Palette.isNight(res)); }

    private static <T extends View> T find(View in, String name) {
        int id = in.getResources().getIdentifier(name, "id", ShadeHooks.SYSTEMUI);
        T view = id == 0 ? null : in.findViewById(id);
        if (view == null) throw new IllegalStateException("no " + name);
        return view;
    }

    private static int px(View view, float dp) { return Math.round(dp * view.getResources().getDisplayMetrics().density); }

    private static boolean alwaysOn(Object state) { return (Boolean) XposedHelpers.callStaticMethod(states, "isAODVolumePanel", state); }

    /** One UI has just built a slider, for the small panel, the large one or the one for two headphones. */
    static void row(ViewGroup row, Object state) {
        android.widget.SeekBar bar = find(row, "volume_seekbar");
        LayerDrawable layers = (LayerDrawable) bar.getProgressDrawable();
        Drawable level = layers.findDrawableByLayerId(android.R.id.progress);
        if (alwaysOn(state)) {
            // One UI fades the lower half, which would leave the icon on a colour it can't be read on.
            int end = XposedHelpers.getIntField(level, "endColor");
            XposedHelpers.setIntField(level, "startColor", end);
            XposedHelpers.setIntField(level, "gradientColor", end);
            XposedHelpers.callMethod(level, "onLevelChange", level.getLevel());
            return;
        }
        boolean alone = !(Boolean) XposedHelpers.callMethod(state, "isExpanded") && !XposedHelpers.getBooleanField(row, "isDualViewEnabled");
        View frame = find(row, "volume_seekbar_background"), padding = find(row, "volume_seekbar_container"), icons = find(row, "volume_icon_area"),
                icon = find(row, "volume_button"), status = find(row, "volume_panel_status_icon"), device = find(row, "volume_panel_bluetooth_device_icon");

        for (int i = 0; i < layers.getNumberOfLayers(); i++) if (layers.getId(i) == android.R.id.background) layers.getDrawable(i).setAlpha(0);
        Slider slider = new Slider(bar);
        XposedHelpers.setAdditionalInstanceField(level, OURS, slider);
        bar.setOnTouchListener((v, e) -> {
            int what = e.getActionMasked();
            if (what == MotionEvent.ACTION_DOWN) slider.track.hold(true);
            else if (what == MotionEvent.ACTION_UP || what == MotionEvent.ACTION_CANCEL) slider.track.hold(false);
            return false;
        });
        // Google's handle gets thinner instead of the whole slider growing.
        still(row, "touchDownAnimation", "getSeekBarTouchDownAnimation");
        still(row, "touchUpAnimation", "getSeekBarTouchUpAnimation");

        int length = alone ? px(row, length(row.getResources())) : frame.getLayoutParams().height, thickness = px(row, VolumeTrack.THICKNESS);
        frame.getLayoutParams().width = thickness;
        frame.getLayoutParams().height = length;
        bar.getLayoutParams().width = length;
        frame.setBackground(null);
        frame.setElevation(0);
        find(row, "volume_seekbar_outline_stroke").setBackground(null);
        find(row, "volume_seekbar_outline_stroke_expand").setBackground(null);
        if (alone) padding.setPadding(0, 0, 0, 0);

        // One UI's icon is at the bottom, Google's at the top. They're moved while drawing, so here it's only where each one is now.
        int start = padding.getPaddingBottom();
        int inside = icon.getPaddingBottom() + (icon.getLayoutParams().height - icon.getPaddingTop() - icon.getPaddingBottom()) / 2;
        slider.over(icons, icon, px(row, SIGN), ((ViewGroup.MarginLayoutParams) icons.getLayoutParams()).bottomMargin + inside - start);
        slider.over(status, status, status.getLayoutParams().height, ((ViewGroup.MarginLayoutParams) status.getLayoutParams()).bottomMargin + status.getLayoutParams().height / 2f - start);
        slider.over(device, device, device.getLayoutParams().height, length - ((ViewGroup.MarginLayoutParams) device.getLayoutParams()).topMargin - device.getLayoutParams().height / 2f);
        row.requestLayout();
    }

    /** Swaps one of One UI's grow animations for the same thing on a view nobody sees. */
    private static void still(View owner, String field, String maker) {
        XposedHelpers.setObjectField(owner, field, XposedHelpers.callStaticMethod(motion, maker, new View(owner.getContext())));
    }

    /** As long as Google's where there's room. */
    private static int length(Resources res) { return Math.max(SHORTEST, Math.min(LONGEST, room(res))); }

    private static int room(Resources res) { return res.getConfiguration().screenHeightDp - (TOP + 2 * EDGE + 2 * BUTTON + 2 * GAP + BOTTOM) - 48; }

    /** A slider's drawing, plus the icons that sit over it. */
    private static final class Slider {
        /** One of them: what to move, what to colour, how tall, and how far its middle is from the start of the slider. */
        private static final class Sign {
            final View place, picture;
            final float size, at, alpha;
            float up = Float.NaN;
            int tint;

            Sign(View place, View picture, float size, float at) {
                this.place = place;
                this.picture = picture;
                this.size = size;
                this.at = at;
                this.alpha = place.getAlpha();
            }
        }

        final VolumeTrack track;
        private final View bar;
        private final java.util.List<Sign> signs = new java.util.ArrayList<>();
        private Boolean filledSide;

        Slider(View bar) {
            this.bar = bar;
            this.track = new VolumeTrack(bar);
        }

        /** From the top down. */
        void over(View place, View picture, float size, float at) { signs.add(new Sign(place, picture, size, at)); }

        /**
         * At the end of the slider while the empty part has room for them, or else right under the handle on the filled part.
         * Only one of the two is ever too short.
         */
        private void settle(float filled, Resources res, boolean night) {
            float dp = res.getDisplayMetrics().density, needed = -BETWEEN * dp + 2 * INSET * dp, length = bar.getWidth();
            for (Sign sign : signs) if (sign.picture.getVisibility() == View.VISIBLE) needed += sign.size + BETWEEN * dp;
            float empty = length - filled - VolumeTrack.HANDLE * dp;
            boolean inside = empty < needed && filled > empty, moved = filledSide != null && filledSide != inside;
            filledSide = inside;
            float next = (inside ? filled : length) - INSET * dp;
            int ink = Palette.color(res, inside ? Role.ON_PRIMARY : Role.PRIMARY, night);
            for (Sign sign : signs) {
                if (sign.picture.getVisibility() != View.VISIBLE) continue;
                float up = sign.at - (next - sign.size / 2);
                next -= sign.size + BETWEEN * dp;
                if (up == sign.up && ink == sign.tint) continue;
                boolean recolor = ink != sign.tint;
                sign.up = up;
                sign.tint = ink;
                // Not while the slider is still drawing.
                sign.place.post(() -> {
                    sign.place.setTranslationY(sign.up);
                    if (recolor) color(sign.picture, sign.tint, inside);
                    if (!moved) return;
                    sign.place.setAlpha(0);
                    sign.place.animate().alpha(sign.alpha).setDuration(150).start();
                });
            }
        }

        /** One UI colours its large icon itself, also to warn about loud music. That's only right on the filled part. */
        private static void color(View picture, int ink, boolean inside) {
            if (picture instanceof ImageView) {
                ((ImageView) picture).setImageTintList(ColorStateList.valueOf(ink));
                return;
            }
            Paint paint = new Paint();
            paint.setColorFilter(new PorterDuffColorFilter(ink, PorterDuff.Mode.SRC_IN));
            picture.setLayerType(inside ? View.LAYER_TYPE_NONE : View.LAYER_TYPE_HARDWARE, inside ? null : paint);
        }

        void draw(Canvas canvas, float fraction) {
            Resources res = bar.getResources();
            boolean night = Palette.isNight(res);
            track.draw(canvas, fraction, Palette.color(res, Role.PRIMARY, night), VolumeHooks.track(res));
            settle(track.filled(fraction), res, night);
            if (loggedSlider) return;
            loggedSlider = true;
            Entry.log("volume slider on screen");
        }
    }

    /** A frame whose first child is always exactly as big as the frame. */
    private static final class Backed extends FrameLayout {
        Backed(Context context) { super(context); }

        @Override protected void onMeasure(int width, int height) {
            super.onMeasure(width, height);
            getChildAt(0).measure(MeasureSpec.makeMeasureSpec(getMeasuredWidth(), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(getMeasuredHeight(), MeasureSpec.EXACTLY));
        }
    }

    /** Google's card around the small panel. One per panel; One UI keeps the panel and refills it each time it opens. */
    private static final class Card {
        private final ViewGroup panel;
        private final Backed frame;
        private final LinearLayout column;
        private final ImageView mode, captions, more;
        private final AudioManager audio;
        private final View back;
        private boolean plain, opening;
        /** One of our buttons, while a finger is on it. */
        private View held;
        private int shown = -1, colors;
        private Boolean captioned;

        static Card of(ViewGroup panel, boolean make) {
            Object card = XposedHelpers.getAdditionalInstanceField(panel, OURS);
            if (card == null && make) XposedHelpers.setAdditionalInstanceField(panel, OURS, card = new Card(panel));
            return (Card) card;
        }

        private Card(ViewGroup panel) {
            this.panel = panel;
            Context context = panel.getContext();
            audio = context.getSystemService(AudioManager.class);
            ViewGroup host = find(panel, "volume_panel_view");
            ViewGroup rows = find(host, "volume_panel_row_container");
            more = find(host, "volume_panel_expand_button");

            frame = new Backed(context);
            back = new View(context);
            frame.addView(back, new FrameLayout.LayoutParams(0, 0));
            column = new LinearLayout(context);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setGravity(Gravity.CENTER_HORIZONTAL);
            column.setClipChildren(false);
            frame.addView(column);
            mode = new ImageView(context);
            mode.setScaleType(ImageView.ScaleType.CENTER);
            mode.setOnClickListener(v -> Entry.guard("sound mode", this::nextMode));
            captions = new ImageView(context);
            captions.setScaleType(ImageView.ScaleType.CENTER);
            captions.setVisibility(View.GONE);
            captions.setOnClickListener(v -> Entry.guard("live captions", () -> {
                v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
                send("ACTION_CAPTION_CHANGED");
            }));

            host.removeView(rows);
            host.removeView(more);
            column.addView(mode, button(0, GAP));
            column.addView(rows, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            // Between the two there's only what both leave free around themselves.
            column.addView(captions, button(GAP, -GAP));
            column.addView(more, button(GAP, 0));
            host.addView(frame, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT));

            more.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int inset = px(panel, (BUTTON - 24) / 2f);
            more.setPadding(inset, inset, inset, inset);
            // Google doesn't grow or shrink the panel; only the slider moves.
            still(panel, "touchDownAnimation", "getSeekBarTouchDownAnimation");
            still(panel, "touchUpAnimation", "getSeekBarTouchUpAnimation");
            still(panel, "keyDownAnimation", "getSeekBarKeyDownAnimation");
            still(panel, "keyUpAnimation", "getSeekBarKeyUpAnimation");
        }

        private LinearLayout.LayoutParams button(int above, int below) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(px(panel, BUTTON), px(panel, BUTTON));
            p.topMargin = px(panel, above);
            p.bottomMargin = px(panel, below);
            return p;
        }

        /** Runs just before One UI fills the panel, each time it opens and when it switches to another sound. */
        void arrange(Object state) {
            Dialog dialog = (Dialog) XposedHelpers.getObjectField(panel, "dialog");
            opening = dialog == null || !dialog.isShowing();
            plain = alwaysOn(state);
            FrameLayout.LayoutParams outer = (FrameLayout.LayoutParams) frame.getLayoutParams();
            if (plain) outer.setMargins(0, 0, 0, 0);
            else outer.setMargins(px(panel, LEFT), px(panel, TOP), px(panel, RIGHT), px(panel, BOTTOM));
            frame.setLayoutParams(outer);
            ViewGroup.LayoutParams inner = column.getLayoutParams();
            inner.width = plain ? ViewGroup.LayoutParams.WRAP_CONTENT : px(panel, CARD);
            column.setLayoutParams(inner);
            // Without "more" underneath, on the lock screen, the slider needs to clear the card's round end.
            int edge = plain ? 0 : px(panel, EDGE), end = more.getVisibility() == View.GONE ? px(panel, 4) : 0;
            column.setPadding(0, edge, 0, plain ? 0 : edge + end);
            back.setVisibility(plain ? View.INVISIBLE : View.VISIBLE);
            mode.setVisibility(plain ? View.GONE : View.VISIBLE);
            // One UI finds out whether the phone has them while the panel opens, so the very first time it can be without.
            if (opening) captions.setVisibility(!plain && more.getVisibility() != View.GONE && (Boolean) XposedHelpers.callMethod(state, "isCaptionComponentEnabled")
                    && room(panel.getResources()) >= LONGEST + BUTTON ? View.VISIBLE : View.GONE);
            if (!plain) {
                paint();
                showMode();
                showCaptions(state);
                if (!loggedPanel) {
                    loggedPanel = true;
                    Entry.log("volume panel on screen, slider " + length(panel.getResources()) + "dp, captions " + (captions.getVisibility() == View.VISIBLE ? "yes" : "no"));
                }
            }
        }

        private void paint() {
            Resources res = panel.getResources();
            boolean night = Palette.isNight(res);
            int accent = Palette.color(res, Role.PRIMARY, night);
            if (accent == colors) return;
            colors = accent;
            shown = -1;
            captioned = null;
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(Overrides.sound(res, night));
            shape.setCornerRadius(CORNER * res.getDisplayMetrics().density);
            back.setBackground(shape);
            more.setBackground(new RoundButton(res, 0, accent, 40, 0, null, null));
            more.setImageTintList(ColorStateList.valueOf(accent));
        }

        /** One UI has put the window where its own slider belongs. Ours keeps the same middle. */
        void place(Dialog dialog) {
            if (!opening || !dialog.isShowing()) return;
            opening = false;
            if (plain || frame.getVisibility() != View.VISIBLE || ((View) frame.getParent()).getVisibility() != View.VISIBLE) return;
            // What One UI is about to blur.
            View row = ((ViewGroup) column.getChildAt(1)).getChildAt(0);
            if (row != null) XposedHelpers.setAdditionalInstanceField(find(row, "volume_panel_blur"), SOLID, this);
            Window window = dialog.getWindow();
            WindowManager.LayoutParams at = window.getAttributes();
            int length = length(panel.getResources());
            int up = TOP + EDGE + BUTTON + GAP + length / 2 - STOCK_TOP - STOCK_LENGTH / 2;
            int tall = TOP + 2 * EDGE + 2 * BUTTON + 2 * GAP + length + BOTTOM + (captions.getVisibility() == View.VISIBLE ? BUTTON : 0), screen = panel.getResources().getConfiguration().screenHeightDp;
            at.y = Math.max(0, Math.min(at.y - px(panel, up), px(panel, screen - tall)));
            window.setAttributes(at);
        }

        /** One UI treats a tap anywhere else on the panel as "close", so ours has to get there first. */
        boolean touch(MotionEvent event) {
            int what = event.getActionMasked();
            boolean end = what == MotionEvent.ACTION_UP || what == MotionEvent.ACTION_CANCEL;
            if (what == MotionEvent.ACTION_DOWN) {
                held = plain ? null : inside(mode, event) ? mode : inside(captions, event) ? captions : null;
                if (held == null && !plain && inside(more, event)) more.setPressed(true);
            } else if (end) {
                more.setPressed(false);
            }
            if (held == null) return false;
            boolean on = inside(held, event);
            held.setPressed(!end && on);
            if (what == MotionEvent.ACTION_DOWN || end) send("ACTION_TOUCH_PANEL");
            if (what == MotionEvent.ACTION_UP && on) held.performClick();
            if (end) held = null;
            return true;
        }

        private static boolean inside(View view, MotionEvent event) {
            if (!view.isShown()) return false;
            int[] at = new int[2];
            view.getLocationOnScreen(at);
            float x = event.getRawX() - at[0], y = event.getRawY() - at[1];
            return x >= 0 && y >= 0 && x < view.getWidth() && y < view.getHeight();
        }

        /** The same messages One UI's own buttons send. ACTION_TOUCH_PANEL goes out on every touch, to restart the closing timer. */
        private void send(String what) {
            Object message = XposedHelpers.newInstance(action, XposedHelpers.getStaticObjectField(actionType, what));
            message = XposedHelpers.callMethod(XposedHelpers.callMethod(message, "isFromOutside", true), "build");
            XposedHelpers.callMethod(XposedHelpers.getObjectField(panel, "storeInteractor"), "sendAction", message, false);
        }

        void showCaptions(Object state) {
            if (state == null || captions.getVisibility() != View.VISIBLE) return;
            boolean on = (Boolean) XposedHelpers.callMethod(state, "isCaptionEnabled");
            if (captioned != null && captioned == on) return;
            captioned = on;
            Resources res = panel.getResources();
            boolean night = Palette.isNight(res);
            captions.setImageDrawable(new RoundButton(res, on ? Palette.color(res, Role.PRIMARY, night) : Overrides.groove(res, night),
                    Palette.color(res, on ? Role.ON_PRIMARY : Role.ON_SURFACE, night), 40, 24, null, Symbol.of(panel.getContext(), on ? "subtitles" : "subtitles_off")).squared());
            int id = res.getIdentifier("av_live_captions", "string", ShadeHooks.SYSTEMUI);
            if (id != 0) captions.setContentDescription(res.getString(id));
            captions.setSelected(on);
        }

        /** Sound, vibrate, mute, and round again. The same call as One UI's quick settings button. */
        private void nextMode() {
            int now = mode(), next = now == AudioManager.RINGER_MODE_NORMAL ? AudioManager.RINGER_MODE_VIBRATE
                    : now == AudioManager.RINGER_MODE_VIBRATE ? AudioManager.RINGER_MODE_SILENT : AudioManager.RINGER_MODE_NORMAL;
            Vibrator vibrator = panel.getContext().getSystemService(Vibrator.class);
            if (next == AudioManager.RINGER_MODE_VIBRATE && (vibrator == null || !vibrator.hasVibrator())) next = AudioManager.RINGER_MODE_SILENT;
            XposedHelpers.callMethod(audio, "setRingerModeInternal", next);
            mode.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
            showMode();
        }

        private int mode() { return (Integer) XposedHelpers.callMethod(audio, "getRingerModeInternal"); }

        void showMode() {
            if (plain) return;
            int now = mode();
            if (now == shown) return;
            shown = now;
            Resources res = panel.getResources();
            boolean night = Palette.isNight(res);
            String icon = now == AudioManager.RINGER_MODE_NORMAL ? "ic_volume_ringer" : now == AudioManager.RINGER_MODE_VIBRATE ? "ic_volume_ringer_vibrate" : "ic_volume_ringer_mute";
            String text = now == AudioManager.RINGER_MODE_NORMAL ? "volume_ringer_status_normal" : now == AudioManager.RINGER_MODE_VIBRATE ? "volume_ringer_status_vibrate" : "volume_ringer_status_silent";
            // The bells One UI has on its own notification slider. The others are Google's old ones.
            Drawable bell = StatusIcons.bell(res, now == AudioManager.RINGER_MODE_NORMAL ? StatusIcons.RINGS : now == AudioManager.RINGER_MODE_VIBRATE ? StatusIcons.VIBRATES : StatusIcons.MUTED, ShadeHooks.SYSTEMUI, 24);
            Drawable drawable = bell != null ? bell : panel.getContext().getDrawable(res.getIdentifier(icon, "drawable", ShadeHooks.SYSTEMUI)).mutate();
            RoundButton button = new RoundButton(res, Palette.color(res, Role.PRIMARY, night), Palette.color(res, Role.ON_PRIMARY, night), 40, bell != null ? 24 : 20, null, drawable);
            mode.setImageDrawable(button);
            int id = res.getIdentifier(text, "string", ShadeHooks.SYSTEMUI);
            if (id != 0) mode.setContentDescription(res.getString(id));
        }
    }
}

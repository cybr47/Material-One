package com.quinnobc.materialone.hook;

import android.annotation.SuppressLint;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.BlendMode;
import android.graphics.BlendModeColorFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.draw.PadKey;
import com.quinnobc.materialone.draw.PinDot;

import java.lang.ref.WeakReference;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * Pixel's PIN pad and shortcuts on One UI's lock screen. The lock icon is artwork, so it's swapped in ResourceHooks.
 *
 * Everything here only changes what's painted, after One UI has styled its own views. Keys keep One UI's click
 * listeners, and nothing here looks at, or passes on, what's typed.
 */
final class LockHooks {
    private static final String KEYGUARD = "com.android.keyguard.", WIDGET = "com.android.systemui.widget.";
    /** Material Symbols (Rounded, filled, weight 700; Apache 2.0). */
    private static final String BACKSPACE = "m561-425 68 67q11 12 26.5 12t27.5-12q12-12 12-28t-12-28l-67-66 66-67q12-12 12-27.5t-12-27Q670-613 654-613t-27 11l-66 67-68-68q-12-11-27-11t-27 11.5Q427-591 427-575t12 28l67 67-68 67q-12 12-11.5 27t12.5 27q12 12 28 12t28-12l66-66ZM359-135q-23 0-43-10t-33-28L97-424q-19-25-19-56t19-56l185-251q13-18 33-28.5t43-10.5h454q40 0 67.5 27.5T907-731v502q0 40-27.5 67T812-135H359Z",
            ENTER = "M645-433H182q-20 0-33.5-13.5T135-480q0-20 13.5-33.5T182-527h463L447-725q-14-14-14.5-33.5T446-793q14-14 34-13.5t34 14.5l278 278q7 7 11 16t4 18q0 9-4 18t-11 16L513-168q-15 15-34 15t-33-15q-14-14-14-33t14-33l199-199Z";

    private static boolean loggedPad, loggedShortcut;
    /** View.semSetBlurInfo, which only a Galaxy has. */
    private static Method blur;

    private LockHooks() {}

    static void hook(ClassLoader loader) {
        try {
            blur = View.class.getMethod("semSetBlurInfo", Class.forName("android.view.SemBlurInfo"));
        } catch (ReflectiveOperationException e) {
            blur = null;
        }
        Entry.guard("lock screen PIN pad", () -> pad(loader));
        Entry.guard("lock screen PIN shapes", () -> dots(loader));
        Entry.guard("lock screen emergency button", () -> emergency(loader));
        Entry.guard("lock screen shortcuts", () -> shortcuts(loader));
    }

    /**
     * Each pair is a background and what goes on it. In dark mode keys are see-through on a Pixel, over the shade's sheet. One UI's screen behind them is
     * dark in light mode as well, and there they have to be solid to stay light.
     */
    static int key(Resources res, boolean night) {
        if (night && Overrides.exact) return Palette.mix(res, Palette.LAYER, true);
        return night ? Palette.blend(Palette.color(res, Role.CONTAINER_HIGH, true), Palette.color(res, Role.PRIMARY_CONTAINER, true), 0.4f)
                : Palette.blend(Palette.color(res, Role.SURFACE_BRIGHT, false), Palette.color(res, Role.PRIMARY_CONTAINER, false), 0.7f);
    }

    static int keyInk(Resources res, boolean night) { return night && Overrides.exact ? Palette.color(res, Role.ON_SURFACE, true) : Palette.color(res, Role.ON_PRIMARY_CONTAINER, night); }

    /** Delete, OK and emergency call: a step stronger than the numbers. */
    static int action(Resources res, boolean night) { return night && Overrides.exact ? Palette.mix(res, Palette.LAYER_3, true) : Palette.color(res, night ? Role.PRIMARY_CONTAINER : Role.PRIMARY, true); }

    static int actionInk(Resources res, boolean night) { return night && Overrides.exact ? Palette.color(res, Role.ON_SURFACE, true) : Palette.color(res, night ? Role.ON_PRIMARY_CONTAINER : Role.ON_PRIMARY, true); }

    /** Under a finger. */
    private static int lit(Resources res, boolean night) { return Palette.color(res, night && Overrides.exact ? Role.PRIMARY_CONTAINER : Role.PRIMARY, night); }

    private static int litInk(Resources res, boolean night) { return Palette.color(res, night && Overrides.exact ? Role.ON_PRIMARY_CONTAINER : Role.ON_PRIMARY, night); }

    private static void pad(ClassLoader loader) throws Exception {
        Class<?> number = XposedHelpers.findClass(KEYGUARD + "SecNumPadKey", loader);
        Class<?> button = XposedHelpers.findClass(KEYGUARD + "NumPadButton", loader);
        Class<?> controller = XposedHelpers.findClass(KEYGUARD + "KeyguardSecPinBasedInputViewController", loader);
        Class<?> pin = XposedHelpers.findClass(KEYGUARD + "KeyguardSecPinViewController", loader);
        Class<?> text = XposedHelpers.findClass(WIDGET + "SystemUITextView", loader);
        Class<?> image = XposedHelpers.findClass(WIDGET + "SystemUIImageButton", loader);
        Field picture = XposedHelpers.findField(number, "mIsImagePinLock"), digit = XposedHelpers.findField(number, "mDigitText"),
                letters = XposedHelpers.findField(number, "mKlondikeText");
        Field keys = XposedHelpers.findField(controller, "mButtons"), themed = XposedHelpers.findField(controller, "mIsImagePinLock"), delete = XposedHelpers.findField(controller, "mDeleteButton"),
                enter = XposedHelpers.findField(controller, "mOkButton");

        Calls.hook(number, "updateViewStyle", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("PIN key", () -> {
                    View key = (View) param.thisObject;
                    // A theme that draws its own number pictures keeps them.
                    if (picture.getBoolean(key)) return;
                    number(key, (TextView) digit.get(key), (TextView) letters.get(key));
                });
            }
        });
        // One UI colours the text again whenever the wallpaper or a theme changes.
        Calls.hook(text, "updateTextView", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                TextView view = (TextView) param.thisObject;
                if (number.isInstance(view.getParent())) Entry.guard("PIN digit", () -> digit(view));
                else if (view.getBackground() instanceof PadKey) blank(view);
            }
        });
        // This styles the numbers first and then turns on live blur for every key. On a Galaxy that blur takes over as
        // the view's background, so the whole pad has to be dressed after it.
        XC_MethodHook dress = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("PIN pad", () -> {
                    if (themed.getBoolean(param.thisObject)) return;
                    Object pad = keys.get(param.thisObject);
                    View ok = (View) enter.get(param.thisObject), del = (View) delete.get(param.thisObject);
                    Entry.Step all = () -> {
                        for (int i = 0; pad != null && i < Array.getLength(pad); i++) {
                            View key = (View) Array.get(pad, i);
                            if (number.isInstance(key)) number(key, (TextView) digit.get(key), (TextView) letters.get(key));
                        }
                        if (del != null) button(del, false);
                        if (ok != null) {
                            button(ok, true);
                            ready(param.thisObject, ok);
                        }
                    };
                    all.run();
                    if (del == null || pad == null) return;
                    // Anything that put its own background back by the next frame loses it again.
                    del.post(() -> Entry.guard("PIN pad", () -> {
                        boolean bare = !(del.getBackground() instanceof PadKey) || ok != null && !(ok.getBackground() instanceof PadKey);
                        for (int i = 0; i < Array.getLength(pad); i++) {
                            View key = (View) Array.get(pad, i);
                            bare |= number.isInstance(key) && !(key.getBackground() instanceof PadKey);
                        }
                        if (bare) all.run();
                    }));
                    check(pad, del, ok);
                });
            }
        };
        Calls.hook(controller, "applyButtonBackground", dress);
        // Taking the blur away, as the pad closes, can leave a key with no background at all. The compiler added a
        // number to this one's name, so it's found by how it starts.
        for (Method m : controller.getDeclaredMethods()) if (m.getName().startsWith("clearBlurInfo")) Calls.hook(controller, m.getName(), dress);
        // Too few digits for OK. One UI makes the whole key see-through then, and the PIN screen has its own way of doing it.
        XC_MethodHook enough = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("PIN pad's OK", () -> {
                    View ok = (View) enter.get(param.thisObject);
                    if (ok != null && !themed.getBoolean(param.thisObject)) ready(param.thisObject, ok);
                });
            }
        };
        Calls.hook(controller, "setOkButtonEnabled", enough);
        Calls.hook(pin, "setOkButtonEnabled", enough);
        Calls.hook(image, "updateButtonImage", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                View view = (View) param.thisObject;
                // Only one that's already ours: before that, One UI may be showing a theme's picture.
                if (button.isInstance(view) && view.getBackground() instanceof PadKey) Entry.guard("PIN button", () -> button(view, isEnter(view)));
            }
        });
    }

    /** Once per restart, what's really on every key a moment after the pad opened. Screenshots of this screen are blocked. */
    private static void check(Object pad, View del, View ok) {
        if (loggedPad || !del.isShown()) return;
        loggedPad = true;
        del.postDelayed(() -> Entry.guard("PIN pad check", () -> {
            float dp = del.getResources().getDisplayMetrics().density;
            StringBuilder s = new StringBuilder("PIN pad on screen, ").append(Palette.isNight(del.getResources()) ? "dark" : "light").append(", keys ").append(Math.round(del.getWidth() / dp)).append("dp:");
            for (int i = 0; i < Array.getLength(pad) + 2; i++) {
                View v = i < Array.getLength(pad) ? (View) Array.get(pad, i) : i == Array.getLength(pad) ? del : ok;
                if (v == null) continue;
                Drawable b = v.getBackground(), f = v.getForeground();
                s.append(' ').append(b == null ? "none" : b.getClass().getSimpleName()).append('@').append(b == null ? 0 : b.getAlpha());
                if (f != null) s.append('+').append(f.getClass().getSimpleName());
            }
            if (ok != null) s.append("; OK ").append(ok.getVisibility() == View.VISIBLE ? "at " + ok.getAlpha() + (ok.isClickable() ? "" : ", waiting for digits") : "not needed");
            Entry.log(s.toString());
        }), 1200);
    }

    /** Gives a view a background for good: Samsung's blur is one too, and has to go first. */
    private static void wear(View view, Drawable look) {
        if (look instanceof PadKey && ((PadKey) look).looksLike(view.getBackground())) {
            // An opening that was cut short leaves it half faded.
            view.getBackground().setAlpha(255);
            view.setForeground(null);
            return;
        }
        if (blur != null) {
            try {
                blur.invoke(view, (Object) null);
            } catch (ReflectiveOperationException e) {
                // It stays underneath, and what's on top is opaque.
            }
        }
        if (look instanceof PadKey && view.getBackground() instanceof PadKey) ((PadKey) look).faint(((PadKey) view.getBackground()).isFaint());
        view.setBackground(look);
        view.setForeground(null);
    }

    private static void number(View key, TextView digit, TextView letters) {
        Resources res = key.getResources();
        boolean night = Palette.isNight(res);
        wear(key, new PadKey(res, key(res, night), 0, lit(res, night), 0, null).with(digit));
        digit(digit);
        digit(letters);
    }

    /** Over a busy wallpaper One UI puts a shadow behind its text. On a key of its own color it only looks smudged. */
    private static void digit(TextView view) {
        view.setTextColor(ink(view.getResources()));
        view.setShadowLayer(0, 0, 0, 0);
    }

    /** The OK key is a text view, and has an arrow now. The shadow is drawn even when the text itself is see-through. */
    private static void blank(TextView view) {
        view.setTextColor(0);
        view.setShadowLayer(0, 0, 0, 0);
        if (view.length() == 0) return;
        // TalkBack goes on reading it out.
        if (view.getContentDescription() == null) view.setContentDescription(view.getText().toString());
        view.setText("");
    }

    /** Whether there are enough digits for OK. The key keeps its color then as well, and only the arrow is faint. */
    private static void ready(Object controller, View ok) throws ReflectiveOperationException {
        if (!(ok.getBackground() instanceof PadKey)) return;
        boolean on = ok.isClickable();
        ((PadKey) ok.getBackground()).faint(!on);
        // With "Confirm PIN without tapping OK" there's nothing to press, and a Pixel has no key there.
        boolean needless = itself(controller);
        if (needless) {
            ok.setVisibility(View.INVISIBLE);
            hidden = new WeakReference<>(ok);
        } else if (hidden.get() == ok) {
            hidden.clear();
            if (ok.getVisibility() == View.INVISIBLE) ok.setVisibility(View.VISIBLE);
        }
        // Below 1, because One UI's own check for the Enter key on a keyboard is this number.
        if (!on && minded(ok)) ok.setAlpha(ALMOST);
    }

    /**
     * One UI tells from how see-through the key is that there's nothing to send yet. A key that stays solid needs a check of
     * its own, or a keyboard could send an empty PIN. Without that check it doesn't become solid.
     */
    private static boolean minded(View ok) {
        Object listener = XposedHelpers.getObjectField(XposedHelpers.callMethod(ok, "getListenerInfo"), "mOnClickListener");
        if (listener == null) return false;
        if (minded == listener.getClass()) return true;
        Calls.hook(listener.getClass(), "onClick", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                View view = (View) param.args[0];
                if (view.getBackground() instanceof PadKey && ((PadKey) view.getBackground()).isFaint()) param.setResult(null);
            }
        });
        minded = listener.getClass();
        return true;
    }

    private static Class<?> minded;
    private static final float ALMOST = 0.9999f;
    private static WeakReference<View> hidden = new WeakReference<>(null);

    /** One UI's own question, from its own setOkButtonEnabled. Only the PIN screen has it, not the ones for a SIM card. */
    private static boolean itself(Object controller) throws ReflectiveOperationException {
        Method digits = XposedHelpers.findMethodExactIfExists(controller.getClass(), "getDigitsPIN", int.class);
        if (digits == null || !"PIN".equals(String.valueOf(XposedHelpers.getObjectField(controller, "mSecurityMode")))) return false;
        Object user = XposedHelpers.callMethod(XposedHelpers.getObjectField(controller, "mSelectedUserInteractor"), "getSelectedUserId");
        return (Integer) digits.invoke(controller, user) > 0;
    }

    /** Numbers follow their key: a pressed key passes its state on to the text inside. */
    private static ColorStateList ink(Resources res) {
        boolean night = Palette.isNight(res);
        return new ColorStateList(new int[][]{{android.R.attr.state_pressed}, {}}, new int[]{litInk(res, night), keyInk(res, night)});
    }

    private static void button(View view, boolean enter) {
        Resources res = view.getResources();
        boolean night = Palette.isNight(res);
        wear(view, new PadKey(res, action(res, night), actionInk(res, night), lit(res, night), litInk(res, night), enter ? ENTER : BACKSPACE));
        // The glyph is part of the background now. The button keeps its description for TalkBack.
        if (view instanceof ImageView) ((ImageView) view).setImageDrawable(null);
        else if (view instanceof TextView) blank((TextView) view);
    }

    private static boolean isEnter(View view) {
        try {
            return view.getId() != View.NO_ID && view.getResources().getResourceEntryName(view.getId()).startsWith("key_enter");
        } catch (Resources.NotFoundException e) {
            return false;
        }
    }

    /** One UI's dots, in shapes. The digit it shows for a moment, if that's switched on in Settings, stays as it is. */
    private static void dots(ClassLoader loader) {
        Class<?> owner = XposedHelpers.findClass(KEYGUARD + "PasswordTextView", loader);
        Class<?> pin = XposedHelpers.findClass(KEYGUARD + "SecPasswordTextView", loader);
        Class<?> state = XposedHelpers.findClass(KEYGUARD + "PasswordTextView$CharState", loader);
        Field chars = XposedHelpers.findField(owner, "mTextChars"), padding = XposedHelpers.findField(owner, "mCharPadding"), ink = XposedHelpers.findField(owner, "mDrawPaint");
        Field dot = XposedHelpers.findField(state, "currentDotSizeFactor"), wide = XposedHelpers.findField(state, "currentWidthFactor");
        Paint shape = new Paint(Paint.ANTI_ALIAS_FLAG), nothing = new Paint();
        nothing.setColor(0);
        Calls.hook(owner, "onDraw", new XC_MethodHook() {
            private float[] sizes;

            @Override protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                sizes = null;
                if (!pin.isInstance(param.thisObject)) return;
                // Leave One UI nothing but the digit to draw. Put back right after, on the same thread.
                List<?> list = (List<?>) chars.get(param.thisObject);
                float[] kept = new float[list.size()];
                for (int i = 0; i < kept.length; i++) {
                    kept[i] = dot.getFloat(list.get(i));
                    dot.setFloat(list.get(i), 0);
                }
                sizes = kept;
            }

            @Override protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                float[] kept = sizes;
                sizes = null;
                if (kept == null) return;
                View view = (View) param.thisObject;
                List<?> list = (List<?>) chars.get(view);
                for (int i = 0; i < kept.length; i++) dot.setFloat(list.get(i), kept[i]);
                if (kept.length == 0) return;
                // The same row One UI lays out: each place is as wide as a zero, with a gap between, centered.
                float each = ((Rect) XposedHelpers.callMethod(view, "getCharBounds")).width(), gap = padding.getInt(view), row = 0;
                for (int i = 0; i < kept.length; i++) row = (int) (row + (i == 0 ? 0 : gap * wide.getFloat(list.get(i)))) + each * wide.getFloat(list.get(i));
                float x = (view.getWidth() - row) / 2;
                if (x <= 0) x = view.getWidth() - view.getPaddingRight() - row;
                float y = view.getPaddingTop() + (view.getHeight() - view.getPaddingTop() - view.getPaddingBottom()) / 2f;
                int color = ((Paint) ink.get(view)).getColor();
                // White or dark is what One UI worked out for this wallpaper; the palette has a tint for each.
                boolean pale = Color.luminance(color) > 0.5f;
                shape.setColor(Palette.alpha(Palette.color(view.getResources(), Role.PRIMARY_CONTAINER, !pale), Color.alpha(color) / 255f));
                float radius = 6.8f * view.getResources().getDisplayMetrics().density;
                for (int i = 0; i < kept.length; i++) {
                    float w = wide.getFloat(list.get(i)), size = kept[i];
                    if (size > 0) PinDot.draw((Canvas) param.args[0], shape, i, x + each * w / 2, y, radius, Math.min(1, size));
                    x += (each + gap) * w;
                }
            }
        });
    }

    private static void emergency(ClassLoader loader) {
        Class<?> button = XposedHelpers.findClass(KEYGUARD + "EmergencyButton", loader);
        Class<?> controller = XposedHelpers.findClass(KEYGUARD + "EmergencyButtonController", loader);
        Field view = XposedHelpers.findField(controller, "mView");
        Calls.hook(XposedHelpers.findClass(WIDGET + "SystemUIButton", loader), "updateButtonColor", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (button.isInstance(param.thisObject)) Entry.guard("emergency button", () -> emergency((TextView) param.thisObject));
            }
        });
        for (String step : new String[]{"applyEmergencyButtonBlur", "clearEmergencyButtonBlur"}) {
            Calls.hook(controller, step, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    Entry.guard("emergency button", () -> emergency((TextView) view.get(param.thisObject)));
                }
            });
        }
    }

    private static void emergency(TextView view) {
        Resources res = view.getResources();
        boolean night = Palette.isNight(res);
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(action(res, night));
        pill.setCornerRadius(1000);
        int left = view.getPaddingLeft(), top = view.getPaddingTop(), right = view.getPaddingRight(), bottom = view.getPaddingBottom();
        wear(view, new RippleDrawable(ColorStateList.valueOf(Palette.alpha(actionInk(res, night), 0.16f)), pill, null));
        view.setPadding(left, top, right, bottom);
        view.setTextColor(actionInk(res, night));
    }

    /** A Pixel's shortcuts sit on a tonal circle; one that's switched on, like the flashlight, lights up. */
    @SuppressLint("DiscouragedPrivateApi")
    private static void shortcuts(ClassLoader loader) {
        Class<?> owner = XposedHelpers.findClass("com.android.systemui.statusbar.KeyguardSecAffordanceView", loader);
        Field manager = XposedHelpers.findField(owner, "mShortcutManager"), right = XposedHelpers.findField(owner, "mRight"),
                lit = XposedHelpers.findField(owner, "mIsTaskTypeShortcutEnabled"), cx = XposedHelpers.findField(owner, "mCenterX"), cy = XposedHelpers.findField(owner, "mCenterY");
        Paint circle = new Paint(Paint.ANTI_ALIAS_FLAG);
        Calls.hook(owner, "onDraw", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                ImageView view = (ImageView) param.thisObject;
                Drawable icon = view.getDrawable();
                // One UI tints the icons it draws in one colour. An AR emoji counts as one but isn't tinted, and with
                // Reduce transparency on the colour is baked in and One UI draws a circle of its own.
                if (icon == null || !(icon.getColorFilter() instanceof BlendModeColorFilter)) return;
                // An app's own full-colour icon isn't on a circle in One UI either.
                if (!(Boolean) XposedHelpers.callMethod(manager.get(view), "isMonotoneIcon", right.getBoolean(view) ? 1 : 0)) return;
                Resources res = view.getResources();
                boolean night = Palette.isNight(res), on = lit.getBoolean(view);
                circle.setColor(on ? Palette.color(res, Role.PRIMARY, night) : night && Overrides.exact ? Palette.color(res, Role.CONTAINER, true) : key(res, night));
                ((Canvas) param.args[0]).drawCircle(((Number) cx.get(view)).floatValue(), ((Number) cy.get(view)).floatValue(), view.getWidth() / 2f, circle);
                int ink = on ? Palette.color(res, Role.ON_PRIMARY, night) : keyInk(res, night);
                if (((BlendModeColorFilter) icon.getColorFilter()).getColor() != ink) {
                    icon.setColorFilter(new BlendModeColorFilter(ink, BlendMode.SRC_IN));
                }
                if (loggedShortcut) return;
                loggedShortcut = true;
                Entry.log("lock screen shortcut on screen, " + Math.round(view.getWidth() / res.getDisplayMetrics().density) + "dp");
            }
        });
    }
}

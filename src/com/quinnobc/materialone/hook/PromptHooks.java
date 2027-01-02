package com.quinnobc.materialone.hook;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.core.Status;
import com.quinnobc.materialone.draw.PromptIcon;
import com.quinnobc.materialone.ui.Fonts;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * What an app shows to ask for your fingerprint, PIN, password or pattern. On One UI that's an app of its own, not SystemUI. Sizes are those of
 * Android's prompt, which SystemUI still has. Only the look changes: nothing here takes part in checking anything.
 */
final class PromptHooks {
    static final String APP = Status.PROMPT_APP;
    private static final String PROMPT = APP + ".prompt.";
    /** Android's: the corner of the sheet, its logo, and the most it's allowed to grow. */
    private static final int CORNER = 28, LOGO = 32, WIDEST = 480;
    private static boolean starting;

    private PromptHooks() {}

    static void hook(ClassLoader loader) {
        Class<?> utils = XposedHelpers.findClass(APP + ".Utils", loader);
        Class<?> helper = XposedHelpers.findClass(PROMPT + "BiometricPromptGuiHelper", loader);
        // Live blur here, unless it's turned off. A Pixel has a plain sheet.
        Calls.hook(utils, "applyDialogBlurEffect", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guard("prompt's sheet", () -> {
                    View view = (View) param.args[1];
                    if (view != null) sheet(view, (int) param.args[2]);
                    param.setResult(null);
                });
            }
        });
        Calls.hook(helper, "getPromptWidth", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("prompt's width", () -> {
                    Context context = (Context) XposedHelpers.getObjectField(param.thisObject, "mContext");
                    float dp = context.getResources().getDisplayMetrics().density;
                    int screen = (int) XposedHelpers.callStaticMethod(utils, "getDisplayWidth", context);
                    param.setResult(Math.round(Math.min(screen - 16 * dp, WIDEST * dp)));
                });
            }
        });
        // It asks for the app's icon at the size it was going to show it.
        Calls.hook(utils, "dipToPixel", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (starting && (double) param.args[1] == 24) param.args[1] = (double) LOGO;
            }
        });
        Calls.hook(helper, "initPrompt", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) { starting = true; }

            @Override protected void afterHookedMethod(MethodHookParam param) {
                starting = false;
                Entry.guard("prompt", () -> dress(param.thisObject));
            }
        });
        Calls.hook(helper, "updateButtonStyle", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("prompt's button", () -> button((Button) param.args[0]));
            }
        });
        Calls.hook(XposedHelpers.findClass(PROMPT + "FingerprintPromptGuiHelper", loader), "updateIcon$1", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("prompt's icon", () -> icon((ImageView) XposedHelpers.getObjectField(param.thisObject, "mIconImgView"), (int) param.args[0] != 0));
            }
        });
        // PIN, password and pattern.
        Calls.hook(XposedHelpers.findClass(PROMPT + "credential.AuthCredentialView", loader), "onAttachedToWindow", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("prompt's PIN", () -> {
                    ViewGroup all = (ViewGroup) param.thisObject;
                    text(find(all, "title"), 24, 400);
                    ImageView lock = find(all, "icon");
                    // In a work profile it's the color that the company picked.
                    if (lock != null && lock.getDrawable() != null && !(boolean) XposedHelpers.getObjectField(XposedHelpers.getObjectField(all, "mPromptConfig"), "mIsManagedProfile"))
                        lock.setColorFilter(Palette.color(all.getResources(), Role.PRIMARY, night(all.getResources())));
                    plain(all);
                });
            }
        });
    }

    private static boolean night(Resources res) { return Palette.isNight(res); }

    /** Emergency call is a pill of its own: One UI asks for a corner of 999 there. */
    private static void sheet(View view, int corner) {
        Resources res = view.getResources();
        GradientDrawable d = new GradientDrawable();
        d.setColor(Overrides.page(res, night(res)));
        d.setCornerRadius((corner > 100 ? corner : CORNER) * res.getDisplayMetrics().density);
        view.setBackground(d);
    }

    private static <T extends View> T find(View in, String name) { return in.findViewById(Ids.of(in.getResources(), "id", name, APP)); }

    private static void dress(Object helper) {
        View base = (View) XposedHelpers.getObjectField(helper, "mBaseView");
        float dp = base.getResources().getDisplayMetrics().density;
        // The icon above the name, both centered.
        LinearLayout logo = find(base, "id_prompt_logo_layout");
        if (logo != null) {
            logo.setOrientation(LinearLayout.VERTICAL);
            logo.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView icon = find(logo, "logo");
            icon.getLayoutParams().width = icon.getLayoutParams().height = Math.round(LOGO * dp);
            TextView name = find(logo, "logo_description");
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) name.getLayoutParams();
            lp.setMarginStart(0);
            lp.topMargin = Math.round(8 * dp);
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            text(name, 14, 500);
        }
        // "Secured by Knox" stands where the wider sheet is now.
        View knox = find(base, "id_prompt_knox_image");
        if (knox != null) knox.setVisibility(View.INVISIBLE);
        TextView words = find(base, "description");
        if (words != null) words.setGravity(Gravity.CENTER_HORIZONTAL);
        text(find(base, "title"), 24, 400);
        text(find(base, "subtitle"), 14, 400);
        for (String field : new String[]{"mCredentialButton", "mNegativeButton", "mManageIdentityButton", "mCancelButton"}) button((Button) XposedHelpers.getObjectField(helper, field));
    }

    /** One UI keeps larger text from growing out of the sheet, at one and a third. */
    private static void text(TextView view, float sp, int weight) {
        if (view == null) return;
        Resources res = view.getResources();
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, sp * res.getDisplayMetrics().density * Math.min(res.getConfiguration().fontScale, 1.3f));
        face(view, weight);
    }

    private static void face(TextView view, int weight) { view.setTypeface(Fonts.face(weight)); }

    /** Text in the accent color, without the line under it. */
    private static void button(Button view) {
        if (view == null) return;
        view.setPaintFlags(view.getPaintFlags() & ~Paint.UNDERLINE_TEXT_FLAG);
        view.setTextColor(Palette.color(view.getResources(), Role.PRIMARY, night(view.getResources())));
        text(view, 14, 500);
    }

    private static void icon(ImageView view, boolean wrong) {
        // A sensor under the screen has its own icon there.
        if (view.getVisibility() != View.VISIBLE) return;
        XposedHelpers.callMethod(view, "cancelAnimation");
        view.setColorFilter(null);
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        lp.width = lp.height = Math.round(PromptIcon.SIZE * view.getResources().getDisplayMetrics().density);
        view.setLayoutParams(lp);
        Object kept = view.getTag(TAG);
        boolean first = !(kept instanceof PromptIcon);
        PromptIcon icon = first ? new PromptIcon(view.getResources(), night(view.getResources())) : (PromptIcon) kept;
        view.setTag(TAG, icon);
        view.setImageDrawable(icon);
        icon.wrong(wrong, !first);
    }

    /** Never one of the app's own: those start with 0x7f. */
    private static final int TAG = 0x3e000033;

    /** The buttons under a PIN are a class of their own. */
    private static void plain(ViewGroup in) {
        for (int i = 0; i < in.getChildCount(); i++) {
            View view = in.getChildAt(i);
            if (view instanceof Button) button((Button) view);
            else if (view instanceof ViewGroup) plain((ViewGroup) view);
        }
    }
}

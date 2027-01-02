package com.quinnobc.materialone.hook;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.core.Status;
import com.quinnobc.materialone.draw.Symbol;
import com.quinnobc.materialone.ui.Fonts;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * What shows up after a screenshot: a pill of buttons at the bottom left with the picture above it, the way Android's own does it. Sizes are
 * those of screenshot_shelf, which SystemUI still has. Every button is One UI's own and does what it did.
 */
final class ShotHooks {
    static final String APP = Status.SHOT_APP;
    private static final String BAR = APP + ".screenshot.toolbar.";
    /** Android's, in dp: a chip, the space around and between them, the pill's distance from the edge, and the frame around the picture. */
    private static final int CHIP = 48, SPACE = 8, EDGE = 12, FRAME = 4;
    private static final int PILL = CHIP + 2 * SPACE;
    /** Android's order. What only One UI has comes after it. */
    private static final String[] ORDER = {"share", "drawing", "scroll", "tag", "smart_select", "delete"};
    /** Those that have their name next to them, as long as there's room. */
    private static final int NAMED = 2;
    private static final int LABEL = 0x3e000034;

    private ShotHooks() {}

    static void hook(ClassLoader loader) {
        Class<?> bar = XposedHelpers.findClass(BAR + "controller.ScreenshotToolbarContainerController", loader);
        // On the inner screen the picture goes next to the bar. Here it's always above it.
        Calls.hook(bar, "updateToolbarLocation", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("screenshot's place", () -> XposedHelpers.setBooleanField(param.thisObject, "mIsThumbnailLocationLeft", false));
            }
        });
        // By now it's known which buttons there are, and what comes next goes by the width.
        Calls.hook(bar, "setToolBarButtonMargin", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guard("screenshot's buttons", () -> dress(param.thisObject));
            }
        });
        Calls.hook(bar, "InitCaptureToolbarLayout", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("screenshot's bar", () -> place(param.thisObject));
            }
        });
        Calls.hook(bar, "setScrollButtonStatus", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                Entry.guard("screenshot's scroll button", () -> {
                    for (String field : new String[]{"mScrollCenterImage", "mScrollBoundaryImage"}) {
                        ImageView image = (ImageView) XposedHelpers.getObjectField(param.thisObject, field);
                        image.setColorFilter(Palette.alpha(ink(image), (boolean) param.args[0] ? 1 : 0.4f));
                    }
                });
            }
        });
        // Live blur behind the bar and behind the button that finds text.
        XposedHelpers.findAndHookMethod(APP + ".baseutil.view.ViewHelper", loader, "setPartialBlurForWindow", View.class, float.class, int.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guard("screenshot's sheet", () -> {
                    View view = (View) param.args[0];
                    if (!is(view, "screenshot_toolbar_blur_background") && !is(view, "vision_text_button")) return;
                    view.setBackground(pill(sheet(view.getResources())));
                    param.setResult(null);
                });
            }
        });
        // The colors that move across them.
        for (String name : new String[]{"ToolbarBackgroundView", "VisionTextBackgroundView"}) {
            Calls.hook(XposedHelpers.findClass(BAR + name, loader), "onDraw", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) { param.setResult(null); }
            });
        }
        Calls.hook(XposedHelpers.findClass(APP + ".baseutil.view.RevealImageView", loader), "onDraw", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                Entry.guardOnce("screenshot's frame", () -> frame((View) param.thisObject, (Canvas) param.args[0]));
            }
        });
    }

    private static int id(View view, String name) { return Ids.of(view.getResources(), "id", name, APP); }

    private static boolean is(View view, String name) { return view.getId() == id(view, name); }

    private static <T extends View> T find(View in, String name) { return in.findViewById(id(in, name)); }

    private static int sheet(Resources res) { return Overrides.page(res, Palette.isNight(res)); }

    private static int chip(View view) { return Palette.color(view.getResources(), Role.PRIMARY, Palette.isNight(view.getResources())); }

    private static int ink(View view) { return Palette.color(view.getResources(), Role.ON_PRIMARY, Palette.isNight(view.getResources())); }

    private static GradientDrawable pill(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(1000);
        return d;
    }

    private static void dress(Object bar) {
        View root = (View) XposedHelpers.getObjectField(bar, "mRootView");
        ViewGroup row = find(root, "toolbar_btn_container");
        float dp = root.getResources().getDisplayMetrics().density;
        int size = Math.round(CHIP * dp), space = Math.round(SPACE * dp);
        boolean first = true;
        int at = 0;
        for (int i = 0; i < ORDER.length; i++) {
            ViewGroup button = find(row, "tool_button_" + ORDER[i]);
            if (button == null) continue;
            ViewGroup around = (ViewGroup) button.getParent();
            if (row.indexOfChild(around) != at) {
                row.removeView(around);
                row.addView(around, at);
            }
            at++;
            boolean shown = around.getVisibility() == View.VISIBLE && button.getVisibility() == View.VISIBLE;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, size);
            lp.setMarginStart(first ? 0 : space);
            around.setLayoutParams(lp);
            around.setBackground(null);
            chip((LinearLayout) button, ORDER[i], i < NAMED);
            if (shown) first = false;
        }
        row.setPadding(space, 0, space, 0);

        // It has worked out where its own would go, in the middle. That tells how wide the screen is.
        int middle = XposedHelpers.getIntField(bar, "mToolbarPositionX"), edge = Math.round(EDGE * dp);
        int screen = 2 * middle + XposedHelpers.getIntField(bar, "mToolbarWidth"), most = screen - 2 * edge, width = wide(row);
        for (int i = NAMED - 1; i >= 0 && width > most; i--) {
            View label = find(row, "tool_button_" + ORDER[i]).findViewById(LABEL);
            if (label == null) continue;
            label.setVisibility(View.GONE);
            View button = (View) label.getParent();
            button.setPadding(button.getPaddingLeft(), 0, button.getPaddingLeft(), 0);
            width = wide(row);
        }
        width = Math.min(width, most);
        XposedHelpers.setIntField(bar, "mToolbarWidth", width);
        // Where the button that finds text ends, on the right.
        XposedHelpers.setIntField(bar, "mToolbarPositionX", screen - edge - Math.max(width, Math.min(most, Math.round(360 * dp))));

        ImageView text = find(root, "vision_text_icon");
        if (text != null) text.setImageTintList(ColorStateList.valueOf(chip(root)));
        Object picture = XposedHelpers.getObjectField(bar, "mThumbAnimationView");
        // The same moving colors around the picture.
        if (picture != null) XposedHelpers.setBooleanField(picture, "needToOutline", false);
    }

    private static int wide(View row) {
        int any = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        row.measure(any, any);
        return row.getMeasuredWidth();
    }

    private static void chip(LinearLayout button, String name, boolean named) {
        Context context = button.getContext();
        float dp = context.getResources().getDisplayMetrics().density;
        int size = Math.round(CHIP * dp), side = Math.round(12 * dp), ink = ink(button);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, size, Gravity.CENTER);
        button.setLayoutParams(lp);
        button.setOrientation(LinearLayout.HORIZONTAL);
        button.setGravity(Gravity.CENTER);
        button.setStateListAnimator(null);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(Palette.alpha(ink, 0.16f)), pill(chip(button)), null));
        if (name.equals("scroll")) {
            // Two pictures of One UI's own: they move against each other while it scrolls.
            for (String each : new String[]{"scroll_anim_image_center", "scroll_anim_image_boundary"}) {
                ImageView image = find(button, each);
                if (image != null) image.setColorFilter(ink);
            }
        } else {
            for (int i = 0; i < button.getChildCount(); i++) {
                if (!(button.getChildAt(i) instanceof ImageView)) continue;
                ImageView image = (ImageView) button.getChildAt(i);
                image.setImageDrawable(Symbol.of(context, symbol(name)));
                image.setImageTintList(ColorStateList.valueOf(ink));
            }
        }
        CharSequence words = button.getContentDescription();
        TextView label = button.findViewById(LABEL);
        if (named && label == null && words != null && words.length() > 0) {
            label = new TextView(context);
            label.setId(LABEL);
            label.setSingleLine();
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            at.setMarginStart(Math.round(SPACE * dp));
            button.addView(label, at);
        }
        if (label != null) {
            label.setText(words);
            label.setTextColor(ink);
            label.setTextSize(TypedValue.COMPLEX_UNIT_PX, 14 * dp * Math.min(context.getResources().getConfiguration().fontScale, 1.5f));
            label.setTypeface(Fonts.face(500));
            label.setIncludeFontPadding(false);
            label.setVisibility(View.VISIBLE);
        }
        button.setPaddingRelative(side, 0, label != null ? Math.round(16 * dp) : side, 0);
    }

    private static String symbol(String name) {
        switch (name) {
            case "drawing": return "ink_pen";
            case "smart_select": return "ink_selection";
            default: return name;
        }
    }

    private static void place(Object bar) {
        View root = (View) XposedHelpers.getObjectField(bar, "mRootView"), all = find(root, "scroll_capture_action_button_stand_alone_container");
        float dp = root.getResources().getDisplayMetrics().density;
        int high = Math.round(PILL * dp), space = Math.round(SPACE * dp), edge = Math.round(EDGE * dp);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) all.getLayoutParams();
        lp.gravity = Gravity.START;
        lp.leftMargin = lp.rightMargin = edge;
        lp.height = high + all.getPaddingTop() + all.getPaddingBottom();
        all.setLayoutParams(lp);
        for (String name : new String[]{"background_anim_view", "toolbar_container"}) {
            View view = find(all, name);
            view.getLayoutParams().height = high;
            view.requestLayout();
        }
        find(all, "toolbar_btn_container").setPadding(space, 0, space, 0);
        // It opens from its middle. Now it does from where the picture is.
        all.setPivotX(all.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL ? XposedHelpers.getIntField(bar, "mToolbarWidth") : 0);
    }

    private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF box = new RectF();

    /** Under the picture, and a bit larger. It grows with it. */
    private static void frame(View view, Canvas canvas) {
        // The same view is used for long screenshots elsewhere.
        if (!is(view, "thumb_animation_view") || XposedHelpers.getObjectField(view, "mBitmap") == null || !XposedHelpers.getBooleanField(view, "mStartAnimation")) return;
        RectF picture = (RectF) XposedHelpers.getObjectField(view, "mDrawableRect"), longer = (RectF) XposedHelpers.getObjectField(view, "mDrawableBackgroundRect");
        box.set(picture);
        if (longer != null && longer.height() >= picture.height()) box.union(longer);
        if (box.isEmpty()) return;
        float frame = FRAME * view.getResources().getDisplayMetrics().density, r = XposedHelpers.getIntField(view, "mRoundVal") + frame;
        box.inset(-frame, -frame);
        paint.setColor(sheet(view.getResources()));
        paint.setAlpha(((Paint) XposedHelpers.getObjectField(view, "mBitmapPaint")).getAlpha());
        canvas.drawRoundRect(box, r, r, paint);
    }
}

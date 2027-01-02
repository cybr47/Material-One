package com.quinnobc.materialone.draw;

import android.animation.Animator;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.TimeInterpolator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.ui.Fonts;

import java.util.ArrayList;
import java.util.List;

/** What a Pixel shows when something on the home screen is held: rows with small gaps, round on the outside. Sizes are Pixel Launcher's. */
public final class PopMenu {
    private static final class Row {
        final Drawable icon;
        final boolean tint;
        final CharSequence words;
        final Runnable tap;

        Row(Drawable icon, boolean tint, CharSequence words, Runnable tap) {
            this.icon = icon;
            this.tint = tint;
            this.words = words;
            this.tap = tap;
        }
    }

    private static final float HIGH = 52, WIDE = 216, WIDEST = 300, OUTER = 26, INNER = 4, GAP = 2;
    /** One row alone is only as big as its words. */
    private static final float ALONE = 44;

    private final Context context;
    private final List<Row> rows = new ArrayList<>();

    public PopMenu(Context context) { this.context = context; }

    /** One of an app's own shortcuts, with a picture. */
    public PopMenu picture(Drawable icon, CharSequence words, Runnable tap) {
        rows.add(new Row(icon, false, words, tap));
        return this;
    }

    /** One of ours, with a Material symbol. */
    public PopMenu symbol(String name, CharSequence words, Runnable tap) {
        rows.add(new Row(Symbol.of(context, name), true, words, tap));
        return this;
    }

    private int dp(float v) { return Math.round(v * context.getResources().getDisplayMetrics().density); }

    /** @param near what it's for, in the window's own coordinates. The menu goes above it when there's room, or else below. */
    public PopupWindow show(View anchor, Rect near) {
        LinearLayout list = list();
        View root = anchor.getRootView();
        int edge = dp(8), gap = dp(6);
        list.measure(View.MeasureSpec.makeMeasureSpec(root.getWidth() - 2 * edge, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(root.getHeight(), View.MeasureSpec.AT_MOST));
        // Room for the shadow, which a window would cut off.
        int soft = dp(12), w = list.getMeasuredWidth(), h = list.getMeasuredHeight();
        boolean above = near.top - gap - h > dp(40), right = near.centerX() > root.getWidth() / 2;
        int x = Math.max(edge, Math.min(root.getWidth() - edge - w, right ? near.right - w : near.left)), y = above ? near.top - gap - h : Math.min(near.bottom + gap, root.getHeight() - edge - h);
        PopupWindow[] open = new PopupWindow[1];
        FrameLayout box = new FrameLayout(context) {
            // Folded, unfolded or turned: everything is somewhere else now.
            @Override protected void onConfigurationChanged(Configuration now) {
                super.onConfigurationChanged(now);
                post(open[0]::dismiss);
            }
        };
        box.setPadding(soft, soft, soft, soft);
        box.setClipToPadding(false);
        box.addView(list);
        PopupWindow window = new PopupWindow(box, w + 2 * soft, h + 2 * soft, true);
        open[0] = window;
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.setOutsideTouchable(true);
        window.setClippingEnabled(false);
        window.setAnimationStyle(0);
        for (int i = 0; i < rows.size(); i++) {
            Runnable tap = rows.get(i).tap;
            list.getChildAt(i).setOnClickListener(v -> {
                window.dismiss();
                tap.run();
            });
        }
        // The shadow's room around it isn't part of it.
        box.setOnClickListener(v -> window.dismiss());
        View.OnAttachStateChangeListener gone = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}

            @Override public void onViewDetachedFromWindow(View v) { window.dismiss(); }
        };
        anchor.addOnAttachStateChangeListener(gone);
        window.setOnDismissListener(() -> anchor.removeOnAttachStateChangeListener(gone));
        window.showAtLocation(anchor, Gravity.TOP | Gravity.LEFT, x - soft, y - soft);
        // Whether a window like this starts under the status bar or behind it is up to the system.
        box.post(() -> {
            if (!window.isShowing() || !anchor.isAttachedToWindow()) return;
            int[] in = new int[2], on = new int[2], is = new int[2];
            anchor.getLocationInWindow(in);
            anchor.getLocationOnScreen(on);
            box.getLocationOnScreen(is);
            int left = on[0] - in[0] + x - soft - is[0], down = on[1] - in[1] + y - soft - is[1];
            if (left != 0 || down != 0) window.update(x - soft + left, y - soft + down, -1, -1);
        });
        list.setPivotX(Math.max(0, Math.min(w, near.centerX() - x)));
        list.setPivotY(above ? h : 0);
        // Pixel Launcher's: from half its size to a touch over it, and then back.
        list.setAlpha(0);
        ObjectAnimator seen = ObjectAnimator.ofFloat(list, View.ALPHA, 0, 1).setDuration(83);
        seen.setInterpolator(new LinearInterpolator());
        AnimatorSet all = new AnimatorSet();
        all.play(seen).with(grow(list, 0.5f, 1.02f, new PathInterpolator(0.05f, 0.7f, 0.1f, 1))).before(grow(list, 1.02f, 1, new PathInterpolator(0.3f, 0, 0.33f, 1)));
        all.start();
        return window;
    }

    private static Animator grow(View view, float from, float to, TimeInterpolator pace) {
        ObjectAnimator grow = ObjectAnimator.ofPropertyValuesHolder(view, PropertyValuesHolder.ofFloat(View.SCALE_X, from, to), PropertyValuesHolder.ofFloat(View.SCALE_Y, from, to)).setDuration(200);
        grow.setInterpolator(pace);
        return grow;
    }

    /** The card color. In the dark a shadow can't be seen, so it's a bit lighter than the drawer it opens over. */
    static int back(Resources res, boolean night) {
        int card = Overrides.card(res, night, 1);
        return night ? Palette.blend(card, Palette.color(res, Role.PRIMARY_CONTAINER, true), 0.35f) : card;
    }

    /** The rows by themselves. */
    LinearLayout list() {
        Resources res = context.getResources();
        boolean night = Palette.isNight(res);
        int ink = Palette.color(res, Role.ON_SURFACE, night), soft = Palette.color(res, Role.ON_SURFACE_VARIANT, night), back = back(res, night);
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipToPadding(false);
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            LinearLayout line = new LinearLayout(context);
            line.setGravity(Gravity.CENTER_VERTICAL);
            boolean alone = rows.size() == 1;
            if (!alone) line.setMinimumWidth(dp(WIDE));
            line.setPaddingRelative(dp(alone ? 8 : 10), 0, dp(alone ? 20 : 18), 0);
            float top = dp(i == 0 ? OUTER : INNER), bottom = dp(i == rows.size() - 1 ? OUTER : INNER);
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(back);
            shape.setCornerRadii(new float[]{top, top, top, top, bottom, bottom, bottom, bottom});
            line.setBackground(new RippleDrawable(ColorStateList.valueOf(Palette.alpha(0xFF000000 | ink, 0.12f)), shape, null));
            line.setElevation(dp(2));
            // The icons of both kinds have their middle in one line.
            ImageView icon = new ImageView(context);
            icon.setImageDrawable(row.icon);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if (row.tint) icon.setImageTintList(ColorStateList.valueOf(soft));
            FrameLayout place = new FrameLayout(context);
            int size = dp(alone ? 20 : row.tint ? 22 : 32);
            place.addView(icon, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
            line.addView(place, new LinearLayout.LayoutParams(dp(34), dp(34)));
            TextView words = new TextView(context);
            words.setText(row.words);
            words.setSingleLine();
            words.setEllipsize(TextUtils.TruncateAt.END);
            words.setMaxWidth(dp(WIDEST - 72));
            words.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            words.setTextColor(ink);
            words.setTypeface(Fonts.face(500));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.setMarginStart(dp(alone ? 4 : 10));
            line.addView(words, p);
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(alone ? ALONE : HIGH));
            if (i > 0) at.topMargin = dp(GAP);
            list.addView(line, at);
        }
        return list;
    }
}

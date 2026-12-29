package com.quinnobc.materialone.hook;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.TextView;

import com.quinnobc.materialone.core.Overrides;
import com.quinnobc.materialone.core.Palette;
import com.quinnobc.materialone.core.Role;
import com.quinnobc.materialone.draw.Fader;

import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XposedHelpers;

/**
 * The card behind the power menu's buttons, with Google's 24dp padding and 28dp corners.
 *
 * One UI has no view there, so this is the background of the frame that holds the buttons. Before every frame it looks
 * at where One UI has put them and how faded they are, so it follows rotation, folding, the number of buttons and One
 * UI's own animations. When a button is tapped and One UI asks to confirm, the card shrinks around the one that's left.
 */
final class PowerCard extends Drawable implements ViewTreeObserver.OnPreDrawListener {
    private static final float PADDING = 24, CORNER = 28, EDGE = 8;
    private static final String KEY = "materialone_card";
    private static boolean loggedCard, loggedConfirm;

    private final View root;
    private final Resources res;
    private final float dp;
    private final boolean night;
    private final int frames[] = new int[2], confirm, icon, label, state, note;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** 0 around all the buttons, 1 around the one to confirm. */
    private final Fader fader = new Fader(0);
    private final Map<TextView, Integer> stock = new WeakHashMap<>();
    private final RectF card = new RectF(), menu = new RectF(), ask = new RectF(), next = new RectF(), item = new RectF();
    private ViewGroup stage;
    private float shown;

    /** Returns false if this window isn't the power menu. */
    static boolean attach(View root) {
        if (XposedHelpers.getAdditionalInstanceField(root, KEY) != null) return true;
        PowerCard card = new PowerCard(root);
        if (!card.find()) return false;
        XposedHelpers.setAdditionalInstanceField(root, KEY, card);
        root.getViewTreeObserver().addOnPreDrawListener(card);
        root.invalidate();
        return true;
    }

    private PowerCard(View root) {
        this.root = root;
        res = root.getResources();
        dp = res.getDisplayMetrics().density;
        night = Palette.isNight(res);
        frames[0] = id("item_list");
        frames[1] = id("item_list_land");
        confirm = id("confirmation");
        icon = id("icon");
        label = id("label");
        state = id("state");
        note = id("description_text");
        paint.setColor(Overrides.card(res, night, night ? 0.92f : 0.96f));
    }

    private int id(String name) { return res.getIdentifier("sec_global_actions_" + name, "id", ShadeHooks.SYSTEMUI); }

    private boolean find() {
        View frame = frames[0] == 0 ? null : root.findViewById(frames[0]);
        if (frame == null || !(frame.getParent() instanceof ViewGroup)) return false;
        stage = (ViewGroup) frame.getParent();
        // Something of One UI's is there already: leave it.
        if (stage.getBackground() != null) return false;
        stage.setBackground(this);
        return true;
    }

    @Override public boolean onPreDraw() {
        Entry.guard("power menu card", () -> {
            // Folding or turning the phone can build the menu again in the same window.
            if (stage == null || !stage.isAttachedToWindow()) find();
            if (stage != null) follow();
        });
        return true;
    }

    private void follow() {
        float buttons = 0;
        for (int frame : frames) {
            View list = frame == 0 ? null : stage.findViewById(frame);
            if (buttons == 0 && list instanceof ViewGroup) buttons = measure((ViewGroup) list);
        }
        View asking = confirm == 0 ? null : stage.findViewById(confirm);
        boolean confirming = asking != null && asking.getVisibility() == View.VISIBLE;
        // One list hides while the other comes up, and the card stays where it was until it knows where to go.
        if (buttons > 0) menu.set(next);
        float one = confirming ? question(asking) : 0;
        if (one > 0) ask.set(next);
        fader.to(confirming && !ask.isEmpty() ? 1 : 0);
        if (confirming && !loggedConfirm) {
            loggedConfirm = true;
            root.postDelayed(() -> Entry.guard("power menu", () -> PowerHooks.describe("power menu, confirming, card " + Math.round(card.width() / dp) + "x" + Math.round(card.height() / dp) + "dp", root)), 700);
        }
        boolean moving = fader.step();
        float now = Math.min(1, buttons + one), t = fader.value();
        if (now == 0 && !menu.isEmpty()) next.set(card);
        else if (menu.isEmpty()) next.set(ask);
        else if (ask.isEmpty()) next.set(menu);
        else next.set(mix(menu.left, ask.left, t), mix(menu.top, ask.top, t), mix(menu.right, ask.right, t), mix(menu.bottom, ask.bottom, t));
        if (now != shown || !next.equals(card) || moving) {
            shown = now;
            card.set(next);
            invalidateSelf();
        }
        if (!loggedCard && shown == 1) {
            loggedCard = true;
            Entry.log("power menu card on screen, " + Math.round(card.width() / dp) + "x" + Math.round(card.height() / dp) + "dp, " + (night ? "dark" : "light"));
        }
    }

    private static float mix(float a, float b, float t) { return a + (b - a) * t; }

    /** Sets {@link #next} to the card for the button One UI wants confirmed, and returns how visible it is. */
    private float question(View asking) {
        RectF all = new RectF();
        for (int part : new int[]{icon, label, note}) {
            View v = part == 0 ? null : asking.findViewById(part);
            if (v == null || !v.isShown() || v.getWidth() == 0 || v.getHeight() == 0) continue;
            float cut = 0;
            // The line under the button is as wide as the screen, with its text in the middle.
            if (v instanceof TextView) {
                Layout text = ((TextView) v).getLayout();
                float wide = 0;
                for (int i = 0; text != null && i < text.getLineCount(); i++) wide = Math.max(wide, text.getLineWidth(i));
                if (wide == 0) continue;
                cut = Math.max(0, (v.getWidth() - wide) / 2);
                if (!night) ink((TextView) v);
            }
            item.set(cut, 0, v.getWidth() - cut, v.getHeight());
            for (View at = v; at != asking; at = (View) at.getParent()) item.offset(at.getLeft(), at.getTop());
            all.union(item);
        }
        if (all.isEmpty()) return 0;
        next.set(all);
        next.inset(-PADDING * dp, -PADDING * dp);
        return onStage(asking, 1);
    }

    /** Sets {@link #next} to the card for one list of buttons, and returns how visible they are. */
    private float measure(ViewGroup frame) {
        if (frame.getVisibility() != View.VISIBLE || frame.getChildCount() == 0 || !(frame.getChildAt(0) instanceof ViewGroup)) return 0;
        ViewGroup grid = (ViewGroup) frame.getChildAt(0);
        if (grid.getVisibility() != View.VISIBLE) return 0;
        float alpha = 1;
        int count = 0;
        RectF all = new RectF();
        for (int i = 0; i < grid.getChildCount(); i++) {
            View button = grid.getChildAt(i);
            if (button.getVisibility() == View.GONE) continue;
            count++;
            alpha = Math.min(alpha, button.getVisibility() == View.VISIBLE ? button.getAlpha() : 0);
            for (int part : new int[]{icon, label, state}) {
                View v = part == 0 ? null : button.findViewById(part);
                if (v == null || v.getVisibility() != View.VISIBLE || v.getWidth() == 0 || v.getHeight() == 0) continue;
                item.set(0, 0, v.getWidth(), v.getHeight());
                // Where it was laid out, so the card doesn't move when a button shrinks under a finger.
                for (View at = v; at != grid; at = (View) at.getParent()) item.offset(at.getLeft(), at.getTop());
                all.union(item);
                if (part != icon && !night && v instanceof TextView) ink((TextView) v);
            }
        }
        if (count == 0 || all.isEmpty()) return 0;
        // Labels differ in length; the card stays centred on the buttons.
        float middle = grid.getWidth() / 2f, half = Math.max(middle - all.left, all.right - middle) + PADDING * dp;
        next.set(middle - half, all.top - PADDING * dp, middle + half, all.bottom + PADDING * dp);
        return onStage(grid, alpha);
    }

    /** Moves {@link #next} from a view inside the stage to the stage itself. Returns how visible it is, or 0 when it's off the screen. */
    private float onStage(View from, float alpha) {
        for (View at = from; at != stage; at = (View) at.getParent()) {
            Matrix m = at.getMatrix();
            if (!m.isIdentity()) m.mapRect(next);
            next.offset(at.getLeft(), at.getTop());
            alpha *= at.getAlpha();
        }
        float edge = EDGE * dp;
        if (!next.intersect(edge, edge, stage.getWidth() - edge, stage.getHeight() - edge)) return 0;
        return alpha;
    }

    /** One UI's labels are white in light mode too. They go dark as the light card comes up behind them. */
    private void ink(TextView text) {
        Integer white = stock.get(text);
        if (white == null) stock.put(text, white = text.getCurrentTextColor());
        int color = Palette.blend(white, Palette.color(res, text.getId() == label ? Role.ON_SURFACE : Role.ON_SURFACE_VARIANT, false), shown);
        if (text.getCurrentTextColor() != color) text.setTextColor(color);
    }

    @Override public void draw(Canvas canvas) {
        if (shown <= 0 || card.isEmpty()) return;
        int full = paint.getAlpha();
        paint.setAlpha(Math.round(full * Math.min(1, shown)));
        canvas.drawRoundRect(card, CORNER * dp, CORNER * dp, paint);
        paint.setAlpha(full);
    }

    @Override public void setAlpha(int alpha) {}

    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}

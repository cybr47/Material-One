package com.quinnobc.materialone.hook;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;
import android.widget.AbsSeekBar;

import com.quinnobc.materialone.draw.Slider;
import com.quinnobc.materialone.draw.StockTrack;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/** Repaints Samsung's stock horizontal sliders. Colour pickers, warning, level and vertical ones are left alone. */
final class SliderHooks {
    private static final String BASE = "androidx.appcompat.widget.SeslAbsSeekBar";
    private static final int STANDARD = 0, EXPAND = 5;

    private SliderHooks() {}

    static void hook(ClassLoader loader) throws Exception {
        hookPlatform();
        Class<?> bar = XposedHelpers.findClassIfExists(BASE, loader);
        if (bar == null) return;
        Field mode = XposedHelpers.findField(bar, "mCurrentMode");
        Field progress = XposedHelpers.findField(bar, "mProgressDrawable");
        Field mirror = XposedHelpers.findField(bar, "mMirrorForRtl");
        Field ticks = XposedHelpers.findField(bar, "mTickMark");
        Field dragging = XposedHelpers.findField(bar, "mIsDragging");
        Method value = bar.getMethod("getProgress"), min = bar.getMethod("getMin"), max = bar.getMethod("getMax");

        XposedHelpers.findAndHookMethod(bar, "onDraw", Canvas.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    View view = (View) param.thisObject;
                    int m = mode.getInt(view);
                    if (m != STANDARD && m != EXPAND) return;
                    if (!isStock((Drawable) progress.get(view))) return;
                    int lo = (int) min.invoke(view), hi = (int) max.invoke(view), range = hi - lo;
                    float f = range > 0 ? ((int) value.invoke(view) - lo) / (float) range : 0;
                    paint(view, (Canvas) param.args[0], f, mirror.getBoolean(view),
                            dragging.getBoolean(view), ticks.get(view) != null ? range : 0);
                    param.setResult(null);
                } catch (ReflectiveOperationException e) {
                    // Fall through to Samsung's drawing.
                }
            }
        });
    }

    /** Samsung apps also use Android's own SeekBar with the stock Samsung artwork. */
    private static void hookPlatform() {
        XposedHelpers.findAndHookMethod(AbsSeekBar.class, "onDraw", Canvas.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                AbsSeekBar bar = (AbsSeekBar) param.thisObject;
                if (!(bar.getProgressDrawable() instanceof StockTrack)) return;
                int range = bar.getMax() - bar.getMin();
                float f = range > 0 ? (bar.getProgress() - bar.getMin()) / (float) range : 0;
                paint(bar, (Canvas) param.args[0], f, true, false, bar.getTickMark() != null ? range : 0);
                param.setResult(null);
            }
        });
    }

    /** Samsung builds its own track in code; anything else was set by the app on purpose. */
    static boolean isStock(Drawable d) {
        if (!(d instanceof LayerDrawable) || ((LayerDrawable) d).getNumberOfLayers() == 0) return false;
        return ((LayerDrawable) d).getDrawable(0).getClass().getName().startsWith(BASE);
    }

    static void paint(View view, Canvas canvas, float fraction, boolean mirror, boolean pressed, int steps) {
        Resources res = view.getResources();
        int save = canvas.save();
        canvas.translate(0, view.getPaddingTop());
        if (mirror && view.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) canvas.scale(-1, 1, view.getWidth() / 2f, 0);
        Slider.draw(canvas, res, view.getPaddingLeft(), view.getWidth() - view.getPaddingRight(),
                view.getHeight() - view.getPaddingTop() - view.getPaddingBottom(),
                fraction, view.isEnabled(), pressed || view.isPressed(), steps);
        canvas.restoreToCount(save);
    }
}

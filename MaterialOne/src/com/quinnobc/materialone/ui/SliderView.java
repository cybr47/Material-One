package com.quinnobc.materialone.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

import com.quinnobc.materialone.draw.Slider;

/** Google's slider, the way the module draws it in other apps. */
final class SliderView extends View {
    interface OnSlide { void to(float fraction); }

    private static final float STEP = 0.1f;
    private final OnSlide moving, done;
    private float fraction;

    /** @param done when the finger lifts; may be null */
    SliderView(Context context, float fraction, OnSlide moving, OnSlide done) {
        super(context);
        this.fraction = Math.max(0, Math.min(1, fraction));
        this.moving = moving;
        this.done = done;
        setFocusable(true);
        setStateDescription(Math.round(this.fraction * 100) + "%");
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Math.round(44 * getResources().getDisplayMetrics().density));
    }

    @Override protected void onDraw(Canvas canvas) {
        Slider.draw(canvas, getResources(), 0, getWidth(), getHeight(), fraction, true, isPressed(), 0);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!isEnabled()) return false;
        int action = e.getActionMasked();
        setPressed(action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE);
        if (action == MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
        set(e.getX() / getWidth(), action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL);
        return true;
    }

    /** Moves it without telling anyone. */
    void show(float to) {
        fraction = Math.max(0, Math.min(1, to));
        invalidate();
    }

    private void set(float to, boolean last) {
        fraction = Math.max(0, Math.min(1, to));
        moving.to(fraction);
        invalidate();
        if (last && done != null) done.to(fraction);
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.SeekBar");
        if (!isEnabled()) return;
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }

    @Override public boolean performAccessibilityAction(int action, Bundle arguments) {
        if (isEnabled() && (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
            set(fraction + (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? STEP : -STEP), true);
            return true;
        }
        return super.performAccessibilityAction(action, arguments);
    }
}

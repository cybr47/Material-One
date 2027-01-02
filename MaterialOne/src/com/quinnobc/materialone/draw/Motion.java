package com.quinnobc.materialone.draw;

import android.os.SystemClock;

/** A small damped spring, stepped from draw(). Material's expressive motion is springs all the way down. */
public final class Motion {
    private final float stiffness, damping;
    private float value, target, velocity;
    private long last;

    public Motion(float start, float stiffness, float ratio) {
        this.value = this.target = start;
        this.stiffness = stiffness;
        this.damping = 2f * ratio * (float) Math.sqrt(stiffness);
    }

    public void to(float t) {
        if (t == target) return;
        if (settled()) last = 0;
        target = t;
    }

    public void snap(float t) {
        value = target = t;
        velocity = 0;
        last = 0;
    }

    public float value() { return value; }

    public boolean settled() { return value == target && velocity == 0; }

    /** Advances to now; returns true while there's more to animate. */
    public boolean step() {
        if (settled()) return false;
        long now = SystemClock.uptimeMillis();
        if (last == 0) {
            last = now;
            return true;
        }
        float left = Math.min(0.064f, (now - last) / 1000f);
        last = now;
        while (left > 0) {
            float dt = Math.min(left, 0.004f);
            velocity += (stiffness * (target - value) - damping * velocity) * dt;
            value += velocity * dt;
            left -= dt;
        }
        if (Math.abs(target - value) < 0.002f && Math.abs(velocity) < 0.02f) {
            value = target;
            velocity = 0;
            return false;
        }
        return true;
    }
}

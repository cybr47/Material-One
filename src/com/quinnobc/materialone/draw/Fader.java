package com.quinnobc.materialone.draw;

/** Motion for code outside this package that only needs to fade something. No overshoot. */
public final class Fader {
    private final Motion motion;

    public Fader(float start) { motion = new Motion(start, 700, 1); }

    public void to(float target) { motion.to(target); }

    public float value() { return Math.max(0, Math.min(1, motion.value())); }

    /** Call once a frame. True while there's more to come. */
    public boolean step() { return motion.step(); }
}

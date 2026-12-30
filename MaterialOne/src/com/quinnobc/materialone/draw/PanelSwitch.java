package com.quinnobc.materialone.draw;

import android.content.res.Resources;
import android.graphics.Canvas;

/** The same switch for places that slide it themselves and only need it drawn at some point between off and on. */
public final class PanelSwitch {
    /** Material's 12% for a switch that can't be used is lost on the panel's own colours. */
    private static final float FAINT = 0.38f;
    private static final int[] USABLE = {android.R.attr.state_enabled}, USABLE_ON = {android.R.attr.state_enabled, android.R.attr.state_checked},
            UNUSABLE = {}, UNUSABLE_ON = {android.R.attr.state_checked};

    private final boolean night;
    private final float dp;
    private final SwitchTrack track;
    private final SwitchThumb thumb;

    public PanelSwitch(Resources res, boolean night) {
        this.night = night;
        this.dp = res.getDisplayMetrics().density;
        this.track = new SwitchTrack(res, night, FAINT);
        this.thumb = new SwitchThumb(res, night);
    }

    public boolean fits(Resources res, boolean night) { return this.night == night && dp == res.getDisplayMetrics().density; }

    public void track(Canvas canvas, float width, float height, float on, boolean enabled) {
        on = Math.max(0, Math.min(1, on));
        track.setBounds(0, 0, Math.round(width), Math.round(height));
        // Solid colours: the on one fades in over the off one. See-through ones would add up, so there both fade.
        if (on < 1) {
            track.setState(enabled ? USABLE : UNUSABLE);
            track.setAlpha(enabled ? 255 : Math.round(255 * (1 - on)));
            track.draw(canvas);
        }
        if (on > 0) {
            track.setState(enabled ? USABLE_ON : UNUSABLE_ON);
            track.setAlpha(Math.round(255 * on));
            track.draw(canvas);
        }
    }

    public void thumb(Canvas canvas, float width, float height, float on, boolean enabled) {
        thumb.setBounds(0, 0, Math.round(width), Math.round(height));
        thumb.setState(enabled ? USABLE : UNUSABLE);
        thumb.at(Math.max(0, Math.min(1, on)));
        thumb.draw(canvas);
    }
}

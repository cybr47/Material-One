package com.quinnobc.materialone.draw;

import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;

/** Invisible stand-in for Samsung's stock slider track. Seeing it on a slider means "paint this one". */
public final class StockTrack extends LayerDrawable {
    public StockTrack() {
        super(new Drawable[]{new ColorDrawable(0), new ColorDrawable(0), new ColorDrawable(0)});
        setId(0, android.R.id.background);
        setId(1, android.R.id.secondaryProgress);
        setId(2, android.R.id.progress);
    }
}

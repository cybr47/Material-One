package com.quinnobc.materialone.draw;

/**
 * Where a Pixel has what on the lock screen of a cover screen, and what's different on the inner one. In dp, and measured on one that's exactly as large as this phone's. There are four of them:
 * the large clock or the small one, each with or without At a Glance.
 */
public final class LockPlan {
    /** What it was measured on. */
    public static final float WIDTH = 1248 / 2.625f, HEIGHT = 1972 / 2.625f;
    /** The small clock: its left edge, the middle of it, and how far to the right of it the date is. */
    public static final float LEFT = 28.6f, CLOCK = 122.7f, NEXT = 16;
    /** There, the middles of the date and the weather below that. Where that would take more than this part of the screen, both are under the clock. */
    public static final float DATE = 110.9f, SKY = 133.3f, WIDEST = 0.74f, UNDER = 202.7f, START = 32.4f;
    /** The large clock's middle, in parts of the screen, how much of its width it may take, and from its foot to the middle of the date. */
    public static final float MIDDLE = 0.492f, WIDE = 0.8f, FOOT = 44;
    /** Between the date, the weather and the alarm, and how large they are. */
    public static final float BETWEEN = 10.7f, TEXT = 16, ICON = 20;
    /** At a Glance's middle: with the large clock, and with the small one if the date is next to it. Where the date is under it, it's lower by the last one. */
    public static final float GLANCE_LARGE = 102, GLANCE_SMALL = 216, LOWER = 48;
    /** Where notifications start, and how much lower with At a Glance. */
    public static final float FIRST = 199.6f, MORE = 104;
    /** How high a large letter is in Google Sans Flex, in its size. */
    public static final float CAPITAL = 0.716f;

    /**
     * On the inner screen: everything at the start is this much further in, and everything at the top this much lower. First with the phone held the usual way,
     * then on its side, where the large clock is larger, too.
     */
    public static final float IN = 8, HIGHER = -10, IN_TALL = 62, LOWER_TALL = 22, MORE_TALL = 200 / 170f;
    /** With two halves, from the middle of the large clock to that of the date, and where the cards start in the right half. The clock has the left one then. */
    public static final float DATE_BELOW = 195.5f, CARDS = 68;

    private LockPlan() {}
}

package com.ahmed.floatingvolume;

/** Small pure helpers for positioning and hit testing. */
public final class Geometry {
    private Geometry() {}

    /** Clamps v to [min, max]; if the range is inverted (max < min), returns min. */
    public static int clamp(int v, int min, int max) {
        if (max < min) return min;
        return Math.max(min, Math.min(max, v));
    }

    public static boolean inCircle(float px, float py, float cx, float cy, float r) {
        float dx = px - cx, dy = py - cy;
        return dx * dx + dy * dy <= r * r;
    }

    /** Maps a touch Y inside a vertical track to a fraction: 1 at top, 0 at bottom, clamped. */
    public static float fractionFromTouchY(float y, float top, float bottom) {
        float h = bottom - top;
        if (h <= 0f) return 0f;
        float f = (bottom - y) / h;
        return Math.max(0f, Math.min(1f, f));
    }
}

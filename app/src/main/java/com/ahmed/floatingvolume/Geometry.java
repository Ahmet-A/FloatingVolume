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

    /**
     * Relative drag: the fraction moves by the finger's vertical travel divided by the track
     * height, starting from {@code startFraction} (up = louder), clamped to 0..1.
     */
    public static float fractionAfterDrag(float startFraction, float startY, float y, float trackHeight) {
        if (trackHeight <= 0f) return startFraction;
        float f = startFraction + (startY - y) / trackHeight;
        return Math.max(0f, Math.min(1f, f));
    }

    /** Maps a touch Y inside a vertical track to a fraction: 1 at top, 0 at bottom, clamped. */
    public static float fractionFromTouchY(float y, float top, float bottom) {
        float h = bottom - top;
        if (h <= 0f) return 0f;
        float f = (bottom - y) / h;
        return Math.max(0f, Math.min(1f, f));
    }
}

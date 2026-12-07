package com.ahmed.floatingvolume;

/** Pure mapping between slider position (0 = bottom, 1 = top) and stream volume level. */
public final class VolumeMath {
    public static final int ICON_MUTED = 0;
    public static final int ICON_LOW = 1;
    public static final int ICON_HIGH = 2;

    private VolumeMath() {}

    public static int levelFromFraction(float fraction, int max) {
        if (max <= 0) return 0;
        float f = Math.max(0f, Math.min(1f, fraction));
        return Math.round(f * max);
    }

    public static float fractionFromLevel(int level, int max) {
        if (max <= 0) return 0f;
        int l = Math.max(0, Math.min(max, level));
        return (float) l / max;
    }

    /** Haptic tick index: every level on small scales, 30 ticks across large (fine) scales. */
    public static int tickIndex(int level, int max) {
        if (max <= 30) return level;
        return level * 30 / max;
    }

    public static int iconState(int level, int max) {
        if (level <= 0 || max <= 0) return ICON_MUTED;
        return level * 2 <= max ? ICON_LOW : ICON_HIGH;
    }
}

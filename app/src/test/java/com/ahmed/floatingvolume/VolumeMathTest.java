package com.ahmed.floatingvolume;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class VolumeMathTest {

    @Test
    public void roundTripsEveryLevelForCommonMaxValues() {
        int[] maxes = {1, 15, 25, 160};
        for (int max : maxes) {
            for (int level = 0; level <= max; level++) {
                float f = VolumeMath.fractionFromLevel(level, max);
                assertEquals("max=" + max + " level=" + level, level, VolumeMath.levelFromFraction(f, max));
            }
        }
    }

    @Test
    public void bottomMutesAndTopIsMax() {
        assertEquals(0, VolumeMath.levelFromFraction(0f, 15));
        assertEquals(15, VolumeMath.levelFromFraction(1f, 15));
    }

    @Test
    public void outOfRangeFractionIsClamped() {
        assertEquals(0, VolumeMath.levelFromFraction(-0.4f, 15));
        assertEquals(15, VolumeMath.levelFromFraction(1.7f, 15));
    }

    @Test
    public void fractionFromLevelHandlesZeroMax() {
        assertEquals(0f, VolumeMath.fractionFromLevel(3, 0), 0.0001f);
        assertEquals(0, VolumeMath.levelFromFraction(0.8f, 0));
    }

    @Test
    public void tickIndexIsLevelForSmallScales() {
        assertEquals(7, VolumeMath.tickIndex(7, 15));
    }

    @Test
    public void tickIndexGroupsFineScaleIntoThirtyTicks() {
        assertEquals(0, VolumeMath.tickIndex(0, 150));
        assertEquals(0, VolumeMath.tickIndex(4, 150));
        assertEquals(1, VolumeMath.tickIndex(5, 150));
        assertEquals(1, VolumeMath.tickIndex(9, 150));
        assertEquals(30, VolumeMath.tickIndex(150, 150));
    }

    @Test
    public void iconStateBoundaries() {
        assertEquals(VolumeMath.ICON_MUTED, VolumeMath.iconState(0, 15));
        assertEquals(VolumeMath.ICON_LOW, VolumeMath.iconState(1, 15));
        assertEquals(VolumeMath.ICON_LOW, VolumeMath.iconState(7, 15));   // 46%
        assertEquals(VolumeMath.ICON_HIGH, VolumeMath.iconState(8, 15));  // 53%
        assertEquals(VolumeMath.ICON_HIGH, VolumeMath.iconState(15, 15));
    }
}

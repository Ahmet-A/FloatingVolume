package com.ahmed.floatingvolume;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GeometryTest {

    @Test
    public void clampKeepsValueInRange() {
        assertEquals(0, Geometry.clamp(-50, 0, 100));
        assertEquals(100, Geometry.clamp(400, 0, 100));
        assertEquals(42, Geometry.clamp(42, 0, 100));
    }

    @Test
    public void clampWithInvertedRangeReturnsMin() {
        // widget larger than screen (e.g. tiny landscape height): pin to min edge
        assertEquals(0, Geometry.clamp(30, 0, -20));
    }

    @Test
    public void inCircleEdgeCases() {
        assertTrue(Geometry.inCircle(100, 100, 100, 100, 50));
        assertTrue(Geometry.inCircle(150, 100, 100, 100, 50));   // exactly on edge
        assertFalse(Geometry.inCircle(151, 100, 100, 100, 50));
        assertFalse(Geometry.inCircle(140, 140, 100, 100, 50));  // corner of bounding box
    }

    @Test
    public void fractionFromTouchYTopIsOneBottomIsZero() {
        assertEquals(1f, Geometry.fractionFromTouchY(20, 20, 220), 0.0001f);
        assertEquals(0f, Geometry.fractionFromTouchY(220, 20, 220), 0.0001f);
        assertEquals(0.5f, Geometry.fractionFromTouchY(120, 20, 220), 0.0001f);
    }

    @Test
    public void dragUpRaisesRelativeToStart() {
        // track 200px tall; moving the finger up 20px adds 0.1 to wherever it started
        assertEquals(0.1f, Geometry.fractionAfterDrag(0f, 500, 480, 200), 0.0001f);
        assertEquals(0.6f, Geometry.fractionAfterDrag(0.5f, 500, 480, 200), 0.0001f);
    }

    @Test
    public void dragDownLowersAndClamps() {
        assertEquals(0.4f, Geometry.fractionAfterDrag(0.5f, 500, 520, 200), 0.0001f);
        assertEquals(0f, Geometry.fractionAfterDrag(0.1f, 500, 900, 200), 0.0001f);
        assertEquals(1f, Geometry.fractionAfterDrag(0.9f, 500, 0, 200), 0.0001f);
    }

    @Test
    public void tinyDragGivesFineStepNotJump() {
        // 150-step scale on a 375px track: 3px up from 0 is level 1, not 3
        float f = Geometry.fractionAfterDrag(0f, 500, 497, 375);
        assertEquals(1, VolumeMath.levelFromFraction(f, 150));
    }

    @Test
    public void dragOnDegenerateTrackKeepsStart() {
        assertEquals(0.3f, Geometry.fractionAfterDrag(0.3f, 500, 400, 0), 0.0001f);
    }

    @Test
    public void fractionFromTouchYIsClamped() {
        assertEquals(1f, Geometry.fractionFromTouchY(-300, 20, 220), 0.0001f);
        assertEquals(0f, Geometry.fractionFromTouchY(900, 20, 220), 0.0001f);
        assertEquals(0f, Geometry.fractionFromTouchY(50, 20, 20), 0.0001f); // degenerate track
    }
}

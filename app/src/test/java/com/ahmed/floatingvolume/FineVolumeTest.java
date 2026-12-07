package com.ahmed.floatingvolume;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Method;
import org.junit.Test;

public class FineVolumeTest {

    /** Shape seen on One UI: get(stream), set(stream, index, flags). */
    public static class SamsungLike {
        public int lastSet = -1;
        public int semGetFineVolume(int stream) { return 75; }
        public void semSetFineVolume(int stream, int index, int flags) { lastSet = index; }
    }

    /** Two-argument setter variant. */
    public static class TwoArgSetter {
        public int semGetFineVolume(int stream) { return 0; }
        public void semSetFineVolume(int stream, int index) { }
    }

    public static class NoFine {
        public int getStreamVolume(int stream) { return 3; }
    }

    @Test
    public void findsSamsungStyleMethods() {
        Method get = FineVolume.findGetter(SamsungLike.class);
        Method set = FineVolume.findSetter(SamsungLike.class);
        assertTrue(get != null && get.getParameterTypes().length == 1);
        assertTrue(set != null && set.getParameterTypes().length == 3);
    }

    @Test
    public void acceptsTwoArgumentSetter() {
        Method set = FineVolume.findSetter(TwoArgSetter.class);
        assertTrue(set != null && set.getParameterTypes().length == 2);
    }

    @Test
    public void returnsNullWhenMethodsAreMissing() {
        assertTrue(FineVolume.findGetter(NoFine.class) == null);
        assertTrue(FineVolume.findSetter(NoFine.class) == null);
    }

    @Test
    public void invokesSetterWithStreamIndexAndFlags() throws Exception {
        SamsungLike target = new SamsungLike();
        FineVolume.invokeSet(FineVolume.findSetter(SamsungLike.class), target, 3, 42);
        assertEquals(42, target.lastSet);
    }

    @Test
    public void consistencyAcceptsMatchingScales() {
        // fine 0..150 is 10x the standard 0..15 scale
        assertTrue(FineVolume.isConsistent(75, 7, 15));   // 7.5 vs 7
        assertTrue(FineVolume.isConsistent(75, 8, 15));   // 7.5 vs 8
        assertTrue(FineVolume.isConsistent(0, 0, 15));
        assertTrue(FineVolume.isConsistent(150, 15, 15));
    }

    @Test
    public void consistencyRejectsMismatchedScales() {
        assertFalse(FineVolume.isConsistent(7, 7, 15));     // getter returned the coarse value
        assertFalse(FineVolume.isConsistent(-1, 0, 15));    // error value
        assertFalse(FineVolume.isConsistent(151, 15, 15));  // out of range
        assertFalse(FineVolume.isConsistent(100, 3, 15));   // unrelated numbers
    }

    @Test
    public void consistencyAtZeroOnlyTrustsZero() {
        // when the standard volume is 0 we can't tell scales apart unless fine is small
        assertTrue(FineVolume.isConsistent(5, 0, 15));
        assertFalse(FineVolume.isConsistent(40, 0, 15));
    }
}

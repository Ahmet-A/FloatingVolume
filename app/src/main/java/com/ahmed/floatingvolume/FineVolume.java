package com.ahmed.floatingvolume;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Discovery helpers for Samsung One UI's fine media volume (0..150, i.e. 10 fine steps per
 * standard Android step). The methods are Samsung additions to AudioManager that are not in the
 * public SDK, so they are found by reflection and validated against the standard volume before use.
 * Kept free of Android types so it can be unit-tested on a plain JVM.
 */
public final class FineVolume {
    public static final int FINE_PER_STEP = 10;
    static final String GETTER = "semGetFineVolume";
    static final String SETTER = "semSetFineVolume";

    private FineVolume() {}

    /** Public {@code int semGetFineVolume(int stream)}, or null. */
    public static Method findGetter(Class<?> c) {
        for (Method m : c.getMethods()) {
            if (m.getName().equals(GETTER) && m.getReturnType() == int.class && allInts(m, 1)) return m;
        }
        return null;
    }

    /** Public {@code semSetFineVolume(int stream, int index[, int flags])}, preferring the 3-arg form. */
    public static Method findSetter(Class<?> c) {
        Method two = null;
        for (Method m : c.getMethods()) {
            if (!m.getName().equals(SETTER)) continue;
            if (allInts(m, 3)) return m;
            if (allInts(m, 2)) two = m;
        }
        return two;
    }

    public static int invokeGet(Method getter, Object target, int stream)
            throws IllegalAccessException, InvocationTargetException {
        return (Integer) getter.invoke(target, stream);
    }

    public static void invokeSet(Method setter, Object target, int stream, int index)
            throws IllegalAccessException, InvocationTargetException {
        if (setter.getParameterTypes().length == 3) setter.invoke(target, stream, index, 0);
        else setter.invoke(target, stream, index);
    }

    /**
     * True when {@code fine} looks like the same volume as {@code coarse} on a scale 10x finer:
     * in range and within one standard step of it.
     */
    public static boolean isConsistent(int fine, int coarse, int coarseMax) {
        if (coarseMax <= 0) return false;
        if (fine < 0 || fine > coarseMax * FINE_PER_STEP) return false;
        return Math.abs(fine / (double) FINE_PER_STEP - coarse) <= 1.0;
    }

    private static boolean allInts(Method m, int count) {
        Class<?>[] p = m.getParameterTypes();
        if (p.length != count) return false;
        for (Class<?> t : p) if (t != int.class) return false;
        return true;
    }
}

package com.ahmed.floatingvolume;

import android.media.AudioManager;
import java.lang.reflect.Method;

/**
 * Reads and sets media volume. Uses Samsung's fine 0..150 scale when it is available and agrees
 * with the standard volume; otherwise (or if a fine call ever fails) the standard 0..15 scale.
 */
public final class VolumeControl {
    private final AudioManager am;
    private final int stream;
    private Method getter, setter;
    private boolean fine;

    public VolumeControl(AudioManager am, int stream) {
        this.am = am;
        this.stream = stream;
        try {
            getter = FineVolume.findGetter(am.getClass());
            setter = FineVolume.findSetter(am.getClass());
            if (getter != null && setter != null) {
                int f = FineVolume.invokeGet(getter, am, stream);
                fine = FineVolume.isConsistent(f, am.getStreamVolume(stream), am.getStreamMaxVolume(stream));
            }
        } catch (Throwable t) {
            fine = false;
        }
    }

    public boolean isFine() { return fine; }

    public int max() {
        int coarseMax = am.getStreamMaxVolume(stream);
        return fine ? coarseMax * FineVolume.FINE_PER_STEP : coarseMax;
    }

    public int get() {
        if (fine) {
            try {
                return FineVolume.invokeGet(getter, am, stream);
            } catch (Throwable t) {
                fine = false;
            }
        }
        return am.getStreamVolume(stream);
    }

    /** Sets the level on the current scale (see {@link #max()}). */
    public void set(int level) {
        if (fine) {
            try {
                FineVolume.invokeSet(setter, am, stream, level);
                return;
            } catch (Throwable t) {
                fine = false;
                level = Math.round(level / (float) FineVolume.FINE_PER_STEP);
            }
        }
        am.setStreamVolume(stream, level, 0);
    }
}

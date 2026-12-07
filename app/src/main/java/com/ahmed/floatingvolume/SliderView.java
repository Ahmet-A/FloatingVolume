package com.ahmed.floatingvolume;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * The floating volume bar: a single rounded track with a white fill.
 * <ul>
 *   <li>Slide (vertically) to change the volume relative to where it is; tap to jump.</li>
 *   <li>Press and hold to pick the bar up, then drag to move it.</li>
 *   <li>Fully visible while in use; fades to {@link #IDLE_ALPHA} after {@link #IDLE_DELAY_MS}.</li>
 * </ul>
 * A transparent margin around the track makes it easier to grab without looking bigger.
 */
public class SliderView extends View {

    public interface Listener {
        void onLevelPicked(float fraction);
        void onTrackReleased();
        void onHandleDown(float rawX, float rawY);
        void onHandleDrag(float rawX, float rawY);
        void onHandleRelease(float rawX, float rawY);
    }

    private static final int TRACK_W_DP = 36;
    private static final int TRACK_H_DP = 200;
    private static final int PAD_DP = 10;
    public static final int WIDTH_DP = TRACK_W_DP + 2 * PAD_DP;
    public static final int HEIGHT_DP = TRACK_H_DP + 2 * PAD_DP;

    static final float ACTIVE_ALPHA = 1f;
    static final float IDLE_ALPHA = 0.35f;
    static final long IDLE_DELAY_MS = 3000;
    private static final long FADE_IN_MS = 120;
    private static final long FADE_OUT_MS = 500;
    private static final float PICKED_UP_SCALE = 1.06f;

    private final float density;
    private final int touchSlop;
    private final long longPressMs;
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path clip = new Path();

    private Listener listener;
    private float fraction;

    private static final int MODE_NONE = 0, MODE_PENDING = 1, MODE_TRACK = 2, MODE_MOVE = 3;
    private int mode = MODE_NONE;
    private float downX, downY, lastRawX, lastRawY;
    private float dragStartY, dragStartFraction;

    private final Runnable pickUp = new Runnable() {
        @Override
        public void run() {
            if (mode != MODE_PENDING) return;
            mode = MODE_MOVE;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            animate().scaleX(PICKED_UP_SCALE).scaleY(PICKED_UP_SCALE).setDuration(FADE_IN_MS).start();
            listener.onHandleDown(lastRawX, lastRawY);
        }
    };

    private final Runnable fadeOut = new Runnable() {
        @Override
        public void run() {
            if (mode == MODE_NONE) animate().alpha(IDLE_ALPHA).setDuration(FADE_OUT_MS).start();
        }
    };

    public SliderView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        ViewConfiguration vc = ViewConfiguration.get(context);
        touchSlop = vc.getScaledTouchSlop();
        longPressMs = ViewConfiguration.getLongPressTimeout();
        trackPaint.setColor(0x99202124);
        outlinePaint.setColor(0x4DFFFFFF);
        outlinePaint.setStyle(Paint.Style.STROKE);
        outlinePaint.setStrokeWidth(dp(1));
        fillPaint.setColor(0xFFFFFFFF);
        setContentDescription("Media volume");
        setAlpha(ACTIVE_ALPHA);
    }

    public void setListener(Listener l) { listener = l; }

    /** Shows the given level; ignored while the finger is sliding so the fill follows the finger. */
    public void setLevel(float fraction) {
        if (mode == MODE_TRACK) return;
        this.fraction = fraction;
        invalidate();
    }

    /** Brightens the bar and restarts the idle timer (e.g. when volume keys change the level). */
    public void wake() {
        animate().alpha(ACTIVE_ALPHA).setDuration(FADE_IN_MS).start();
        scheduleFade();
    }

    private void scheduleFade() {
        removeCallbacks(fadeOut);
        if (mode == MODE_NONE) postDelayed(fadeOut, IDLE_DELAY_MS);
    }

    private float dp(float v) { return v * density; }

    private float trackTop() { return dp(PAD_DP); }
    private float trackBottom() { return getHeight() - dp(PAD_DP); }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension((int) dp(WIDTH_DP), (int) dp(HEIGHT_DP));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        scheduleFade();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(fadeOut);
        removeCallbacks(pickUp);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas c) {
        float pad = dp(PAD_DP);
        float top = trackTop(), bottom = trackBottom();
        rect.set(pad, top, getWidth() - pad, bottom);
        float r = rect.width() / 2f;
        c.drawRoundRect(rect, r, r, trackPaint);

        if (fraction > 0f) {
            // Fill grows proportionally from a thin sliver, clipped to the track's rounded shape.
            float fillTop = bottom - (bottom - top) * fraction;
            clip.reset();
            clip.addRoundRect(rect, r, r, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            c.drawRect(rect.left, fillTop, rect.right, bottom, fillPaint);
            c.restore();
        }
        c.drawRoundRect(rect, r, r, outlinePaint);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (listener == null) return false;
        lastRawX = e.getRawX();
        lastRawY = e.getRawY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mode = MODE_PENDING;
                downX = e.getX();
                downY = e.getY();
                removeCallbacks(fadeOut);
                animate().alpha(ACTIVE_ALPHA).setDuration(FADE_IN_MS).start();
                postDelayed(pickUp, longPressMs);
                return true;

            case MotionEvent.ACTION_MOVE:
                if (mode == MODE_PENDING) {
                    if (Math.hypot(e.getX() - downX, e.getY() - downY) < touchSlop) return true;
                    // Moved before the hold timed out: it's a volume slide. Re-anchor here so
                    // crossing the slop doesn't itself change the level.
                    removeCallbacks(pickUp);
                    mode = MODE_TRACK;
                    dragStartY = e.getY();
                    dragStartFraction = fraction;
                } else if (mode == MODE_TRACK) {
                    apply(Geometry.fractionAfterDrag(dragStartFraction, dragStartY, e.getY(),
                            trackBottom() - trackTop()));
                } else if (mode == MODE_MOVE) {
                    listener.onHandleDrag(lastRawX, lastRawY);
                }
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(pickUp);
                int was = mode;
                if (was == MODE_PENDING && e.getActionMasked() == MotionEvent.ACTION_UP) {
                    apply(Geometry.fractionFromTouchY(e.getY(), trackTop(), trackBottom())); // tap jumps
                }
                mode = MODE_NONE;
                if (was == MODE_PENDING || was == MODE_TRACK) {
                    listener.onTrackReleased();
                } else if (was == MODE_MOVE) {
                    animate().scaleX(1f).scaleY(1f).setDuration(FADE_IN_MS).start();
                    listener.onHandleRelease(lastRawX, lastRawY);
                }
                scheduleFade();
                return true;

            default:
                return true;
        }
    }

    private void apply(float f) {
        fraction = f;
        invalidate();
        listener.onLevelPicked(fraction);
    }
}

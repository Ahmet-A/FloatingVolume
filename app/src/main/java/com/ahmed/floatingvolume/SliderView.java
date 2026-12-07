package com.ahmed.floatingvolume;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * The floating pill: grip at the top, volume track in the middle, speaker icon at the bottom.
 * Touching the track changes the volume; touching the grip or icon moves the whole widget.
 */
public class SliderView extends View {

    public interface Listener {
        void onLevelPicked(float fraction);
        void onTrackReleased();
        void onHandleDown(float rawX, float rawY);
        void onHandleDrag(float rawX, float rawY);
        void onHandleRelease(float rawX, float rawY);
    }

    public static final int WIDTH_DP = 56;
    public static final int HEIGHT_DP = 220;
    private static final int GRIP_DP = 24;
    private static final int ICON_DP = 52;
    private static final int INSET_DP = 8;

    private final float density;
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gripPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();

    private Listener listener;
    private float fraction;
    private int iconState = VolumeMath.ICON_HIGH;

    private static final int MODE_NONE = 0, MODE_TRACK = 1, MODE_HANDLE = 2;
    private int mode = MODE_NONE;
    private final Path clip = new Path();
    private final int touchSlop;
    private boolean trackMoved;
    private float dragStartY, dragStartFraction;

    public SliderView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        bgPaint.setColor(0xE6202124);
        trackPaint.setColor(0x33FFFFFF);
        fillPaint.setColor(0xFFFFFFFF);
        gripPaint.setColor(0x80FFFFFF);
        gripPaint.setStrokeCap(Paint.Cap.ROUND);
        gripPaint.setStrokeWidth(dp(3));
        iconFill.setColor(0xFFFFFFFF);
        iconStroke.setColor(0xFFFFFFFF);
        iconStroke.setStyle(Paint.Style.STROKE);
        iconStroke.setStrokeWidth(dp(2));
        iconStroke.setStrokeCap(Paint.Cap.ROUND);
        setContentDescription("Media volume");
    }

    public void setListener(Listener l) { listener = l; }

    /** Shows the given level; ignored while the finger is on the track so the fill tracks the finger. */
    public void setLevel(float fraction, int iconState) {
        if (mode == MODE_TRACK) { this.iconState = iconState; invalidate(); return; }
        this.fraction = fraction;
        this.iconState = iconState;
        invalidate();
    }

    public void setIconState(int iconState) {
        if (this.iconState != iconState) { this.iconState = iconState; invalidate(); }
    }

    public boolean isUserTouching() { return mode != MODE_NONE; }

    private float dp(float v) { return v * density; }

    private float trackTop() { return dp(GRIP_DP); }
    private float trackBottom() { return getHeight() - dp(ICON_DP); }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension((int) dp(WIDTH_DP), (int) dp(HEIGHT_DP));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        rect.set(0, 0, w, h);
        c.drawRoundRect(rect, w / 2f, w / 2f, bgPaint);

        // grip
        float gy = dp(GRIP_DP) / 2f + dp(2);
        c.drawLine(w / 2f - dp(8), gy, w / 2f + dp(8), gy, gripPaint);

        // track + fill
        float inset = dp(INSET_DP) + dp(6);
        float top = trackTop(), bottom = trackBottom();
        float r = (w - 2 * inset) / 2f;
        rect.set(inset, top, w - inset, bottom);
        c.drawRoundRect(rect, r, r, trackPaint);
        if (fraction > 0f) {
            // Fill grows proportionally from a thin sliver, clipped to the track's rounded shape.
            float fillTop = bottom - (bottom - top) * fraction;
            clip.reset();
            clip.addRoundRect(rect, r, r, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            c.drawRect(inset, fillTop, w - inset, bottom, fillPaint);
            c.restore();
        }

        drawSpeaker(c, w / 2f, h - dp(ICON_DP) / 2f);
    }

    private void drawSpeaker(Canvas c, float cx, float cy) {
        float s = dp(1);
        float left = cx - 9 * s;
        path.reset();
        path.moveTo(left, cy - 4 * s);
        path.lineTo(left + 5 * s, cy - 4 * s);
        path.lineTo(left + 11 * s, cy - 9 * s);
        path.lineTo(left + 11 * s, cy + 9 * s);
        path.lineTo(left + 5 * s, cy + 4 * s);
        path.lineTo(left, cy + 4 * s);
        path.close();
        c.drawPath(path, iconFill);

        float wx = left + 14 * s;
        if (iconState == VolumeMath.ICON_MUTED) {
            c.drawLine(wx, cy - 4 * s, wx + 7 * s, cy + 4 * s, iconStroke);
            c.drawLine(wx, cy + 4 * s, wx + 7 * s, cy - 4 * s, iconStroke);
            return;
        }
        rect.set(wx - 6 * s, cy - 5 * s, wx + 4 * s, cy + 5 * s);
        c.drawArc(rect, -60, 120, false, iconStroke);
        if (iconState == VolumeMath.ICON_HIGH) {
            rect.set(wx - 6 * s, cy - 10 * s, wx + 9 * s, cy + 10 * s);
            c.drawArc(rect, -60, 120, false, iconStroke);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (listener == null) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (e.getY() >= trackTop() && e.getY() <= trackBottom()) {
                    // No jump on touch: dragging moves the level relative to where it is now.
                    mode = MODE_TRACK;
                    trackMoved = false;
                    dragStartY = e.getY();
                    dragStartFraction = fraction;
                } else {
                    mode = MODE_HANDLE;
                    listener.onHandleDown(e.getRawX(), e.getRawY());
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (mode == MODE_TRACK) dragTo(e.getY());
                else if (mode == MODE_HANDLE) listener.onHandleDrag(e.getRawX(), e.getRawY());
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                int was = mode;
                if (was == MODE_TRACK && !trackMoved && e.getActionMasked() == MotionEvent.ACTION_UP) {
                    jumpTo(e.getY()); // a plain tap still jumps to that spot
                }
                mode = MODE_NONE;
                if (was == MODE_TRACK) listener.onTrackReleased();
                else if (was == MODE_HANDLE) listener.onHandleRelease(e.getRawX(), e.getRawY());
                return true;
            default:
                return true;
        }
    }

    private void dragTo(float y) {
        if (!trackMoved) {
            if (Math.abs(y - dragStartY) < touchSlop) return;
            // Re-anchor once past the slop so crossing it doesn't itself change the level.
            trackMoved = true;
            dragStartY = y;
            dragStartFraction = fraction;
            return;
        }
        apply(Geometry.fractionAfterDrag(dragStartFraction, dragStartY, y, trackBottom() - trackTop()));
    }

    private void jumpTo(float y) {
        apply(Geometry.fractionFromTouchY(y, trackTop(), trackBottom()));
    }

    private void apply(float f) {
        fraction = f;
        invalidate();
        listener.onLevelPicked(fraction);
    }
}

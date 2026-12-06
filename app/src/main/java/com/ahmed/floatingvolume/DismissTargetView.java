package com.ahmed.floatingvolume;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Round "X" drop target shown at the bottom-center while the slider is being dragged. */
public class DismissTargetView extends View {

    public static final int SIZE_DP = 96;
    private static final int RADIUS_DP = 30;
    private static final int HOT_RADIUS_DP = 40;

    private final float density;
    private final Paint circle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cross = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean hot;

    public DismissTargetView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        circle.setColor(0xCC202124);
        ring.setColor(0xFFFFFFFF);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(2 * density);
        cross.setColor(0xFFFFFFFF);
        cross.setStrokeWidth(3 * density);
        cross.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setHot(boolean hot) {
        if (this.hot != hot) {
            this.hot = hot;
            circle.setColor(hot ? 0xE6D93025 : 0xCC202124);
            invalidate();
        }
    }

    public boolean isHot() { return hot; }

    @Override
    protected void onMeasure(int w, int h) {
        int s = (int) (SIZE_DP * density);
        setMeasuredDimension(s, s);
    }

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float r = (hot ? HOT_RADIUS_DP : RADIUS_DP) * density;
        c.drawCircle(cx, cy, r, circle);
        c.drawCircle(cx, cy, r, ring);
        float a = 9 * density;
        c.drawLine(cx - a, cy - a, cx + a, cy + a, cross);
        c.drawLine(cx - a, cy + a, cx + a, cy - a, cross);
    }
}

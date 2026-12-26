package com.spaghetti.unroot;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/** Five lines that grow across the window while the app is busy. */
public class StrandsView extends View {
    private static final float[] LENGTHS = {0.92f, 0.97f, 0.88f, 1f, 0.94f};
    private static final int GROW = 900, STAGGER = 80, CYCLE = 1500;

    private final Paint paint = new Paint();
    private final DecelerateInterpolator ease = new DecelerateInterpolator();
    private ValueAnimator clock;
    private int elapsed = CYCLE;
    private boolean busy;

    public StrandsView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void start(int color) {
        paint.setColor(color);
        busy = true;
        setVisibility(VISIBLE);
        if (isAttachedToWindow()) startClock();
        invalidate();
    }

    void stop() {
        busy = false;
        stopClock();
        setVisibility(INVISIBLE);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (busy) startClock();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopClock();
        super.onDetachedFromWindow();
    }

    private void startClock() {
        stopClock();
        // With animations turned off the lines stay at full length.
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        elapsed = 0;
        clock = ValueAnimator.ofInt(0, CYCLE).setDuration(CYCLE);
        clock.setInterpolator(new LinearInterpolator());
        clock.setRepeatCount(ValueAnimator.INFINITE);
        clock.addUpdateListener(a -> {
            elapsed = (int) a.getAnimatedValue();
            invalidate();
        });
        clock.start();
    }

    private void stopClock() {
        if (clock != null) clock.cancel();
        clock = null;
        elapsed = CYCLE;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int line = Math.max(1, Math.round(2 * getResources().getDisplayMetrics().density));
        int top = (getHeight() - line * (LENGTHS.length * 2 - 1)) / 2;
        for (int i = 0; i < LENGTHS.length; i++) {
            float grown = Math.max(0f, Math.min(1f, (elapsed - i * STAGGER) / (float) GROW));
            float right = getWidth() * LENGTHS[i] * ease.getInterpolation(grown);
            canvas.drawRect(0, top, right, top + line, paint);
            top += line * 2;
        }
    }
}

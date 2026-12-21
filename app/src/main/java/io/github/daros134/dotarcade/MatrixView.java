package io.github.daros134.dotarcade;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

/** Matrix preview: a recorded demo or a live toy that reacts to motion; runs only while visible. */
final class MatrixView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int maxPx;
    private int[][] demo;
    private Toy toy;
    private Motion motion;
    private int[] frame;
    private int index;
    private boolean visible, moving;
    private final Runnable next = this::next;

    MatrixView(Context c, int maxDp) {
        super(c);
        maxPx = (int) (maxDp * getResources().getDisplayMetrics().density);
    }

    void setDemo(int[][] frames) {
        toy = null;
        demo = frames;
        index = 0;
        frame = frames[0];
        invalidate();
        schedule();
    }

    void setToy(Toy t, Motion m) {
        toy = t;
        motion = m;
        frame = t.frame(100);
        invalidate();
        schedule();
    }

    private void next() {
        if (toy != null) {
            toy.step(Toy.STEP_MS / 1000f, motion.front);
            frame = toy.frame(100);
        } else {
            index = (index + 1) % demo.length;
            frame = demo[index];
        }
        invalidate();
        postDelayed(next, Toy.STEP_MS);
    }

    private void schedule() {
        removeCallbacks(next);
        boolean move = visible && toy != null;
        if (motion != null && move != moving) {
            moving = move;
            if (move) motion.acquire(); else motion.release();
        }
        if (visible && frame != null) postDelayed(next, Toy.STEP_MS);
    }

    @Override public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        visible = isVisible;
        schedule();
    }

    @Override protected void onMeasure(int w, int h) {
        int s = Math.min(MeasureSpec.getSize(w), maxPx);
        setMeasuredDimension(s, s);
    }

    @Override protected void onDraw(Canvas c) {
        float s = getWidth() / 512f;
        p.setColor(Color.BLACK);
        c.drawCircle(256 * s, 256 * s, 256 * s, p);
        for (int y = 0; y < Toy.N; y++) for (int x = 0; x < Toy.N; x++) {
            if (!Toy.isLed(x, y)) continue;
            int v = 28 + (frame == null ? 0 : frame[y * Toy.N + x]) * 227 / 255;
            p.setColor(Color.rgb(v, v, v));
            float l = (36 + x * 34.17f) * s, t = (36 + y * 34.17f) * s;
            c.drawRect(l, t, l + 30 * s, t + 30 * s, p);
        }
    }
}

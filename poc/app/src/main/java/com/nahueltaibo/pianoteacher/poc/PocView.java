package com.nahueltaibo.pianoteacher.poc;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

final class PocView extends View implements Pen {
    private final App app;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Canvas canvas;
    private float scale = 1;

    PocView(Context context, App app) { super(context); this.app = app; }

    @Override protected void onDraw(Canvas c) {
        canvas = c;
        scale = getHeight() / 360f;
        c.save();
        c.scale(scale, scale);
        app.frame(this, System.nanoTime() / 1e9);
        c.restore();
        postInvalidateOnAnimation();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) app.tap(e.getX() / scale, e.getY() / scale);
        return true;
    }

    @Override public float width() { return getWidth() / scale; }

    @Override public void rect(float x, float y, float w, float h, float r, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        canvas.drawRoundRect(x, y, x + w, y + h, r, r, paint);
    }

    @Override public void oval(float cx, float cy, float rx, float ry, float degrees, float thickness, int color) {
        paint.setStyle(thickness > 0 ? Paint.Style.STROKE : Paint.Style.FILL);
        paint.setStrokeWidth(thickness);
        paint.setColor(color);
        canvas.save();
        canvas.rotate(degrees, cx, cy);
        canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, paint);
        canvas.restore();
    }

    @Override public void line(float x1, float y1, float x2, float y2, float thickness, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(thickness);
        paint.setColor(color);
        canvas.drawLine(x1, y1, x2, y2, paint);
    }

    @Override public void text(String s, float x, float baseline, float size, int align, boolean bold, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTextSize(size);
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        paint.setTextAlign(align == LEFT ? Paint.Align.LEFT : align == RIGHT ? Paint.Align.RIGHT : Paint.Align.CENTER);
        canvas.drawText(s, x, baseline, paint);
    }
}

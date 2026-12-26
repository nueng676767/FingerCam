package com.example.fingercam;

import android.content.Context;
import android.graphics.*;
import android.view.View;

class ScanView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    ScanView(Context c) { super(c); }

    @Override
    protected void onDraw(Canvas c) {
        float side = getWidth() * 0.6f;
        float l = (getWidth() - side) / 2, t = (getHeight() - side) / 2;
        p.setColor(Color.CYAN);
        p.setShadowLayer(30, 0, 0, Color.CYAN);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(6);
        c.drawRoundRect(l, t, l + side, t + side, 40, 40, p);
        float y = t + side * (System.currentTimeMillis() % 1500) / 1500f;
        c.drawLine(l, y, l + side, y, p);
        postInvalidateOnAnimation();
    }
}

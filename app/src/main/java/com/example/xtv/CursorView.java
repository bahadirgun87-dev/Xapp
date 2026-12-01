package com.example.xtv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Kumanda ile hareket ettirilen fare imleci. Dokunmayı yutmaz, sadece çizer. */
public class CursorView extends View {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();
    private float x, y;
    private final float s;

    public CursorView(Context c) {
        super(c);
        s = c.getResources().getDisplayMetrics().density;
        fill.setColor(0xFFFFFFFF);
        fill.setStyle(Paint.Style.FILL);
        stroke.setColor(0xFF000000);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(2f * s);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        setClickable(false);
        setFocusable(false);
    }

    public void setPosition(float px, float py) {
        x = px;
        y = py;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        arrow.reset();
        arrow.moveTo(x, y);
        arrow.lineTo(x, y + 20f * s);
        arrow.lineTo(x + 5f * s, y + 15f * s);
        arrow.lineTo(x + 10f * s, y + 24f * s);
        arrow.lineTo(x + 13f * s, y + 22.5f * s);
        arrow.lineTo(x + 8f * s, y + 14f * s);
        arrow.lineTo(x + 14f * s, y + 14f * s);
        arrow.close();
        canvas.drawPath(arrow, fill);
        canvas.drawPath(arrow, stroke);
    }
}

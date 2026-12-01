package com.example.xtv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Kumanda ile hareket ettirilen fare imleci. Küçük bir görünümdür; translation ile taşınır. */
public class CursorView extends View {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();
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
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    public int sizePx() {
        return (int) (30f * s);
    }

    /** İmleç ucunun ekran konumu (sol-üst köşe = uç). */
    public void setPosition(float px, float py) {
        setTranslationX(px - 2f * s);
        setTranslationY(py - 2f * s);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float o = 2f * s;
        arrow.reset();
        arrow.moveTo(o, o);
        arrow.lineTo(o, o + 20f * s);
        arrow.lineTo(o + 5f * s, o + 15f * s);
        arrow.lineTo(o + 10f * s, o + 24f * s);
        arrow.lineTo(o + 13f * s, o + 22.5f * s);
        arrow.lineTo(o + 8f * s, o + 14f * s);
        arrow.lineTo(o + 14f * s, o + 14f * s);
        arrow.close();
        canvas.drawPath(arrow, fill);
        canvas.drawPath(arrow, stroke);
    }
}

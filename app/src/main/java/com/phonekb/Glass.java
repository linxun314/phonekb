package com.phonekb;

import android.graphics.*;
import android.graphics.drawable.GradientDrawable;

/** Static highlights. All bounds are the same ones used for hit testing. */
final class Glass {
    static final int INK = 0xff191926;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF shadow = new RectF();
    private final float d;

    Glass(float density) { d = density; }

    static GradientDrawable background() {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xfff7f9ff, 0xffe6ebfc, 0xffdedaff, 0xffe6efff}) {
            private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path ribbon = new Path();

            @Override protected void onBoundsChange(Rect bounds) {
                super.onBoundsChange(bounds);
                float w = bounds.width(), h = bounds.height();
                ribbon.rewind();
                ribbon.moveTo(0,h*.86f);
                ribbon.cubicTo(w*.51f,h*.77f,w*.82f,h*.73f,w,h*.55f);
                ribbon.lineTo(w,h*.68f);
                ribbon.cubicTo(w*.4f,h*.69f,w*.41f,h*.81f,0,h*.93f);
                ribbon.close();
                light.setShader(new LinearGradient(w*.40f,h*.73f,w*.55f,h*.84f,
                        new int[]{0x00ffffff,0x5affffff,0x39b1a4ff,0x00b2b1ff}, null, Shader.TileMode.CLAMP));
            }

            @Override public void draw(Canvas c) {
                super.draw(c);
                c.drawPath(ribbon,light);
            }
        };
    }

    void panel(Canvas c, RectF box, float radius, boolean down) {
        if (box.isEmpty()) return;
        paint.setStyle(Paint.Style.FILL);
        shadow.set(box);
        for (int i = 3; i > 0; i--) {
            float inset = d * i * .85f;
            shadow.set(box.left-inset, box.top, box.right+inset, box.bottom+inset*2);
            paint.setColor(0x0c7979b2);
            c.drawRoundRect(shadow,radius+inset,radius+inset,paint);
        }
        paint.setAlpha(255);
        paint.setShader(new LinearGradient(box.left,box.top,box.right,box.bottom,
                down ? 0x99c6bfff : 0x99ffffff, down ? 0xbbe3ddff : 0x44f4f6ff,Shader.TileMode.CLAMP));
        c.drawRoundRect(box,radius,radius,paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.25f*d);
        paint.setColor(0xddffffff);
        c.drawRoundRect(box,radius,radius,paint);
    }

    void disc(Canvas c, float x, float y, float radius, boolean down) {
        panel(c, new RectF(x-radius,y-radius,x+radius,y+radius),radius,down);
    }
}

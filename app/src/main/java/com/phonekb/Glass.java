package com.phonekb;

import android.graphics.*;
import android.graphics.drawable.GradientDrawable;

/** Static highlights. All bounds are the same ones used for hit testing. */
final class Glass {
    static final int INK = 0xff191b37;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF shadow = new RectF();
    private final float d;

    Glass(float density) { d = density; }

    static GradientDrawable background() {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xfff7f9ff, 0xffeef0ff, 0xffdedbfc, 0xffe6efff}) {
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

    private final Shader pearl = new LinearGradient(0,0,1,0,0x99ffffff,0x44f4f6ff,Shader.TileMode.CLAMP);
    private final Shader pressed = new LinearGradient(0,0,1,0,0x99c6bfff,0xbbe3ddff,Shader.TileMode.CLAMP);

    // Map a unit horizontal gradient to the diagonal without per-frame trigonometry.
    private final float[] diagonal = {1,0,0,0,1,0,0,0,1};
    private float[] panelTransform(float w,float h,float x,float y) {
        diagonal[0] = diagonal[4] = w;
        diagonal[1] = -h;
        diagonal[3] = h;
        diagonal[2] = x;
        diagonal[5] = y;
        return diagonal;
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
        Shader face = down ? pressed : pearl;
        float w = box.width(), h = box.height();
        transform.setValues(panelTransform(w,h,box.left,box.top));
        face.setLocalMatrix(transform);
        paint.setShader(face);
        c.drawRoundRect(box,radius,radius,paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.25f*d);
        paint.setColor(0xddffffff);
        c.drawRoundRect(box,radius,radius,paint);
    }

    private final RectF discBounds = new RectF();
    private final Shader ivory = gradient(0xffffffff, 0xfff8f8fb, 0xffdedee7);
    private final Shader violet = gradient(0xffa79aff, 0xff8171f1, 0xff5646cd);
    private final Shader steel = gradient(0xffa4a4b6, 0xfffafbff, 0xff9293a6);
    private final Shader wheel = new SweepGradient(0,0,new int[]{
            0xff9e9fae,0xfffafbff,0xffb5b5c2,0xffffffff,0xff9798a7,
            0xffeeeeF8,0xffbdbdca,0xffffffff,0xff9e9fae},null);
    private final Matrix transform = new Matrix();

    private static Shader gradient(int a,int b,int c) {
        return new LinearGradient(0,0,0,1,new int[]{a,b,c},null,Shader.TileMode.CLAMP);
    }

    void key(Canvas c, RectF box, float r, boolean down, boolean accent) {
        if (box.isEmpty()) return;
        paint.setStyle(Paint.Style.FILL);
        if (!down) {
            shadow.set(box);
            shadow.offset(0,1.4f*d);
            paint.setColor(0x43575577);
            c.drawRoundRect(shadow,r,r,paint);
        }
        Shader face = accent ? violet : ivory;
        transform.setScale(1, down ? -box.height() : box.height());
        transform.postTranslate(0,down ? box.bottom : box.top);
        face.setLocalMatrix(transform);
        paint.setColor(Color.WHITE);
        paint.setShader(face);
        c.drawRoundRect(box,r,r,paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(.7f*d);
        paint.setColor(down ? 0xff8779ed : 0xcaffffff);
        c.drawRoundRect(box,r,r,paint);
    }

    void disc(Canvas c, float x, float y, float radius, boolean down) {
        discBounds.set(x-radius,y-radius,x+radius,y+radius);
        key(c,discBounds,radius,down,false);
    }

    void dial(Canvas c,float x,float y,float r,boolean down) {
        disc(c,x,y,r,down);
        if (r<=0) return;
        c.save();
        c.translate(x,y);
        paint.setStrokeWidth(Math.max(d,r*.017f));
        for(int i=0;i<72;i++) {
            paint.setColor(i<14 ? 0xff7760ea : 0xffa1a1b0);
            c.drawLine(0,-r*.94f,0,-r*(i%6==0?.81f:.85f),paint);
            c.rotate(5);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        paint.setShader(wheel);
        c.drawCircle(0,0,r*(down?.74f:.77f),paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(.55f*d);
        paint.setColor(0x40ffffff);
        for(int i=1;i<28;i++) c.drawCircle(0,0,r*i*.026f,paint);
        c.restore();
    }

    void thumb(Canvas c,RectF box,boolean down) {
        float r=box.width()/2;
        transform.setRotate(-90);
        transform.postScale(box.width(),1);
        transform.postTranslate(box.left,0);
        steel.setLocalMatrix(transform);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        paint.setShader(steel);
        c.drawRoundRect(box,r,r,paint);
        paint.setShader(null);
        paint.setColor(down ? 0xff4931cc : 0xff8974ec);
        c.drawRoundRect(box.left+r*.45f,box.top+r*.4f,box.right-r*.45f,
                box.top+r*.4f+2*d,d,d,paint);
        paint.setStrokeWidth(.75f*d);
        paint.setColor(0x775e607a);
        for(float y=box.top+r;y<box.bottom-r;y+=3*d)
            c.drawLine(box.left+.2f*r,y+2*d,box.right-.2f*r,y-2*d,paint);
    }
}

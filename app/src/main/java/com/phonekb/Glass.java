package com.phonekb;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Static highlights. All bounds are the same ones used for hit testing. */
final class Glass {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF shadow = new RectF();
    private final float d;

    Glass(float density) { d = density; }

    static Drawable background() { return Materials.background(Ui.finish); }

    private final Shader pearl = new LinearGradient(0,0,1,0,0x99ffffff,0x44faf5ee,Shader.TileMode.CLAMP);
    private final Shader pressed = new LinearGradient(0,0,1,0,Ui.KEY_PRESSED,Ui.SURFACE,Shader.TileMode.CLAMP);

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
            paint.setColor(0x0b544331);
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

    void track(Canvas c,RectF area) {
        panel(c,area,(Ui.wood()?22:12)*d,false);
        paint.setStrokeWidth(1.25f*d);
        paint.setColor(Ui.TEXT_DIM);
        paint.setAlpha(116);
        for(int i=0;i<4;i++) {
            c.save();
            c.translate(i%2==0?area.left:area.right,i<2?area.top:area.bottom);
            c.scale(i%2==0?1:-1,i<2?1:-1);
            c.drawLine(14*d,14*d,25*d,14*d,paint);
            c.drawLine(14*d,14*d,14*d,25*d,paint);
            c.restore();
        }
        paint.setAlpha(255);
    }

    private final RectF discBounds = new RectF();
    private final Shader ivory = gradient(0xffffffff, Ui.SURFACE, Ui.SURFACE_2);
    private final Shader accentFace = gradient(Ui.wood()?0xffa67453:0xffdc4931, Ui.ACCENT, Ui.wood()?0xff533421:0xff941d10);

    private final Shader wheel = new SweepGradient(0,0,new int[]{
            0xffab9478,0xfffff9ed,0xffccbba6,0xffffffff,0xffa28a72,
            0xfff6ebd9,0xffcebea7,0xffffffff,0xffab9478},null);
    private final Matrix transform = new Matrix();

    private static Shader gradient(int a,int b,int c) {
        return new LinearGradient(0,0,0,1,new int[]{a,b,c},null,Shader.TileMode.CLAMP);
    }

    void key(Canvas c, RectF box, float r, boolean down, boolean accent) {
        if (box.isEmpty()) return;
        paint.setStyle(Paint.Style.FILL);
        if (!Ui.wood() && box != discBounds) r = Math.min(r,5*d);
        if (!down) {
            shadow.set(box);
            shadow.offset(0,1.4f*d);
            paint.setColor(0x47534032);
            c.drawRoundRect(shadow,r,r,paint);
        }
        Shader face = accent ? accentFace : ivory;
        transform.setScale(1, down ? -box.height() : box.height());
        transform.postTranslate(0,down ? box.bottom : box.top);
        face.setLocalMatrix(transform);
        paint.setColor(Color.WHITE);
        paint.setShader(face);
        c.drawRoundRect(box,r,r,paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(.7f*d);
        paint.setColor(down ? Ui.ACCENT : 0xcaffffff);
        c.drawRoundRect(box,r,r,paint);
    }

    void disc(Canvas c, float x, float y, float radius, boolean down) {
        discBounds.set(x-radius,y-radius,x+radius,y+radius);
        key(c,discBounds,radius,down,false);
    }

    void dial(Canvas c,float x,float y,float r,boolean down) {
        disc(c,x,y,r,down);
        if (r<=0) return;
        if (!Ui.wood()) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(stone);
            c.drawCircle(x,y,r*.96f,paint);
            paint.setShader(null);
            return;
        }
        c.save();
        c.translate(x,y);
        paint.setStrokeWidth(Math.max(d,r*.017f));
        for(int i=0;i<72;i++) {
            paint.setColor(i<14 ? Ui.ACCENT : 0xffa1a1b0);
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

    private final Shader stone = Materials.texture(Finish.STONE,false);
    private final Shader walnut = Ui.wood() ? Materials.texture(Finish.WOOD,true) : null;
    void thumb(Canvas c,RectF box,boolean down) {
        float r=Math.min(box.width()/2,d*(Ui.wood()?9:5));
        shadow.set(box);
        shadow.offset(0,d);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x50503c2c);
        c.drawRoundRect(shadow,r,r,paint);
        paint.setColor(down?Ui.TEXT:Ui.ACCENT);
        if (!down) paint.setShader(walnut);
        c.drawRoundRect(box,r,r,paint);
        paint.setShader(null);
        paint.setStrokeWidth(d);
        paint.setColor(0x9affffff);
        for(int i=-1;i<=1;i++) {
            float y=box.centerY()+i*4*d;
            c.drawLine(box.centerX()-box.width()*.21f,y,box.centerX()+box.width()*.21f,y,paint);
        }
    }
}

package com.phonekb;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** The same scaled artwork appears on the pairing screen and appearance cards. */
final class PairingArt extends View {
    private final Paint p=Ui.fill(Color.WHITE);
    private final Path shape=new Path();
    private final Finish finish;
    private final Shader wall,trim;
    private final Shader metal=new SweepGradient(160,90,new int[]{0xff997f63,0xfffff9e5,0xffb5a184,
            0xfffcf3de,0xff997f63},null);
    private final Shader ball=new RadialGradient(173,138,11,0xffffa487,0xffa81a0c,Shader.TileMode.CLAMP);

    PairingArt(Context c) { this(c,Ui.finish); }
    PairingArt(Context c,Finish f) {
        super(c);
        finish=f;
        wall=Materials.texture(f,false);
        trim=Materials.texture(f,true);
    }

    @Override protected void onDraw(Canvas c) {
        float scale=Math.min(getWidth()/320f,getHeight()/180f);
        c.save();
        c.translate(getWidth()/2f,getHeight()/2f);
        c.scale(scale,scale);
        c.translate(-160,-90);
        c.clipRect(0,0,320,180);
        p.setColor(Color.WHITE);
        p.setShader(wall);
        c.drawRect(0,0,320,180,p);
        if(finish==Finish.WOOD) {
            p.setShader(trim);
            c.drawRect(0,167,320,180,p);
            p.setShader(null);
            p.setColor(0xff5b4533);
            for(int ring=9;ring<=15;ring++) {
                int count=ring*6;
                for(int i=0;i<count;i++) {
                    double a=(i+.5*(ring%2))*Math.PI*2/count;
                    c.drawCircle(160+(float)Math.cos(a)*ring*4.8f,90+(float)Math.sin(a)*ring*4.8f,1.4f,p);
                }
            }
            p.setColor(0x50362519);
            c.drawCircle(160,94,39,p);
            p.setColor(Color.WHITE);
            p.setShader(metal);
            c.drawCircle(160,90,38,p);
            p.setShader(null);
            p.setColor(finish.ink);
            p.setStrokeWidth(2);
            c.drawLine(174,66,178,59,p);
            c.drawCircle(281,149,5,p);
            p.setColor(0xff9ca24a);
            c.drawCircle(281,149,3.5f,p);
        } else {
            p.setShader(null);
            plane(c,0x36312b26,0,0,212,0,0,143);
            plane(c,0x5554493c,0,52,90,96,90,147,0,171);
            plane(c,0x9b332f29,90,96,134,81,134,141,90,147);
            plane(c,0x89695c52,221,43,320,-9,320,176,221,146);
            plane(c,0xb434302b,188,62,221,43,221,146,188,140);
            plane(c,0x32ffffff,134,141,188,140,293,180,20,180);
            plane(c,0x57382e26,178,148,167,144,104,158);
            p.setColor(Color.WHITE);
            p.setShader(ball);
            c.drawCircle(176,140,8,p);
            p.setShader(null);
        }
        c.restore();
    }
    private void plane(Canvas c,int color,float... xy) {
        shape.rewind();
        shape.moveTo(xy[0],xy[1]);
        for(int i=2;i<xy.length;i+=2) shape.lineTo(xy[i],xy[i+1]);
        shape.close();
        p.setColor(color);
        c.drawPath(shape,p);
    }
}

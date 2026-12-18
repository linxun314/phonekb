package com.phonekb;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import java.util.Random;

/** Repeating material samples. Pixel arrays are generated once, never during pointer movement. */
final class Materials {
    private static final int SIZE = 192;
    private static final Bitmap[] cache = new Bitmap[3];

    private static Bitmap sample(int type) {
        if (cache[type]!=null) return cache[type];
        Random random = new Random(2901 + type);
        int[] pixels = new int[SIZE*SIZE];
        int base = type==2 ? 0xff835234 : type==1 ? Finish.WOOD.base : Finish.STONE.base;
        for(int y=0;y<SIZE;y++) {
            double v = y*Math.PI*2/SIZE;
            for(int x=0;x<SIZE;x++) {
                double u=x*Math.PI*2/SIZE;
                int light=random.nextInt(13)-6;
                if (type==0) {
                    light+=3*Math.sin(u*2+Math.cos(v*3))*Math.cos(v);
                    if(random.nextInt(125)==0) light-=20;
                } else if(type==1) {
                    light+=((x%4==0 || y%4==0) ? -7 : 3);
                } else {
                    double grain = v*20 + Math.sin(u)*2 + Math.sin(v*3+u)*1.6;
                    light+=10*Math.sin(grain)+7*Math.cos(3*grain)+5*Math.sin(v*6);
                }
                pixels[y*SIZE+x]=base+light*0x010101;
            }
        }
        return cache[type]=Bitmap.createBitmap(pixels,SIZE,SIZE,Bitmap.Config.ARGB_8888);
    }

    static Shader texture(Finish finish, boolean trim) {
        int type=finish==Finish.STONE ? 0 : trim ? 2 : 1;
        return new BitmapShader(sample(type),Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);
    }

    static Drawable background(Finish finish) {
        return new Drawable() {
            final Paint p=new Paint();
            final Shader surface=texture(finish,false);
            Shader daylight;
            @Override protected void onBoundsChange(Rect b) {
                if (b.isEmpty()) return;
                daylight=new LinearGradient(0,0,b.width(),b.height(),
                    finish==Finish.STONE ? new int[]{0x24342822,0x09342822,0x42ffffff,0x02ffffff,0x1330231a}
                            : new int[]{0x60ffffff,0x35ffffff,0x32ffffff,0x05ffffff,0x15704420},
                    new float[]{0,.158f,.164f,.79f,1},Shader.TileMode.CLAMP);
            }
            @Override public void draw(Canvas c) {
                p.setShader(surface);
                c.drawRect(getBounds(),p);
                p.setShader(daylight);
                c.drawRect(getBounds(),p);
            }
            @Override public void setAlpha(int alpha) { p.setAlpha(alpha); }
            @Override public void setColorFilter(ColorFilter filter) { p.setColorFilter(filter); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }
    private Materials() {}
}

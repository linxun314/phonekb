package com.phonekb;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Decorative device illustration in a fixed aspect viewport. */
final class PairingArt extends View {
    private final Paint ink = Ui.fill(Glass.INK);
    private final Shader screen = new LinearGradient(160,50,308,145,
            0xfffafaff,0xffa59af7,Shader.TileMode.CLAMP);

    PairingArt(Context context) { super(context); }

    @Override protected void onDraw(Canvas c) {
        float scale = Math.min(getWidth()/320f,getHeight()/180f);
        c.save();
        c.translate(getWidth()/2f,getHeight()/2f);
        c.scale(scale,scale);
        c.translate(-160,-90);
        ink.setColor(0x240d1230);
        c.drawRoundRect(9,34,79,156,13,13,ink);
        c.drawRoundRect(146,42,311,152,10,10,ink);
        ink.setColor(Glass.INK);
        c.drawRoundRect(9,30,79,152,13,13,ink);
        c.drawRoundRect(146,38,311,148,10,10,ink);
        ink.setShader(screen);
        c.drawRoundRect(152,44,305,142,6,6,ink);
        ink.setShader(null);
        ink.setColor(Color.WHITE);
        ink.setTextAlign(Paint.Align.CENTER);
        ink.setTextSize(31);
        c.drawText("ᛒ",44,102,ink);
        ink.setColor(Ui.ACCENT);
        for(int i=0;i<3;i++) c.drawCircle(97+i*15,91,3,ink);
        c.restore();
    }
}

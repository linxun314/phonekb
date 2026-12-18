package com.phonekb;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import java.util.function.IntConsumer;

/** Scrollable settings screen with a fixed back target and flexible labels. */
final class ControlPage {
    final LinearLayout body;
    final Dialog dialog;
    private final Activity a;
    private int dp(int n) { return Ui.dpi(a,n); }

    ControlPage(Activity owner,String title) {
        a=owner;
        dialog=new Dialog(a,android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout root=new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.background());
        root.setFitsSystemWindows(true);
        LinearLayout header=new LinearLayout(a);
        header.setGravity(Gravity.CENTER_VERTICAL);
        IconView back=new IconView(a,Icons.BACK,Ui.TEXT);
        back.setInset(.19f);
        back.setContentDescription("返回");
        back.setOnClickListener(v->dialog.dismiss());
        header.addView(back,dp(56),dp(60));
        TextView heading=text(title,23,Ui.TEXT);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(heading);
        root.addView(header);
        ScrollView scroll=new ScrollView(a);
        body=new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad=Math.max(dp(16),(a.getResources().getDisplayMetrics().widthPixels-dp(580))/2);
        body.setPadding(pad,dp(4),pad,dp(32));
        scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        dialog.setContentView(root);
        Window w=dialog.getWindow();
        w.setStatusBarColor(Ui.BG);
        w.setNavigationBarColor(Ui.BG);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    private TextView text(String value,int size,int color) {
        TextView t=new TextView(a);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    void section(String title) {
        TextView t=text(title,14,Ui.TEXT_DIM);
        t.setPadding(dp(6),dp(18),0,dp(8));
        body.addView(t);
    }

    void row(int icon,String label,Runnable action) {
        LinearLayout line=new LinearLayout(a);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setMinimumHeight(dp(58));
        line.setPadding(dp(12),dp(8),dp(16),dp(8));
        line.setBackground(Ui.rounded(a,Ui.SURFACE,Ui.wood()?15:7));
        IconView symbol=new IconView(a,icon,Ui.TEXT);
        line.addView(symbol,dp(36),dp(36));
        TextView name=text(label,16,Ui.TEXT);
        name.setPadding(dp(10),0,dp(8),0);
        line.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        line.addView(text("›",22,Ui.TEXT_DIM));
        line.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.bottomMargin=dp(3);
        body.addView(line,lp);
    }

    void toggle(String title,boolean value,java.util.function.Consumer<Boolean> change) {
        gesture(0,title,value,change);
    }

    void gesture(int fingers,String title,boolean value,java.util.function.Consumer<Boolean> change) {
        Switch sw=new Switch(a);
        sw.setText(title);
        sw.setTextColor(Ui.TEXT);
        sw.setTextSize(16);
        sw.setChecked(value);
        sw.setSwitchPadding(dp(12));
        sw.setPadding(dp(14),dp(10),dp(14),dp(10));
        sw.setMinHeight(dp(56));
        sw.setBackground(Ui.rounded(a,Ui.SURFACE,10));
        sw.setThumbTintList(new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_checked},{}},new int[]{Ui.ACCENT,Ui.TEXT_DIM}));
        sw.setTrackTintList(android.content.res.ColorStateList.valueOf(Ui.SURFACE_2));
        sw.setOnCheckedChangeListener((v,on)->change.accept(on));
        if (fingers>0) {
            android.graphics.drawable.Drawable mark=new android.graphics.drawable.Drawable() {
                final android.graphics.Paint pen=Ui.fill(Ui.ACCENT);
                public void draw(android.graphics.Canvas c) {
                    c.save();
                    c.translate(getBounds().centerX(),getBounds().centerY());
                    c.scale(dp(40)/40f,dp(40)/40f);
                    pen.setStrokeWidth(1.8f);
                    pen.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                    for(int i=0;i<fingers;i++) {
                        float x=(i-(fingers-1)*.5f)*9;
                        float y=Math.abs(x)*.36f;
                        pen.setStyle(android.graphics.Paint.Style.STROKE);
                        pen.setColor(Ui.TEXT_DIM);
                        c.drawRoundRect(x-3.2f,y-7,x+3.2f,y+8,3.2f,3.2f,pen);
                        pen.setColor(Ui.ACCENT);
                        pen.setStyle(android.graphics.Paint.Style.FILL);
                        c.drawCircle(x,y-11,2,pen);
                    }
                    c.restore();
                }
                public void setAlpha(int alpha) { pen.setAlpha(alpha); }
                public void setColorFilter(android.graphics.ColorFilter f) { pen.setColorFilter(f); }
                public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
            };
            mark.setBounds(0,0,dp(40),dp(40));
            sw.setCompoundDrawables(mark,null,null,null);
            sw.setCompoundDrawablePadding(dp(10));
        }
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.bottomMargin=dp(3);
        body.addView(sw,lp);
    }

    void choices(String title,String[] labels,int active,IntConsumer change) {
        section(title);
        RadioGroup group=new RadioGroup(a);
        group.setBackground(Ui.rounded(a,Ui.SURFACE,12));
        group.setPadding(dp(10),0,dp(10),0);
        for(int i=0;i<labels.length;i++) {
            RadioButton b=new RadioButton(a);
            b.setId(View.generateViewId());
            b.setText(labels[i]);
            b.setTextColor(Ui.TEXT);
            b.setTextSize(15);
            b.setMinHeight(dp(50));
            b.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
            group.addView(b,-1,-2);
            if(i==active) group.check(b.getId());
        }
        group.setOnCheckedChangeListener((g,id)->change.accept(g.indexOfChild(g.findViewById(id))));
        body.addView(group);
    }

    void leave(Runnable next) { dialog.dismiss(); next.run(); }
    void show() { dialog.show(); }
}

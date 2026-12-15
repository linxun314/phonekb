package com.phonekb;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.RectF;
import android.widget.*;

/** The thumb position is transient. Only the rail geometry is persisted. */
final class StripOptions {
    private final SharedPreferences prefs;
    private final Context context;
    int width, inset, height, position;
    boolean left, visible;

    StripOptions(Context c) {
        context = c;
        prefs = c.getSharedPreferences("scroll_strip_" + c.getResources().getConfiguration().orientation,0);
        load();
    }

    void load() {
        width = prefs.getInt("width",38);
        inset = prefs.getInt("inset",0);
        height = prefs.getInt("height",100);
        position = prefs.getInt("position",50);
        left = prefs.getBoolean("left",false);
        visible = prefs.getBoolean("visible",true);
    }

    void save() {
        prefs.edit().putInt("width",width).putInt("inset",inset).putInt("height",height)
                .putInt("position",position).putBoolean("left",left).putBoolean("visible",visible).apply();
    }

    void place(RectF pad, RectF rail, float d) {
        if (!visible) { rail.setEmpty(); return; }
        float w = pad.width()/d, h = pad.height()/d;
        float size = Math.min(w,Math.max(56,width+12));
        float margin = Math.min(inset,Math.max(0,(w-size)/2));
        float x = left ? margin : w-margin-size;
        float length = Math.min(h,Math.max(144,h*height/100));
        float y = pad.top/d + (h-length)*position/100;
        rail.set(x*d,y*d,(x+size)*d,(y+length)*d);
    }

    void move(RectF pad, RectF rail, float x, float y, float d) {
        left = x < pad.centerX();
        inset = Math.max(0,Math.min(80,Math.round(((left ? x : pad.right-x)-rail.width()/2)/d)));
        float range = pad.height()-rail.height();
        if (range > 1) position = Math.max(0,Math.min(100,Math.round(100*(y-pad.top-rail.height()/2)/range)));
        place(pad,rail,d);
    }

    private SeekBar slider(LinearLayout box,String name,int value,int min,int max,String suffix) {
        TextView label = new TextView(context);
        label.setTextColor(Glass.INK);
        box.addView(label);
        SeekBar bar = new SeekBar(context);
        bar.setMin(min); bar.setMax(max);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b,int v,boolean user) { label.setText(name+"   "+v+suffix); }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
        bar.setProgress(value);
        label.setText(name+"   "+value+suffix);
        box.addView(bar,-1,Ui.dpi(context,48));
        return bar;
    }

    void show(Runnable update) {
        ScrollView scroll = new ScrollView(context);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        int space = Ui.dpi(context,20);
        box.setPadding(space,0,space,space);
        scroll.addView(box);
        CheckBox enabled = new CheckBox(context);
        enabled.setText("显示滚动条"); enabled.setChecked(visible); box.addView(enabled);
        CheckBox side = new CheckBox(context);
        side.setText("放在左侧"); side.setChecked(left); box.addView(side);
        SeekBar size = slider(box,"宽度",width,26,56," dp");
        SeekBar edge = slider(box,"距边缘",inset,0,80," dp");
        SeekBar length = slider(box,"高度",height,50,100,"%");
        SeekBar alignment = slider(box,"垂直位置",position,0,100,"%");
        TextView help = new TextView(context);
        help.setText("0% 靠上，50% 居中，100% 靠下。缩短后可上下移动。长按白色滑块后拖动可直接定位。");
        box.addView(help);
        new AlertDialog.Builder(context).setTitle("滚动条位置与大小").setView(scroll)
                .setPositiveButton("保存",(dialog,i)->{
                    visible=enabled.isChecked(); left=side.isChecked(); width=size.getProgress();
                    inset=edge.getProgress(); height=length.getProgress(); position=alignment.getProgress();
                    save(); update.run();
                }).setNeutralButton("恢复默认",(dialog,i)->{ prefs.edit().clear().apply(); load(); update.run(); })
                .setNegativeButton("取消",null).show();
    }
}

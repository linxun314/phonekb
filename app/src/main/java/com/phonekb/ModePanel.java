package com.phonekb;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.widget.LinearLayout;
import java.util.function.IntConsumer;

/** Bottom navigation lives outside the page, so it cannot intercept typing or pad gestures. */
final class ModePanel extends LinearLayout {
    private final Paint rule=Ui.fill(Ui.ACCENT);
    private final RectF box = new RectF();
    private final float d;
    private int active;

    ModePanel(Context context, String[] names, IntConsumer select) {
        super(context);
        d = getResources().getDisplayMetrics().density;

        setWillNotDraw(false);
        setPadding((int)(10*d), (int)(5*d), (int)(10*d), (int)(7*d));
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            View item = new Tab(context,i,names[i]);
            item.setOnClickListener(v -> select.accept(index));
            addView(item, new LayoutParams(0,-1,1));
        }
    }

    void select(int index, boolean hidden) {
        active = index;
        setVisibility(hidden ? GONE : VISIBLE);
        for (int i=0; i<getChildCount(); i++) getChildAt(i).setSelected(i==index);
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        box.set(8*d,4*d,getWidth()-8*d,getHeight()-8*d);
        rule.setColor(Ui.SURFACE_2);
        c.drawRect(box.left,box.bottom-2*d,box.right,box.bottom,rule);
        android.view.View v = getChildAt(active);
        box.set(v.getLeft()+2*d,7*d,v.getRight()-2*d,getHeight()-11*d);
        rule.setColor(Ui.ACCENT);
        c.drawRoundRect(v.getLeft()+12*d,getHeight()-7*d,v.getRight()-12*d,getHeight()-4*d,d,d,rule);
    }

    private static final class Tab extends View {
        private final int icon;
        private final Paint pen = Ui.fill(Ui.TEXT);
        private final RectF box = new RectF();
        private final float unit;

        private final Paint text;
        private final String name;

        Tab(Context context,int index,String name) {
            super(context);
            unit = getResources().getDisplayMetrics().density;
            icon = Icons.KEYS + index;
            this.name = name;
            text = Ui.text(context,12,Ui.TEXT);
            setContentDescription(name);
        }

        @Override protected void onDraw(Canvas c) {
            float x=getWidth()/2f, y=getHeight()/2f-8*unit, r=15*unit;
            box.set(x-r,y-r,x+r,y+r);
            pen.setColor(isSelected()?Ui.ACCENT:Ui.TEXT);
            text.setColor(pen.getColor());
            Icons.draw(c,icon,box,pen);
            text.setFakeBoldText(isSelected());
            Ui.textCenter(c,name,x,getHeight()/2f+14*unit,text);
        }
    }
}

package com.phonekb;

import android.content.SharedPreferences;
import android.graphics.*;
import android.view.MotionEvent;
import java.util.Arrays;

/** All geometry here is in dp. Slots 0..1 sticks, 2 cross, 3..8 keys, 9..12 faces. */
final class XboxEditor {
    private final SharedPreferences prefs;
    private final RectF[] slots = new RectF[13];
    final RectF bar = new RectF();
    private final float[] saved = new float[26], draft = new float[26], origin = new float[26];
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float width, height, downX, downY, guideX, guideY;
    private int drag = -1;
    boolean editing, group = true, applied;

    XboxEditor(SharedPreferences prefs) {
        this.prefs = prefs;
        for (int i=0;i<slots.length;i++) slots[i]=new RectF();
        for (int i=0;i<saved.length;i++) saved[i]=prefs.getFloat("xbox_offset_"+i,0);
    }

    void begin() {
        if (applied) System.arraycopy(saved,0,draft,0,saved.length);
        else Arrays.fill(draft,0);
        editing=true;
        drag=-1;
    }

    void command(int index) {
        drag=-1;
        if (index==1) { Arrays.fill(draft,0); return; }
        if (index==2) { group=!group; return; }
        if (index==3) {
            SharedPreferences.Editor e=prefs.edit();
            for (int i=0;i<saved.length;i++) e.putFloat("xbox_offset_"+i,saved[i]=draft[i]);
            e.apply();
        }
        editing=false;
    }

    void arrange(float w,float h,float d,RectF[] views) {
        width=w; height=h;
        for (int i=0;i<slots.length;i++) {
            RectF v=views[i];
            slots[i].set(v.left/d,v.top/d,v.right/d,v.bottom/d);
        }
        float[] offsets=editing ? draft : saved;
        shift(offsets,1);
        applied=valid();
        if (!applied) {
            shift(offsets,-1);
            if (editing) { Arrays.fill(draft,0); drag=-1; }
            return;
        }
        for (int i=0;i<slots.length;i++)
            if (!views[i].isEmpty()) views[i].offset(offsets[2*i]*d,offsets[2*i+1]*d);
    }

    private void shift(float[] offsets,int sign) {
        for (int i=0;i<slots.length;i++)
            slots[i].offset(sign*offsets[2*i],sign*offsets[2*i+1]);
    }

    private boolean valid() {
        for (int i=0;i<slots.length;i++) {
            RectF r=slots[i];
            if (r.isEmpty()) continue;
            if (r.left<0 || r.top<0 || r.right>width || r.bottom>height || RectF.intersects(bar,r)) return false;
            for (int k=0;k<i;k++) {
                RectF other=slots[k];
                if (other.isEmpty() || !RectF.intersects(r,other)) continue;
                if (k<9 || Math.hypot(r.centerX()-other.centerX(),r.centerY()-other.centerY())
                        < (r.width()+other.width())/2+1) return false;
            }
        }
        return true;
    }

    private boolean moving(int i) { return i==drag || (group && drag>=9 && i>=9); }

    void touch(MotionEvent e,float d) {
        float x=e.getX()/d, y=e.getY()/d;
        int action=e.getActionMasked();
        if (action==MotionEvent.ACTION_DOWN) {
            drag=-1;
            guideX=guideY=-1;
            for (int i=0;i<slots.length;i++) {
                RectF r=slots[i];
                if (r.contains(x,y) && (i<9 || Math.hypot(x-r.centerX(),y-r.centerY())<=r.width()/2)) {
                    drag=i;
                    downX=x; downY=y;
                    System.arraycopy(draft,0,origin,0,draft.length);
                    break;
                }
            }
        } else if (action==MotionEvent.ACTION_MOVE && drag>=0) {
            float dx=x-downX+origin[2*drag]-draft[2*drag];
            float dy=y-downY+origin[2*drag+1]-draft[2*drag+1];
            float cx=slots[drag].centerX()+dx, cy=slots[drag].centerY()+dy;
            guideX=guideY=-1;
            for (int i=0;i<slots.length;i++) {
                if (moving(i) || slots[i].isEmpty()) continue;
                if (Math.abs(cx-slots[i].centerX())<3) guideX=slots[i].centerX();
                if (Math.abs(cy-slots[i].centerY())<3) guideY=slots[i].centerY();
            }
            if (guideX>=0) dx+=guideX-cx;
            if (guideY>=0) dy+=guideY-cy;
            for (int i=0;i<slots.length;i++) if (moving(i)) slots[i].offset(dx,dy);
            if (valid()) {
                for (int i=0;i<slots.length;i++) if (moving(i)) {
                    draft[2*i]+=dx; draft[2*i+1]+=dy;
                }
            } else {
                for (int i=0;i<slots.length;i++) if (moving(i)) slots[i].offset(-dx,-dy);
                guideX=guideY=-1;
            }
        } else if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL
                || action==MotionEvent.ACTION_POINTER_UP && e.getActionIndex()==0) drag=-1;
    }

    void draw(Canvas c,int pressed,boolean full,boolean touch) {
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(1.4f);
        pen.setColor(Ui.ACCENT);
        if (editing) {
            for (int i=0;i<slots.length;i++) {
                RectF r=slots[i];
                if (r.isEmpty()) continue;
                pen.setStrokeWidth(moving(i)?2.5f:1);
                pen.setAlpha(drag<0 || moving(i)?255:70);
                if (i<2 || i>=9) c.drawCircle(r.centerX(),r.centerY(),r.width()/2,pen);
                else c.drawRoundRect(r,8,8,pen);
            }
            pen.setAlpha(255);
            pen.setStrokeWidth(1.4f);
            if (drag>=0 && guideX>=0) c.drawLine(guideX,0,guideX,height,pen);
            if (drag>=0 && guideY>=0) c.drawLine(0,guideY,width,guideY,pen);
        }
        int count=editing?4:3;
        float step=bar.width()/count;
        for (int i=0;i<count;i++) {
            c.save();
            c.translate(bar.left+(i+.5f)*step,bar.centerY());
            pen.setColor(i==pressed || (editing ? i==3 : i==2 && touch) ? Ui.ACCENT : Ui.TEXT);
            if (editing) {
                pen.setStyle(Paint.Style.FILL);
                pen.setTextSize(13);
                pen.setTextAlign(Paint.Align.CENTER);
                c.drawText(i==0?"取消":i==1?"重置":i==2?(group?"整组":"单键"):"保存",0,5,pen);
            } else if (i==0) {
                for (int k=0;k<4;k++) {
                    float p=full?4:10, q=14-p;
                    c.drawLine(p,p,p,q,pen); c.drawLine(p,p,q,p,pen);
                    c.rotate(90);
                }
            } else if (i==1) {
                c.drawCircle(0,0,8,pen); c.drawCircle(0,0,3,pen);
                pen.setStrokeWidth(3);
                for (int k=0;k<8;k++) { c.drawLine(0,8,0,11,pen); c.rotate(45); }
                pen.setStrokeWidth(1.4f);
            } else {
                c.drawRoundRect(-12,-9,12,9,3,3,pen);
                c.drawLine(-12,3,12,3,pen); c.drawLine(0,3,0,9,pen);
            }
            c.restore();
        }
    }
}

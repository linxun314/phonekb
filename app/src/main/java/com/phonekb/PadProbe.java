package com.phonekb;

import android.content.Context;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.util.Log;

/** Replays real two-pointer events into detached views. No host, no setting changes. */
final class PadProbe implements PadController.Output {
    private int wheel,right,left,other,held;
    private final boolean early;
    private final ControlPadView view;
    private final float d;

    private PadProbe(Context context,boolean keyboard,boolean early) {
        this.early=early;
        d=context.getResources().getDisplayMetrics().density;
        view=new ControlPadView(context,this,keyboard,keyboard);
        view.setPortraitPage(!keyboard);
        view.layout(0,0,(int)(390*d),(int)(320*d));
    }

    public boolean clickOnDown(){return early;}
    public void mouseWheel(int steps){wheel+=steps;}
    public void mouseClick(int button){if(button==2) right++; else left++;}
    public void mouseButtons(int buttons){
        held=buttons;
        if(buttons==1) left++; else if(buttons!=0) other++;
    }
    public void mouseMove(int x,int y,long time){other++;}
    public void tapCombo(int mods,int key){other++;}
    public void tapConsumer(int key){other++;}
    public boolean keyboardPress(int mods,int key){other++;return true;}
    public void keyboardRelease(){other++;}

    private void event(long t,int ms,int action,int count,float offset) {
        MotionEvent.PointerProperties[] ids=new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] points=new MotionEvent.PointerCoords[count];
        for(int i=0;i<count;i++){
            ids[i]=new MotionEvent.PointerProperties();
            ids[i].id=i;
            ids[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
            points[i]=new MotionEvent.PointerCoords();
            points[i].x=(150+60*i)*d;
            points[i].y=(125+offset)*d;
        }
        MotionEvent e=MotionEvent.obtain(t,t+ms,action,count,ids,points,0,0,1,1,0,0,
                android.view.InputDevice.SOURCE_TOUCHSCREEN,0);
        view.dispatchTouchEvent(e);
        e.recycle();
    }

    private void pair(float delta,boolean cancel) {
        long t=SystemClock.uptimeMillis()-120;
        event(t,0,MotionEvent.ACTION_DOWN,1,0);
        event(t,25,MotionEvent.ACTION_POINTER_DOWN | (1<<8),2,0);
        if(cancel) event(t,50,MotionEvent.ACTION_CANCEL,2,0);
        else {
            event(t,65,MotionEvent.ACTION_MOVE,2,delta);
            event(t,90,MotionEvent.ACTION_POINTER_UP | (1<<8),2,delta);
            event(t,110,MotionEvent.ACTION_UP,1,delta);
        }
    }

    static void check(Context ctx) {
        for(boolean keyboard:new boolean[]{true,false}) for(boolean early:new boolean[]{true,false}) {
            PadProbe p=new PadProbe(ctx,keyboard,early);
            long now=SystemClock.uptimeMillis()-200;
            p.event(now,0,MotionEvent.ACTION_DOWN,1,0);
            p.event(now,40,MotionEvent.ACTION_UP,1,0);
            p.pair(0,false);
            boolean ok=p.left==1 && p.right==1 && p.wheel==0;
            p.pair(6,false);
            ok &= p.wheel!=0;
            p.pair(-6,false);
            p.pair(0,true);
            ok &= p.left==1 && p.right==1 && p.wheel==0 && p.other==0;
            if (early) {
                long t=SystemClock.uptimeMillis()-500;
                p.event(t,0,MotionEvent.ACTION_DOWN,1,0);
                p.event(t,100,MotionEvent.ACTION_MOVE,1,20);
                ok &= p.held==1;
                p.event(t,350,MotionEvent.ACTION_POINTER_DOWN | (1<<8),2,20);
                ok &= p.held==0;
                p.event(t,390,MotionEvent.ACTION_MOVE,2,32);
                p.event(t,410,MotionEvent.ACTION_POINTER_UP,2,32);
                p.event(t,430,MotionEvent.ACTION_UP,1,32);
                ok &= p.wheel!=0 && p.right==1 && p.held==0;
            }
            p.view.cancelInput();
            Log.i("PhoneKB-Pad","keyboard="+keyboard+" clickDown="+early+" passed="+ok
                    +" left="+p.left+" right="+p.right+" other="+p.other);
        }
    }
}

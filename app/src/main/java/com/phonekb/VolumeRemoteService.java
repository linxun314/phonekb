package com.phonekb;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

public final class VolumeRemoteService extends AccessibilityService {
    static final String PREFS="volume_remote";
    private static VolumeRemoteService instance;
    private static boolean armed;
    private final PageKeys keys=new PageKeys();
    private SharedPreferences options;

    static boolean available() { return instance!=null; }
    static boolean enabled() { return armed && available(); }

    static void arm(boolean on) {
        armed=on && available();
        if (instance==null) return;
        instance.keys.reset();
        AccessibilityServiceInfo info=instance.getServiceInfo();
        if (info==null) { armed=false; return; }
        int flag=AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        info.flags=armed ? info.flags | flag : info.flags & ~flag;
        instance.setServiceInfo(info);
    }

    @Override protected void onServiceConnected() {
        options=getSharedPreferences(PREFS,MODE_PRIVATE);
        instance=this;
        arm(false);
    }

    @Override public void onDestroy() {
        if (instance==this) { armed=false; instance=null; }
        super.onDestroy();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() { keys.reset(); }

    @Override protected boolean onKeyEvent(KeyEvent event) {
        int code=event.getKeyCode();
        if (!armed || (code!=KeyEvent.KEYCODE_VOLUME_UP && code!=KeyEvent.KEYCODE_VOLUME_DOWN)
                || !event.isFromSource(android.view.InputDevice.SOURCE_KEYBOARD) && event.getDeviceId()<0)
            return false;
        HidManager hid=HidManager.get(this);
        boolean ready=hid.isConnected() && !getSystemService(PowerManager.class).isInteractive()
                && getSystemService(AudioManager.class).getMode()==AudioManager.MODE_NORMAL;
        int result=keys.handle(ready,code,event.getAction()==KeyEvent.ACTION_DOWN,
                event.getRepeatCount(),event.getEventTime(),options.getBoolean("repeat",true),
                options.getInt("interval",500));
        if (result==PageKeys.PASS) return false;
        if (result==PageKeys.SEND) {
            boolean up=(code==KeyEvent.KEYCODE_VOLUME_UP)^options.getBoolean("reverse",false);
            switch (options.getInt("mode",0)) {
                case 1: hid.tapKey(0,up?HidConstants.KEY_PAGE_UP:HidConstants.KEY_PAGE_DOWN); break;
                case 2: hid.mouseWheel(up?1:-1); break;
                case 3: hid.tapKey(0,up?HidConstants.KEY_LEFT:HidConstants.KEY_RIGHT); break;
                default: hid.tapKey(0,up?HidConstants.KEY_UP:HidConstants.KEY_DOWN);
            }
            if (options.getBoolean("vibrate",false))
                getSystemService(Vibrator.class).vibrate(VibrationEffect.createOneShot(15,80));
        }
        return true;
    }
}

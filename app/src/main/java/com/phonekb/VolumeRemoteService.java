package com.phonekb;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.VolumeProvider;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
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

    private MediaSession session;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable monitor=this::syncRoute;
    private boolean registered;
    private long lastEvent,lastPage;
    private int lastDirection;
    private final BroadcastReceiver screen=new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) releaseRoute();
            else syncRoute();
        }
    };

    static void connectionChanged() {
        if (instance!=null && armed) instance.syncRoute();
    }

    private boolean ready() {
        return armed && instance==this && HidManager.get(this).isConnected()
                && !getSystemService(PowerManager.class).isInteractive()
                && getSystemService(AudioManager.class).getMode()==AudioManager.MODE_NORMAL;
    }

    private final VideoScroll video=new VideoScroll();
    private android.bluetooth.BluetoothDevice videoHost;
    private final Runnable videoTick=this::sendVideoStep;

    private void cancelVideo() {
        main.removeCallbacks(videoTick);
        video.cancel();
        videoHost=null;
    }

    private void sendVideoStep() {
        HidManager hid=HidManager.get(this);
        if (!ready() || videoHost==null || !videoHost.equals(hid.getHost())
                || options.getInt("mode",0)!=VideoScroll.MODE) {
            cancelVideo();
            return;
        }
        byte[] report=video.nextReport();
        if (report==null || !hid.sendVideoReport(report)) {
            cancelVideo();
            return;
        }
        if (video.pending()) main.postDelayed(videoTick,video.delayMs());
        else videoHost=null;
    }

    private void releaseRoute() {
        cancelVideo();
        video.heartbeat(false,0);
        main.removeCallbacks(monitor);
        keys.reset();
        if (session==null) return;
        session.release();
        session=null;
        Log.i("PhoneKB-Remote","media released");
    }

    private void syncRoute() {
        main.removeCallbacks(monitor);
        if (!ready()) {
            releaseRoute();
            if (armed && instance==this && HidManager.get(this).isConnected()
                    && !getSystemService(PowerManager.class).isInteractive())
                main.postDelayed(monitor,1000);
            return;
        }
        byte[] idle=video.heartbeat(options.getInt("mode",0)==VideoScroll.MODE,
                SystemClock.elapsedRealtime());
        if (idle!=null) {
            boolean queued=HidManager.get(this).sendVideoReport(idle);
            Log.i("PhoneKB-Remote","video heartbeat queued="+queued);
        }
        if (session==null) {
            lastDirection=0;
            MediaSession active=new MediaSession(this,"PhoneKB pages");
            session=active;
            active.setPlaybackToRemote(new VolumeProvider(VolumeProvider.VOLUME_CONTROL_RELATIVE,100,50) {
                @Override public void onAdjustVolume(int direction) {
                    main.post(()->{
                        if (session!=active || !ready()) return;
                        if (direction!=AudioManager.ADJUST_RAISE && direction!=AudioManager.ADJUST_LOWER) return;
                        long now=SystemClock.elapsedRealtime();
                        boolean held=direction==lastDirection && now-lastEvent<190;
                        lastEvent=now;
                        lastDirection=direction;
                        if (held && (!options.getBoolean("repeat",true)
                                || now-lastPage<options.getInt("interval",500))) return;
                        lastPage=now;
                        Log.i("PhoneKB-Remote","media volume received");
                        page(direction==AudioManager.ADJUST_RAISE);
                    });
                }
            });
            active.setPlaybackState(new PlaybackState.Builder()
                    .setState(PlaybackState.STATE_PLAYING,PlaybackState.PLAYBACK_POSITION_UNKNOWN,1f).build());
            active.setActive(true);
            Log.i("PhoneKB-Remote","media active");
        }
        main.postDelayed(monitor,1000);
    }

    static Runnable onChange;
    static boolean requested() { return armed; }
    static boolean available() { return instance!=null; }
    static boolean enabled() { return armed && available(); }

    static void arm(boolean on) {
        armed=on;
        android.util.Log.i("PhoneKB-Remote","requested="+on+" bound="+available());
        if (instance==null) return;
        instance.keys.reset();
        instance.syncRoute();
        AccessibilityServiceInfo info=instance.getServiceInfo();
        if (info==null) return;
        int flag=AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        info.flags=armed ? info.flags | flag : info.flags & ~flag;
        instance.setServiceInfo(info);
        if (onChange!=null) onChange.run();
    }

    @Override protected void onServiceConnected() {
        options=getSharedPreferences(PREFS,MODE_PRIVATE);
        instance=this;
        if (!registered) {
            IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_SCREEN_ON);
            registerReceiver(screen,filter);
            registered=true;
        }
        arm(armed);
    }

    @Override public void onDestroy() {
        releaseRoute();
        if (registered) unregisterReceiver(screen);
        if (instance==this) {
            instance=null;
            if (onChange!=null) onChange.run();
        }
        super.onDestroy();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() { keys.reset(); cancelVideo(); }

    @Override protected boolean onKeyEvent(KeyEvent event) {
        int code=event.getKeyCode();
        if (!armed || (code!=KeyEvent.KEYCODE_VOLUME_UP && code!=KeyEvent.KEYCODE_VOLUME_DOWN))
            return false;
        HidManager hid=HidManager.get(this);
        boolean screenOff=!getSystemService(PowerManager.class).isInteractive();
        boolean audioFree=getSystemService(AudioManager.class).getMode()==AudioManager.MODE_NORMAL;
        boolean ready=hid.isConnected() && screenOff && audioFree;
        if (event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0)
            android.util.Log.i("PhoneKB-Remote","volume received screenOff="+screenOff
                    +" connected="+hid.isConnected()+" audioFree="+audioFree);
        int result=keys.handle(ready,code,event.getAction()==KeyEvent.ACTION_DOWN,
                event.getRepeatCount(),event.getEventTime(),options.getBoolean("repeat",true),
                options.getInt("interval",500));
        if (result==PageKeys.PASS) return false;
        if (result==PageKeys.SEND) page(code==KeyEvent.KEYCODE_VOLUME_UP);
        return true;
    }

    private void page(boolean plus) {
            HidManager hid=HidManager.get(this);
            boolean up=plus^options.getBoolean("reverse",false);
            switch (options.getInt("mode",0)) {
                case VideoScroll.MODE:
                    if (!video.begin(up,options.getInt("video_strength",1),SystemClock.elapsedRealtime())) return;
                    videoHost=hid.getHost();
                    sendVideoStep();
                    break;
                case 1: hid.remotePage(false,up?HidConstants.KEY_PAGE_UP:HidConstants.KEY_PAGE_DOWN); break;
                case 2: hid.remotePage(true,up?1:-1); break;
                case 3: hid.remotePage(false,up?HidConstants.KEY_LEFT:HidConstants.KEY_RIGHT); break;
                default: hid.remotePage(false,up?HidConstants.KEY_UP:HidConstants.KEY_DOWN);
            }
            if (options.getBoolean("vibrate",false))
                getSystemService(Vibrator.class).vibrate(VibrationEffect.createOneShot(15,80));
    }
}

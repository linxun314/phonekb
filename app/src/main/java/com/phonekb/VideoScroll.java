package com.phonekb;

/** One bounded wheel gesture per accepted page action. */
final class VideoScroll {
    static final int MODE=4, GAP_MS=16;
    private int remaining,step,wakeSteps;
    private int delay;
    int delayMs() { return delay; }
    private long nextAllowed;

    boolean begin(boolean up,int strength,long now) {
        if (now<nextAllowed || remaining!=0) return false;
        nextAllowed=now+180;
        wakeSteps=4;
        remaining=strength==0?3:strength==2?8:5;
        step=up?4:-4;
        return true;
    }

    // Send discrete HID packets: normal pointer coalescing can cancel opposite deltas.
    byte[] nextReport() {
        if (remaining==0) return null;
        if (wakeSteps>0) {
            boolean outward=wakeSteps-- > 2;
            delay=wakeSteps==0 ? 120 : GAP_MS;
            return new byte[]{0,(byte)(outward?10:-10),0,0};
        }
        remaining--;
        delay=GAP_MS;
        return new byte[]{0,0,0,(byte)step};
    }

    boolean pending() { return remaining>0; }
    void cancel() { remaining=wakeSteps=0; nextAllowed=0; }
}

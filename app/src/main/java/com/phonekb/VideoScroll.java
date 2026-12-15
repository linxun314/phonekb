package com.phonekb;

/** One bounded wheel gesture per accepted page action. */
final class VideoScroll {
    static final int MODE=4, GAP_MS=16;
    private int remaining,step;
    private long nextAllowed;

    boolean begin(boolean up,int strength,long now) {
        if (now<nextAllowed || remaining!=0) return false;
        nextAllowed=now+180;
        remaining=strength==0?3:strength==2?8:5;
        step=up?4:-4;
        return true;
    }

    int next() {
        if (remaining==0) return 0;
        remaining--;
        return step;
    }

    boolean pending() { return remaining>0; }
    void cancel() { remaining=0; nextAllowed=0; }
}

package com.phonekb;

/** Use hardware repeats only: a lost key-up can never leave a timer turning pages. */
final class PageKeys {
    static final int PASS=0, CONSUME=1, SEND=2;
    private int active=-1;
    private long last;
    void reset() { active=-1; }

    int handle(boolean ready,int code,boolean down,int repeats,long now,boolean repeat,int interval) {
        if (!ready) { reset(); return PASS; }
        if (!down) {
            if (active!=code) return PASS;
            reset();
            return CONSUME;
        }
        if (repeats==0) {
            active=code;
            last=now;
            return SEND;
        }
        if (active!=code) return PASS;
        if (!repeat || now-last<interval) return CONSUME;
        last=now;
        return SEND;
    }
}

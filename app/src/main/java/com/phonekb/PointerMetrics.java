package com.phonekb;

import java.util.Arrays;

/** Last continuous burst. Reading later cannot dilute the rate with idle time. */
final class PointerMetrics {
    private static final int SIZE = 128;
    private final long[] ages = new long[SIZE], costs = new long[SIZE], sent = new long[SIZE];
    private int count, cursor;

    synchronized void reset() { count = cursor = 0; }

    synchronized void record(long touch, long start, long done) {
        if (count > 0 && done - sent[(cursor + SIZE - 1) % SIZE] > 500) reset();
        ages[cursor] = Math.max(0, done - touch);
        costs[cursor] = Math.max(0, done - start);
        sent[cursor] = done;
        cursor = (cursor + 1) % SIZE;
        count = Math.min(count + 1, SIZE);
    }

    String take() {
        final long[] age, cost;
        final long span;
        final int n;
        synchronized (this) {
            if (count == 0) return null;
            n = count;
            age = Arrays.copyOf(ages,n);
            cost = Arrays.copyOf(costs,n);
            span = sent[(cursor + SIZE - 1) % SIZE] - sent[(cursor + SIZE - n) % SIZE];
            reset();
        }
        Arrays.sort(age);
        Arrays.sort(cost);
        int p95 = (95*n-1)/100;
        String rate = span > 0 ? Math.round(1000.0*(n-1)/span) + " 份/秒" : "—";
        return "n=" + n + " age p50=" + age[n/2] + "ms p95=" + age[p95] + "ms"
                + " cost p50=" + cost[n/2] + "ms p95=" + cost[p95] + "ms · 节奏 " + rate;
    }
}

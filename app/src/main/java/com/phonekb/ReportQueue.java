package com.phonekb;

import java.util.ArrayDeque;
import static com.phonekb.HidConstants.*;

/** One connection. Caller serializes access. Only pure stick positions can be replaced. */
final class ReportQueue {
    static final class Packet {
        final int id;
        final byte[] data;
        final boolean remote;
        Packet(int id, byte[] data, boolean remote) {
            this.id = id;
            this.data = data;
            this.remote = remote;
        }
    }

    private final int[] changes = new int[REPORT_GAMEPAD + 1];
    private final boolean[] held = new boolean[REPORT_GAMEPAD + 1];
    private byte mouseMask;

    int revision(int id) { return changes[id]; }
    boolean held(int id) { return held[id]; }
    byte mouseMask() { return mouseMask; }

    void button(int id, byte[] data) {
        changes[id]++;
        held[id] = data[0] != 0 || (id != REPORT_MOUSE && data[1] != 0);
        if (id == REPORT_MOUSE) mouseMask = data[0];
    }

    // Do not let a delayed release from an earlier tap interrupt a later press.
    boolean current(int id, int revision) { return changes[id] == revision; }

    private final ArrayDeque<Packet> edges = new ArrayDeque<>();
    private Packet stick;
    private int hat = -1, buttons = -1;
    private long lastGamepad;

    boolean offer(int id, byte[] data, boolean remote) {
        Packet packet = new Packet(id, data, remote);
        if (id == REPORT_GAMEPAD && data.length >= 3) {
            int mask = (data[1] & 255) | ((data[2] & 255) << 8);
            if (buttons == mask && hat == data[0]) {
                stick = packet;
                return false;
            }
            buttons = mask;
            hat = data[0];
            stick = null;
        }
        boolean overflow = edges.size() >= 64;
        if (overflow) {
            // Evict an older state only if a later packet supersedes it on that channel.
            // A wheel flood must never discard the only pending keyboard release.
            int seen = 1 << id;
            Packet victim = null;
            for (java.util.Iterator<Packet> it = edges.descendingIterator(); it.hasNext();) {
                Packet queued = it.next();
                int channel = 1 << queued.id;
                if ((seen & channel) != 0) victim = queued;
                seen |= channel;
            }
            edges.removeFirstOccurrence(victim);
        }
        edges.addLast(packet);
        return overflow;
    }

    boolean hasEdges() { return !edges.isEmpty(); }
    boolean empty() { return !hasEdges() && stick == null; }
    long due(long gap) { return hasEdges() || stick == null ? 0 : lastGamepad + gap; }

    Packet poll(long now) {
        Packet packet = edges.pollFirst();
        if (packet == null) {
            packet = stick;
            stick = null;
        }
        if (packet != null && packet.id == REPORT_GAMEPAD) lastGamepad = now;
        return packet;
    }
}

package com.phonekb;

/** Shared drawing and hit geometry in dp. All rows are disjoint, including on resized docks. */
final class MediaLayout {
    interface Target { void set(int slot, float left, float top, float right, float bottom); }
    static final int PREV = 10, PLAY = 11, NEXT = 12, BACK = 13, FORWARD = 14, PAD = 15;

    static void arrange(float width, float height, boolean pc, boolean portrait, Target target) {
        if (width <= 0 || height <= 0) return;
        float mid = portrait ? width : width * .49f;
        float x = portrait ? 0 : mid;
        float rail = Math.max(0, Math.min(20, (width - x - 240) / 2));
        float inset = Math.max(0, Math.min(18, (mid - 144) / 2));
        float row = Math.min(96, Math.max(48, height * (portrait ? .145f : .30f)));
        row = Math.min(row, height / (portrait ? 6 : 3));
        float deck = height - row * 3;
        float seekBottom = portrait ? deck : height;
        float seekTop = seekBottom - Math.min(seekBottom / 2, Math.max(48, seekBottom * .29f));
        float top = portrait ? Math.min(48, seekTop / 2) : 0;
        if (portrait) target.set(PAD, width - 56, 0, width, top);
        float half = Math.max(0, Math.min((mid - 2 * inset - 96) / 2, (mid - 2 * inset) * .235f));
        // The wave above the buttons is decoration. It must never send a media key.
        float transportTop = Math.max(top, seekTop - Math.max(48, 2 * half + 16));
        target.set(PREV, inset, transportTop, mid / 2 - half, seekTop);
        target.set(PLAY, mid / 2 - half, transportTop, mid / 2 + half, seekTop);
        target.set(NEXT, mid / 2 + half, transportTop, mid - inset, seekTop);
        target.set(BACK, inset, seekTop, mid / 2, seekBottom);
        target.set(FORWARD, mid / 2, seekTop, mid - inset, seekBottom);
        float l = x + rail, r = width - rail;
        cells(target, l, r, deck, row, 1, 2, 0);
        if (pc) {
            cells(target, l, r, deck + row, row, 6, 7, 8);
            cells(target, l, r, deck + 2 * row, row, 3, 4, 5, 9);
        } else {
            cells(target, l, r, deck + row, row, 5, 6);
            cells(target, l, r, deck + 2 * row, row, 3, 4, 7, 8, 9);
        }
    }

    private static void cells(Target out, float l, float r, float y, float h, int... slots) {
        float step = (r - l) / slots.length;
        for (int i = 0; i < slots.length; i++)
            out.set(slots[i], l + step * i, y, l + step * (i + 1), y + h);
    }
}

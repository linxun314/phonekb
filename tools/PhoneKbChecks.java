package com.phonekb;

import java.util.ArrayList;
import java.util.List;

/** No device or test framework needed. Uses the production layout and version parser. */
public final class PhoneKbChecks {
    private record Box(int slot, float l, float t, float r, float b) {}

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void layout(int width, int height, boolean pc, boolean portrait) {
        List<Box> boxes = new ArrayList<>();
        MediaLayout.arrange(width, height, pc, portrait,
                (i,l,t,r,b) -> boxes.add(new Box(i,l,t,r,b)));
        String label = width + "x" + height + " pc=" + pc + " portrait=" + portrait;
        check(boxes.size() == (portrait ? 16 : 15), label);
        for (Box a : boxes) {
            if (portrait && width == 323 && height == 740 && a.slot != MediaLayout.PAD)
                check(a.t >= 100, "decoration must not be clickable " + a);
            check(a.slot >= 0 && a.slot < boxes.size(), "unknown slot " + a);
            check(a.l >= -.001 && a.t >= -.001 && a.r <= width+.001 && a.b <= height+.001,
                    "outside " + label + a);
            check(a.r-a.l >= 47.999 && a.b-a.t >= 47.999, "small " + label + a);
            for (Box b : boxes) if (a != b) {
                check(a.slot != b.slot, "duplicate " + a);
                check(a.r <= b.l+.001 || b.r <= a.l+.001 || a.b <= b.t+.001 || b.b <= a.t+.001,
                        "collision " + label + a + b);
            }
        }
    }

    private static void gamepad(float w, float h, float pad, float buttons) {
        XboxLayout g = new XboxLayout();
        g.arrange(w,h,pad,buttons);
        String msg = w + "x" + h + " pad=" + pad + " buttons=" + buttons;
        float upper = g.top + g.row, lower = upper + 6 + g.row;
        float arm = 1.5f * g.cell, diamond = g.face + g.reach;
        check(g.ly < g.dy && g.fy < g.ry, "thumb heights " + msg);
        check(g.lx > g.stick && g.lx + g.stick < g.dx - arm
                && g.dx + arm < g.rx - g.stick && g.rx + g.stick < g.fx - diamond
                && g.fx + diamond < w, "thumb lanes " + msg);
        check(g.reach * Math.sqrt(2) > 2*g.face, "diamond " + msg);
        check(g.ly - g.stick > upper && g.fy - diamond > upper
                && g.ry - g.stick > lower && g.dy - arm > lower, "top " + msg);
        check(g.ly + g.stick <= h && g.ry + g.stick <= h
                && g.dy + arm <= h && g.fy + diamond <= h, "bottom " + msg);
        check(w*.035f + 2*g.shoulder + 7 < w/2 - 42, "menu " + msg);
        if (w >= 568 && h >= 272) {
            check(Math.min(g.shoulder,g.menu) >= 48 && g.row >= 48 && 2*g.stick >= 48
                    && 2*g.face >= 48 && g.cell >= 48, "small target " + msg);
        }
    }

    public static void main(String[] args) {
        int gamepads = 0;
        for (int w : new int[]{480,568,640,720,800,872,926,1080,1280})
            for (int h : new int[]{220,240,272,280,320,360,393,420,480,540,720})
                if (w > h*1.2f)
                    for (float pad : new float[]{.6f,1f,1.4f,2f})
                        for (float buttons : new float[]{.6f,1f,1.4f,2f}) {
                            gamepad(w,h,pad,buttons);
                            gamepads++;
                        }
        System.out.println("Gamepad geometry passed: " + gamepads + " layouts");
        int count = 0;
        for (boolean pc : new boolean[] {false, true}) {
            for (int w : new int[] {240, 260, 294, 323, 360, 420, 540, 720})
                for (int h : new int[] {288, 312, 377, 422, 540, 652, 740, 866, 960}) {
                    layout(w, h, pc, true);
                    count++;
                }
            for (int w : new int[] {480, 568, 640, 728, 851, 900, 1280})
                for (int h : new int[] {180, 240, 265, 311, 340, 512}) {
                    layout(w, h, pc, false);
                    count++;
                }
        }
        System.out.println("Media geometry passed: " + count + " layouts");
        ReleaseVersion prev = null;
        for (String tag : new String[] {"v0.9.9","0.42.0","v0.50.0","v0.51.0-beta.2",
                "0.51.0-beta.10","v0.51.0","v1.0.0"}) {
            ReleaseVersion v = ReleaseVersion.parse(tag);
            check(v != null && (prev == null || v.compareTo(prev) > 0), tag);
            check(v.eligible(true,v.beta,false), "beta feed " + tag);
            check(v.eligible(false,v.beta,false) != v.beta, "stable feed " + tag);
            check(!v.eligible(true,v.beta,true) && !v.eligible(true,!v.beta,false), "draft " + tag);
            prev = v;
        }
        for (String tag : new String[] {"","v1","1.2","1.2.3-dev.1","1.0.0-beta.x","v1.2.3/other",null})
            check(ReleaseVersion.parse(tag) == null, "bad tag " + tag);
        System.out.println("Release ordering, channels and invalid tags passed");
    }
}

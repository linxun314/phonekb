package com.phonekb;

import static com.phonekb.HidConstants.*;

public final class InputChecks {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    public static void main(String[] args) {
        check(LinkPolicy.inProgress("A", "A"));
        check(!LinkPolicy.inProgress("B", "A"));
        check(!LinkPolicy.inProgress("A", null));
        check(LinkPolicy.alreadyConnected("A", "A", true));
        check(!LinkPolicy.alreadyConnected("A", "A", false));
        check(!LinkPolicy.accepts("B", "A"));
        check(LinkPolicy.accepts(null, "A"));
        check(!LinkPolicy.current(1, 2, "A", "A"));
        check(!LinkPolicy.current(2, 2, null, "A"));
        check(LinkPolicy.current(2, 2, "A", "A"));

        ReportQueue q = new ReportQueue();
        q.offer(REPORT_GAMEPAD,new byte[]{15,0,0,0},false);
        q.poll(100);
        for (int i=0; i<10000; i++)
            q.offer(REPORT_GAMEPAD,new byte[]{15,0,0,(byte)i},false);
        check(q.due(4)==104);
        q.offer(REPORT_KEYBOARD,new byte[]{0,4},false);
        q.offer(REPORT_KEYBOARD,new byte[2],false);
        check(q.due(4)==0 && q.poll(101).data[1]==4 && q.poll(102).data[1]==0);
        check(q.poll(104).data[3]==(byte)9999 && q.empty());
        q.offer(REPORT_GAMEPAD,new byte[]{15,0,0,7},false);
        q.offer(REPORT_GAMEPAD,new byte[]{15,1,0,8},false);
        q.offer(REPORT_GAMEPAD,new byte[]{15,0,0,0},false);
        check(q.poll(105).data[1]==1 && q.poll(105).data[1]==0 && q.empty());
        q.offer(REPORT_KEYBOARD,new byte[2],false);
        int drops=0;
        for (int i=0;i<200;i++) if (q.offer(REPORT_MOUSE,new byte[4],true)) drops++;
        check(drops==137 && q.poll(106).id==REPORT_KEYBOARD && q.poll(107).remote);
        ReportQueue next = new ReportQueue();
        check(next.empty() && !q.empty());
        next.offer(REPORT_GAMEPAD,new byte[]{15,0,0,0},false);
        check(next.hasEdges());
        System.out.println("Switch, reconnect, edge priority, stick coalescing, overflow and isolation passed");
    }
}

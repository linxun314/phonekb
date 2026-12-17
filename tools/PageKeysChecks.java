package com.phonekb;

public final class PageKeysChecks {
    private static void check(int result,int expected) {
        if (result!=expected) throw new AssertionError(result+" expected "+expected);
    }
    public static void main(String[] args) {
        for (int code : new int[]{24,25}) for(int interval:new int[]{250,500,750,1000}) {
            PageKeys k=new PageKeys();
            check(k.handle(false,code,true,0,0,true,interval),PageKeys.PASS);
            check(k.handle(true,code,true,1,1,true,interval),PageKeys.PASS);
            check(k.handle(true,code,true,0,100,true,interval),PageKeys.SEND);
            check(k.handle(true,code,true,1,99+interval,true,interval),PageKeys.CONSUME);
            check(k.handle(true,code,true,2,100+interval,true,interval),PageKeys.SEND);
            check(k.handle(true,code,true,3,100+2*interval,false,interval),PageKeys.CONSUME);
            check(k.handle(true,code,false,0,3000,true,interval),PageKeys.CONSUME);
            check(k.handle(true,code,true,1,3100,true,interval),PageKeys.PASS);
            check(k.handle(true,code,true,0,4000,true,interval),PageKeys.SEND);
            check(k.handle(false,code,true,1,5000,true,interval),PageKeys.PASS);
            check(k.handle(true,code,true,2,6000,true,interval),PageKeys.PASS);
        }
        for(int strength=0;strength<3;strength++) for(boolean up:new boolean[]{true,false}) {
            VideoScroll video=new VideoScroll();
            int expected=new int[]{12,20,32}[strength]*(up?1:-1);
            for(int interval:new int[]{250,500,750,1000}) {
                video.cancel();
                for(int i=0;i<4;i++) {
                    long time=(long)i*interval;
                    if (!video.begin(up,strength,time)) throw new AssertionError("repeat blocked");
                    int x=0, total=0, elapsed=0;
                    for (int n=0;n<4;n++) {
                        byte[] move=video.nextReport();
                        check(move[0],0); check(move[2],0); check(move[3],0);
                        x+=move[1];
                        if (n==1) check(x,20);
                        check(video.delayMs(),n==3?120:16);
                        elapsed+=video.delayMs();
                        if (video.begin(!up,strength,time+elapsed)) throw new AssertionError("overlap");
                    }
                    check(x,0);
                    check(elapsed,168);
                    while(video.pending()) {
                        byte[] packet=video.nextReport();
                        check(packet[0],0); check(packet[1],0); check(packet[2],0);
                        if (elapsed<interval && elapsed+video.delayMs()>interval && video.pending()
                                && video.begin(up,strength,time+interval))
                            throw new AssertionError("busy repeat accepted");
                        total+=packet[3];
                        elapsed+=video.delayMs();
                    }
                    check(total,expected);
                    if (elapsed>300 || video.begin(up,strength,time+150))
                        throw new AssertionError("overlap");
                    if (elapsed-VideoScroll.GAP_MS>interval) i++; // busy at next repeat
                }
            }
            video.cancel();
            video.begin(up,strength,0);
            video.nextReport();
            video.cancel();
            if (video.nextReport()!=null) throw new AssertionError("cancel");
        }
        VideoScroll idle=new VideoScroll();
        if (idle.heartbeat(false,0)!=null || idle.heartbeat(true,100)!=null
                || idle.heartbeat(true,5099)!=null) throw new AssertionError("early heartbeat");
        byte[] neutral=new byte[4];
        if (!java.util.Arrays.equals(neutral,idle.heartbeat(true,5100))
                || !java.util.Arrays.equals(neutral,idle.heartbeat(true,20100))
                || idle.heartbeat(true,20101)!=null) throw new AssertionError("idle cadence");
        idle.begin(true,1,25000);
        if (idle.heartbeat(true,25100)!=null) throw new AssertionError("during scroll");
        idle.cancel();
        if (idle.heartbeat(false,25200)!=null || idle.heartbeat(true,40000)!=null
                || !java.util.Arrays.equals(neutral,idle.heartbeat(true,45000)))
            throw new AssertionError("restart");
        System.out.println("Idle heartbeat: cadence, payload, suppression and reset passed");
        System.out.println("VideoScroll: strengths, directions, cooldown, repeat and cancel passed");
        System.out.println("PageKeys: both keys, four intervals, release and cancellation passed");
    }
}

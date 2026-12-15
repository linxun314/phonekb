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
                    byte[] right=video.nextReport();
                    check(right[1],1); check(right[3],0);
                    check(video.delayMs(),16);
                    byte[] left=video.nextReport();
                    check(left[1],-1); check(left[3],0);
                    check(video.delayMs(),40);
                    int total=0, elapsed=56;
                    while(video.pending()) {
                        byte[] packet=video.nextReport();
                        check(packet[0],0); check(packet[1],0); check(packet[2],0);
                        total+=packet[3];
                        elapsed+=video.delayMs();
                    }
                    check(total,expected);
                    if (elapsed>=interval || video.begin(up,strength,time+150))
                        throw new AssertionError("overlap");
                }
            }
            video.cancel();
            video.begin(up,strength,0);
            video.nextReport();
            video.cancel();
            if (video.nextReport()!=null) throw new AssertionError("cancel");
        }
        System.out.println("VideoScroll: strengths, directions, cooldown, repeat and cancel passed");
        System.out.println("PageKeys: both keys, four intervals, release and cancellation passed");
    }
}

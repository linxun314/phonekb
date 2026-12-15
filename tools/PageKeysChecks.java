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
        System.out.println("PageKeys: both keys, four intervals, release and cancellation passed");
    }
}

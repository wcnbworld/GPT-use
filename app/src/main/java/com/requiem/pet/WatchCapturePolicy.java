package com.requiem.pet;
/** One in-flight screenshot, bounded cadence, failure backoff and session invalidation. */
final class WatchCapturePolicy {
    static final String SCREENSHOT="screenshot",SHARING="sharing";
    static String mode(String value){if(!SCREENSHOT.equals(value)&&!SHARING.equals(value))throw new IllegalArgumentException("请选择截屏或屏幕共享模式");return value;}
    static int seconds(int value){if(value<2||value>300)throw new IllegalArgumentException("截屏间隔需要2–300秒");return value;}
    private int epoch;
    private boolean pending;
    private long nextAt,lastAt=-1;
    int begin(long now,int seconds,boolean allowed){
        if(!allowed||pending||now<nextAt)return -1;
        pending=true;nextAt=now+seconds(seconds)*1000L;return ++epoch;
    }
    boolean complete(int ticket,long now,boolean success){
        if(ticket!=epoch||!pending)return false;
        pending=false;
        if(success)lastAt=now;else{lastAt=-1;nextAt=Math.max(nextAt,now+10000);}
        return true;
    }
    boolean fresh(long now){return lastAt>=0&&now>=lastAt&&now-lastAt<=6500;}
    boolean fresh(long now,int seconds){return lastAt>=0&&now>=lastAt&&now-lastAt<=seconds(seconds)*1000L+6500;}
    void reschedule(){nextAt=0;}
    void reset(){epoch++;pending=false;nextAt=0;lastAt=-1;}
}

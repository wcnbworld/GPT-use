package com.requiem.pet;

/** On-demand camera sessions never queue overlapping model requests. */
final class OutsidePolicy {
    static final int DEFAULT_SECONDS=8;
    static int requireSeconds(int seconds){
        if(seconds<1||seconds>300)throw new IllegalArgumentException("读取间隔需要 1–300 秒的整数");
        return seconds;
    }
    static boolean due(boolean visible,boolean paused,boolean waiting,boolean busy,long now,long last){
        return due(visible,paused,waiting,busy,now,last,DEFAULT_SECONDS);
    }
    static boolean due(boolean visible,boolean paused,boolean waiting,boolean busy,long now,long last,int seconds){
        long interval=1000L*requireSeconds(seconds);
        return visible&&!paused&&!waiting&&!busy&&(last<0||now-last>=interval);
    }
    static long afterReply(long lastRequestAt,long replyAt,boolean manual){return manual?replyAt:lastRequestAt;}
    static boolean preparedAllowed(boolean visible,boolean paused,boolean frozen){return visible&&paused==frozen;}
    static boolean watchProfile(boolean ready,boolean vision){return ready&&vision;}
    static int jpegRotation(int sensor,int displayDegrees,boolean front){
        return (sensor+(front?displayDegrees:-displayDegrees)+360)%360;
    }
}

package com.requiem.pet;

/** Keep the earliest pending frame. Input bursts must never postpone rendering. */
final class WallpaperFrameSchedule {
    private long dueAt=Long.MAX_VALUE;
    boolean request(long now,long delay) {
        long candidate=now+Math.max(0,delay);
        if(candidate>=dueAt)return false;
        dueAt=candidate;return true;
    }
    void consumed(){dueAt=Long.MAX_VALUE;}
    void stop(){dueAt=Long.MAX_VALUE;}
    long dueAt(){return dueAt;}
}

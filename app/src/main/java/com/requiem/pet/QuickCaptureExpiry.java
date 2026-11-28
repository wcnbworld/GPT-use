package com.requiem.pet;
/** A one-shot projection may end after capture; never stop a newer service or together-watch. */
final class QuickCaptureExpiry {
    static final long DELAY_MS=3000;
    private long owner=-1,deadline;
    void arm(long id,long now){owner=id;deadline=now+DELAY_MS;}
    void cancel(){owner=-1;deadline=0;}
    boolean stop(long id,long now,boolean together){if(owner<0)return false;if(id!=owner||together){cancel();return false;}if(now<deadline)return false;cancel();return true;}
    boolean armed(){return owner>=0;}
}

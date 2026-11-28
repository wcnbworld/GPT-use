package com.requiem.pet;
/** Reject stale audio, duplicate detections and triggers while a voice panel is opening. */
final class WakePolicy {
    private boolean allowed;
    private int epoch;
    private long quietUntil,launchUntil;
    int update(boolean conditions,long now){boolean next=conditions&&now>=quietUntil&&now>=launchUntil;if(next!=allowed){allowed=next;epoch++;}return allowed?epoch:-1;}
    boolean hit(int ticket,long now){if(!allowed||ticket!=epoch||now<quietUntil||now<launchUntil)return false;allowed=false;epoch++;quietUntil=now+8000;launchUntil=now+5000;return true;}
    void stop(){allowed=false;epoch++;quietUntil=0;launchUntil=0;}
}

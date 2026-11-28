package com.requiem.pet;
/** Distance hysteresis, independent fresh fixes, cooldown and return-to-base rearming. */
final class DeparturePolicy {
    static final long COOLDOWN_MILLIS=3*60*60*1000L;
    private final double radius;private long lastSent,lastFix=-1,firstOutside=-1;private int outside;private boolean armed;
    DeparturePolicy(double radius,long lastSent){this.radius=radius;this.lastSent=lastSent;}
    boolean armed(){return armed;}
    boolean confirming(){return firstOutside>=0;}
    long cooldownRemaining(long wall){return lastSent<=0?0:wall<lastSent?COOLDOWN_MILLIS:Math.max(0,COOLDOWN_MILLIS-(wall-lastSent));}
    void delivered(long wall){lastSent=wall;}
    boolean observe(double distance,double accuracy,long elapsed,long wall){
        if(!Double.isFinite(distance)||!Double.isFinite(accuracy)||distance<0||accuracy<0||accuracy>Math.min(100,radius/2)||elapsed<=lastFix)return false;
        lastFix=elapsed;
        if(distance+accuracy<=radius){armed=true;outside=0;firstOutside=-1;return false;}
        if(distance-accuracy<=radius){outside=0;firstOutside=-1;return false;}
        if(!armed)return false;
        if(firstOutside<0||elapsed-firstOutside>10*60*1000L){firstOutside=elapsed;outside=1;return false;}
        outside++;
        if(outside<2||elapsed-firstOutside<60000)return false;
        armed=false;outside=0;firstOutside=-1;
        if(lastSent>0&&(wall<lastSent||wall-lastSent<COOLDOWN_MILLIS))return false;
        return true;
    }
}

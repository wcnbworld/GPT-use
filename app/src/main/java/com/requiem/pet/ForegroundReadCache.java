package com.requiem.pet;

/** Short-lived main-thread observations; actual screenshot reads still query on their worker. */
final class ForegroundReadCache {
    private long generation,identityVersion,at=-1;
    private ForegroundContext.Info value;
    static long passiveDelay(long now,long lastStarted){
        return lastStarted<0||now<lastStarted?0:Math.max(0,500-(now-lastStarted));
    }
    synchronized long epoch(){return generation;}
    synchronized void invalidate(){generation++;identityVersion++;value=null;at=-1;}
    synchronized long identityVersion(){return identityVersion;}
    synchronized long identityVersionIfMatches(ForegroundContext.Info expected){return value!=null&&value.key().equals(expected.key())?identityVersion:-1;}
    synchronized boolean publish(long ticket,ForegroundContext.Info result,long now){
        if(ticket!=generation||now<0)return false;
        if(value==null||!value.key().equals(result.key()))identityVersion++;
        value=result;at=now;return true;
    }
    synchronized ForegroundContext.Info current(long now){
        return value!=null&&now>=at&&now-at<=750?value:null;
    }
}

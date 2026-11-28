package com.requiem.pet;
/** Accessibility events still wake detection; this is only the fallback timer. */
final class AutoCheckCadence {
    static long interval(boolean screenOn,boolean running,int leaveSeconds){
        if(!screenOn)return 30000;
        return running?Math.min(2000,AutoWatchPolicy.seconds(leaveSeconds)*1000L):5000;
    }
}

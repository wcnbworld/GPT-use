package com.requiem.pet;

/** Rate limits proactive requests independently of manual conversations. */
public final class ProactivePolicy {
    private long lastAttempt;
    private boolean timed;
    public void timed(boolean active,long now){if(timed!=active){timed=active;lastAttempt=now;}}
    public boolean eligible(long now, int localHour, int intervalSeconds, boolean enabled, boolean ready,
                            boolean busy, boolean screenOn, boolean quiet, boolean focused, boolean sleeping) {
        if (!enabled || !ready || busy || !screenOn || quiet || focused || sleeping || localHour < 8 || localHour >= 23) return false;
        if (lastAttempt == 0) { lastAttempt = now; return false; }
        if (now < lastAttempt) { lastAttempt = now; return false; }
        return now - lastAttempt >= IntervalValue.requireSeconds(intervalSeconds) * 1000L;
    }
    public void attempted(long now) { lastAttempt = now; }
    public long nextAt(long now, int seconds) { return (lastAttempt == 0 || now < lastAttempt ? now : lastAttempt) + IntervalValue.requireSeconds(seconds) * 1000L; }
    public void userActive(long now) { if(!timed)lastAttempt = now; }
}

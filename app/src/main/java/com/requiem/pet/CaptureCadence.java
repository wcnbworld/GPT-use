package com.requiem.pet;

/** Process fewer bitmaps on a stable screen; manual captures bypass this background cadence. */
public final class CaptureCadence {
    private long lastAt = -1;
    private int stable;
    private boolean together;
    private boolean purchase;
    public void purchase(boolean value){if(purchase!=value){purchase=value;reset();}}
    public void together(boolean value){if(together!=value){together=value;reset();}}
    public long intervalMs() { return together ? (purchase?(stable>=3?1000:750):(stable>=3?2000:1000)) : stable >= 3 ? 30000 : stable >= 1 ? 15000 : 8000; }
    public boolean due(long now) { return lastAt < 0 || now < lastAt || now - lastAt >= intervalMs(); }
    public long delayMs(long now) { return due(now) ? 0 : intervalMs() - (now - lastAt); }
    public void processed(long now, boolean changed) { lastAt = now; stable = changed ? 0 : Math.min(6, stable + 1); }
    public void reset() { lastAt = -1; stable = 0; }
}

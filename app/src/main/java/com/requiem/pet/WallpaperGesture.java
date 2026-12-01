package com.requiem.pet;

/** A page swipe must never become a head pat. Coordinates are in surface pixels. */
final class WallpaperGesture {
    static String finish(boolean startedOnHead, boolean endedOnHead, float dx, float dy,
            float slop, long heldMs, boolean canceled) {
        if (canceled || !startedOnHead || !endedOnHead || dx*dx+dy*dy > slop*slop || heldMs < 0) return "";
        if (heldMs <= 600) return "click1";
        return heldMs >= 1000 ? "hold" : "";
    }
}

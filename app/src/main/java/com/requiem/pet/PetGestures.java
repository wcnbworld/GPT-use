package com.requiem.pet;

/** Gesture arbitration with cancellable timers: one gesture produces one action. */
final class PetGestures {
    interface Scheduler {
        void postDelayed(Runnable task, long delay);
        void remove(Runnable task);
    }
    interface Listener {
        default void onTapCount(int count) { if(count==1)onTap();else if(count==2)onDoubleTap();else if(count==4)onQuadTap(); }
        default void onHoldDuration(long duration) { onLongPress(); }
        default void onTapPreview() {}
        default void onCancel() {}
        void onTap();
        void onDoubleTap();
        void onQuadTap();
        void onLongPress();
        void onDrag(float dx, float dy);
        void onDragEnd();
        void onDragCancel();
    }
    private final Scheduler scheduler;
    private final Listener listener;
    private final float slopSquared, doubleSlopSquared;
    private final long doubleTimeout, longTimeout;
    private boolean pressed, dragging, held, tapPending;
    private float downX, downY, tapX, tapY;
    private long tapAt,downAt;
    private int taps, maximumTaps=4, holdIndex;
    private long[] holds;
    private final Runnable confirmTap = this::finishTap;
    private final Runnable confirmHold = this::finishHold;

    PetGestures(int slop, int doubleSlop, long doubleTimeout, long longTimeout,
                Scheduler scheduler, Listener listener) {
        this.slopSquared = (float) slop * slop; this.doubleSlopSquared = (float) doubleSlop * doubleSlop;
        this.doubleTimeout = doubleTimeout; this.longTimeout = longTimeout;
        this.scheduler = scheduler; this.listener = listener; this.holds=new long[]{longTimeout};
    }
    void configure(int maximum,long[] durations) {
        if(active())return;
        maximumTaps=Math.max(4,Math.min(8,maximum)); holds=durations.length==0?new long[]{longTimeout}:durations.clone();
    }
    boolean continuesTap(float x,float y,long time){
        return tapPending&&time>=tapAt&&time-tapAt<=doubleTimeout
            &&distance(x-tapX,y-tapY)<=doubleSlopSquared;
    }
    void down(float x, float y, long time) {
        if (pressed) cancel();
        boolean continues=continuesTap(x,y,time);
        if (continues) { scheduler.remove(confirmTap); tapPending = false; }
        else finishTap();
        pressed = true; dragging = false; held = false; downX = x; downY = y;downAt=time;
        holdIndex=0; scheduler.postDelayed(confirmHold, holds[0]);
    }
    void move(float x, float y) { move(x,y,true); }
    void moveHistorical(float x,float y) { move(x,y,false); }
    private void move(float x,float y,boolean notify) {
        if (!pressed || held) return;
        float dx = x - downX, dy = y - downY;
        if (!dragging && distance(dx, dy) > slopSquared) {
            dragging = true; taps = 0; tapPending=false;scheduler.remove(confirmTap);scheduler.remove(confirmHold);
        }
        if (dragging&&notify) listener.onDrag(dx, dy);
    }
    void up(float x, float y, long time) {
        if (!pressed) return;
        // Some devices coalesce MOVE events: still classify a distant release as a drag.
        move(x, y);
        long duration=Math.max(0,time-downAt);
        // Event timestamps are authoritative even if the main-thread hold timer was delayed.
        if(!dragging&&!held&&duration>=holds[0])finishHold();
        scheduler.remove(confirmHold); pressed = false;
        if (dragging) listener.onDragEnd();
        else if (!held&&duration<=Math.min(450,holds[0]-1)) {
            taps++;
            if(taps==1)listener.onTapPreview();
            if (taps == maximumTaps) { int count=taps; taps = 0; listener.onTapCount(count); }
            else {
                tapPending = true; tapX = x; tapY = y; tapAt = time;
                scheduler.postDelayed(confirmTap, doubleTimeout);
            }
        }
        else if(!held){taps=0;tapPending=false;scheduler.remove(confirmTap);}
        dragging = false; held = false;
    }
    void cancel() {
        scheduler.remove(confirmTap); scheduler.remove(confirmHold);
        if (dragging) listener.onDragCancel();
        pressed = false; dragging = false; held = false; tapPending = false; taps = 0;
        listener.onCancel();
    }
    boolean active() { return pressed || tapPending; }
    private void finishTap() {
        if (!tapPending) return;
        scheduler.remove(confirmTap); tapPending = false;
        int count = taps; taps = 0;
        listener.onTapCount(count);
        // Dispatch the final count once; triple/quad taps never leak a single or double tap.
    }
    private void finishHold() {
        if (!pressed || dragging) return;
        held = true; taps = 0;tapPending=false;scheduler.remove(confirmTap);
        long duration=holds[holdIndex];listener.onHoldDuration(duration);
        holdIndex++;if(holdIndex<holds.length && pressed)scheduler.postDelayed(confirmHold,holds[holdIndex]-duration);
    }
    private static float distance(float dx, float dy) { return dx * dx + dy * dy; }
}

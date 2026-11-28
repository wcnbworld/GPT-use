package com.requiem.pet;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class PetGesturesTest {
    private final Clock clock = new Clock();
    private final Actions actions = new Actions();
    private final PetGestures gestures = new PetGestures(8, 60, 300, 500, clock, actions);

    @Test public void singleTapWaitsForDoubleTapWindowAndRunsOnce() {
        down(100, 100); clock.advance(50); up(100, 100);
        assertEquals(0, actions.taps); assertTrue(gestures.active());
        clock.advance(349); assertEquals(0, actions.taps);
        clock.advance(350); assertEquals(1, actions.taps); assertFalse(gestures.active());
        clock.advance(2000); assertEquals(1, actions.taps); assertEquals(0, actions.holds);
    }
    @Test public void onlyNearbyOnTimeTouchesMayContinueADockTapSequence(){
        assertFalse(gestures.continuesTap(5,100,0));
        down(5,100);clock.advance(40);up(5,100);
        assertTrue(gestures.continuesTap(6,102,180));
        assertFalse(gestures.continuesTap(90,100,180));
        assertFalse(gestures.continuesTap(6,102,341));
        gestures.cancel();
        assertFalse(gestures.continuesTap(6,102,180));
    }

    @Test public void doubleTapDoesNotAlsoInteractOrLongPress() {
        down(100, 100); clock.advance(40); up(100, 100);
        clock.advance(140); down(104, 103); clock.advance(180); up(104, 103);
        assertEquals(0, actions.doubles); assertEquals(0, actions.taps);
        clock.advance(2000); assertEquals(1, actions.doubles); assertEquals(0, actions.taps); assertEquals(0, actions.holds);
    }
    @Test public void longPressDoesNotTapOnReleaseOrDragAfterOpeningSoftware() {
        down(100, 100); clock.advance(500); assertEquals(1, actions.holds);
        gestures.move(150, 160); up(150, 160); clock.advance(2000);
        assertEquals(1, actions.holds); assertEquals(0, actions.taps); assertEquals(0, actions.doubles);
        assertEquals(0, actions.drags); assertEquals(0, actions.ends);
    }
    @Test public void draggingCancelsClickAndLongPressEvenWhenReturningToOrigin() {
        down(100, 100); clock.advance(100); gestures.move(140, 120);
        assertEquals(40, actions.dx, .01); assertEquals(20, actions.dy, .01);
        clock.advance(600); up(100, 100); clock.advance(2000);
        assertEquals(1, actions.ends); assertEquals(0, actions.taps); assertEquals(0, actions.holds);
    }
    @Test public void distantReleaseIsDraggedEvenWithoutMoveEvent() {
        down(100, 100); clock.advance(80); up(150, 100); clock.advance(1000);
        assertEquals(1, actions.drags); assertEquals(1, actions.ends); assertEquals(0, actions.taps);
    }
    @Test public void cancelRemovesPendingClicksAndHolds() {
        down(100, 100); gestures.cancel(); clock.advance(1000); assertEquals(0, actions.holds);
        down(100, 100); up(100, 100); gestures.cancel(); clock.advance(2000);
        assertEquals(0, actions.taps); assertFalse(gestures.active());
    }
    @Test public void cancelDuringDragDoesNotSnapOrTap() {
        down(100, 100); gestures.move(130, 100); gestures.cancel(); up(130, 100);
        clock.advance(1000);
        assertEquals(1, actions.cancels); assertEquals(0, actions.ends); assertEquals(0, actions.taps);
    }
    @Test public void distantTapsRemainTwoInteractions() {
        down(100, 100); clock.advance(40); up(100, 100);
        clock.advance(140); down(300, 100); assertEquals(1, actions.taps);
        clock.advance(180); up(300, 100); clock.advance(1000);
        assertEquals(2, actions.taps); assertEquals(0, actions.doubles);
    }
    @Test public void secondTapDraggedIsNotAConversationShortcut() {
        down(100, 100); clock.advance(40); up(100, 100);
        clock.advance(140); down(100, 100); gestures.move(140, 100); up(140, 100); clock.advance(1000);
        assertEquals(1, actions.ends); assertEquals(0, actions.doubles); assertEquals(0, actions.taps);
    }
    @Test public void secondTapHeldBecomesOnlyLongPress() {
        down(100, 100); clock.advance(40); up(100, 100);
        clock.advance(140); down(100, 100); clock.advance(640); up(100, 100); clock.advance(1000);
        assertEquals(1, actions.holds); assertEquals(0, actions.doubles); assertEquals(0, actions.taps);
    }
    @Test public void tripleTapDoesNotOpenChatOrSwitch() {
        tapSequence(3); clock.advance(2000);
        assertEquals(0, actions.doubles); assertEquals(0, actions.taps); assertEquals(0, actions.quads);
        assertEquals(java.util.Arrays.asList(3),actions.counts);
    }
    @Test public void fourTapsDispatchOnceWithoutChatInteractionOrHold() {
        tapSequence(4);
        assertEquals(1, actions.quads); assertFalse(gestures.active());
        clock.advance(2000);
        assertEquals(0, actions.doubles); assertEquals(0, actions.taps); assertEquals(0, actions.holds); assertEquals(1, actions.quads);
    }
    @Test public void eightTapsDispatchTwoQuadGestures() {
        tapSequence(8); clock.advance(2000); assertEquals(2, actions.quads); assertEquals(0, actions.doubles);
    }
    @Test public void interruptedQuadDoesNotSurviveCancelOrDrag() {
        tapSequence(3); gestures.cancel(); clock.advance(1000); tapSequence(1); clock.advance(2000);
        assertEquals(0, actions.quads); assertEquals(1, actions.taps);
    }
    @Test public void slowFourClicksRemainSingles() {
        for (int i=0; i<4; i++) { tapSequence(1); clock.advance(clock.now + 400); }
        assertEquals(4, actions.taps); assertEquals(0, actions.quads);
    }
    @Test public void fourthTouchHeldOpensOnlySoftware() {
        tapSequence(3); clock.advance(clock.now + 70); down(100,100);
        clock.advance(clock.now + 500); up(100,100); clock.advance(2000);
        assertEquals(1, actions.holds); assertEquals(0, actions.quads); assertEquals(0, actions.doubles);
    }
    @Test public void fourthTouchDraggedMovesWithoutSwitchOrConversation() {
        tapSequence(3); clock.advance(clock.now + 70); down(100,100);
        gestures.move(140,100); up(140,100); clock.advance(2000);
        assertEquals(1, actions.ends); assertEquals(0, actions.quads); assertEquals(0, actions.doubles);
    }
    @Test public void customSixTapBindingDoesNotPrematurelySwitchAtFour() {
        gestures.configure(6,new long[]{});tapSequence(6);clock.advance(2000);
        assertEquals(java.util.Arrays.asList(6),actions.counts);assertEquals(0,actions.quads);assertEquals(0,actions.doubles);
    }
    @Test public void holdOneSecondSuppressesDefaultHalfSecondLongPressAndClick() {
        gestures.configure(4,new long[]{1000});down(100,100);clock.advance(999);assertEquals(0,actions.holds);
        clock.advance(1000);assertEquals(java.util.Arrays.asList(1000L),actions.durations);up(100,100);clock.advance(2000);assertEquals(0,actions.taps);
    }
    @Test public void multipleHoldThresholdsFireOnceEachAndReleaseCancelsLaterOnes() {
        gestures.configure(4,new long[]{1000,2000,3000});down(100,100);clock.advance(2200);up(100,100);clock.advance(5000);
        assertEquals(java.util.Arrays.asList(1000L,2000L),actions.durations);assertEquals(0,actions.taps);
    }
    @Test public void holdThresholdsAreCancelledByDrag() {
        gestures.configure(4,new long[]{1000,2000});down(100,100);clock.advance(300);gestures.move(140,100);clock.advance(2500);up(140,100);
        assertTrue(actions.durations.isEmpty());assertEquals(1,actions.ends);
    }
    @Test public void shortArbitrationAcknowledgesImmediatelyAndCommitsAt200Milliseconds(){
        PetGestures fast=new PetGestures(8,60,200,500,clock,actions);
        fast.down(100,100,0);clock.advance(50);fast.up(100,100,50);
        assertEquals(1,actions.previews);assertEquals(0,actions.taps);
        clock.advance(249);assertEquals(0,actions.taps);clock.advance(250);assertEquals(1,actions.taps);
        clock.advance(1000);assertEquals(1,actions.taps);
    }
    @Test public void immediateVisualFeedbackDoesNotCommitAnInteractionForQuadTap(){
        PetGestures fast=new PetGestures(8,60,200,500,clock,actions);
        for(int i=0;i<4;i++){fast.down(100,100,clock.now);clock.advance(clock.now+30);fast.up(100,100,clock.now);if(i<3)clock.advance(clock.now+70);}
        assertEquals(1,actions.previews);assertEquals(1,actions.quads);assertEquals(0,actions.taps);assertEquals(0,actions.doubles);
    }
    @Test public void intermediatePressIsNeitherTapNorHold(){
        down(100,100);clock.advance(475);up(100,100);clock.advance(2000);
        assertEquals(0,actions.taps);assertEquals(0,actions.holds);assertEquals(0,actions.ends);
    }
    @Test public void customLongHoldDoesNotTurnAnIncompleteHoldIntoTouch(){
        gestures.configure(4,new long[]{1000});down(100,100);clock.advance(800);up(100,100);clock.advance(2000);
        assertEquals(0,actions.taps);assertEquals(0,actions.holds);
    }
    @Test public void normalFourHundredMillisecondClickIsNotSilentlyDropped(){
        down(100,100);clock.advance(400);up(100,100);clock.advance(2000);
        assertEquals(1,actions.taps);assertEquals(0,actions.holds);assertEquals(0,actions.drags);
    }
    @Test public void shortConfiguredHoldStillWinsOverExpandedTapWindow(){
        gestures.configure(4,new long[]{300});down(100,100);clock.advance(350);up(100,100);clock.advance(2000);
        assertEquals(0,actions.taps);assertEquals(1,actions.holds);
    }
    @Test public void exactShortTapBoundaryStillCommitsOnce(){
        down(100,100);clock.advance(450);up(100,100);clock.advance(2000);assertEquals(1,actions.taps);
    }
    @Test public void slightFingerJitterDoesNotBecomeDrag(){
        down(100,100);clock.advance(100);gestures.move(105,103);up(105,103);clock.advance(2000);
        assertEquals(1,actions.taps);assertEquals(0,actions.drags);assertEquals(0,actions.holds);
    }
    @Test public void delayedHoldTimerUsesReleaseTimestampNotAClick(){
        down(100,100);gestures.up(100,100,650);clock.advance(2000);
        assertEquals(1,actions.holds);assertEquals(0,actions.taps);assertEquals(0,actions.drags);
    }
    @Test public void distantReleaseWinsOverDelayedHoldTimer(){
        down(100,100);gestures.up(150,100,650);clock.advance(2000);
        assertEquals(1,actions.ends);assertEquals(0,actions.taps);assertEquals(0,actions.holds);
    }
    @Test public void intermediateSecondPressCancelsPendingMultiTap(){
        tapSequence(1);down(100,100);clock.advance(clock.now+475);up(100,100);clock.advance(2000);
        assertEquals(0,actions.taps);assertEquals(0,actions.doubles);assertEquals(0,actions.holds);
    }
    private void tapSequence(int count) {
        for (int i=0; i<count; i++) {
            down(100,100); clock.advance(clock.now + 30); up(100,100);
            if (i < count-1) clock.advance(clock.now + 70);
        }
    }

    private void down(float x, float y) { gestures.down(x, y, clock.now); }
    private void up(float x, float y) { gestures.up(x, y, clock.now); }

    private static final class Actions implements PetGestures.Listener {
        int taps, doubles, quads, holds, drags, ends, cancels, previews;
        float dx, dy;
        final List<Integer> counts=new ArrayList<>();final List<Long> durations=new ArrayList<>();
        public void onTapCount(int count){counts.add(count);PetGestures.Listener.super.onTapCount(count);}
        public void onHoldDuration(long duration){durations.add(duration);PetGestures.Listener.super.onHoldDuration(duration);}
        public void onTapPreview(){previews++;}
        public void onTap() { taps++; }
        public void onQuadTap() { quads++; }
        public void onDoubleTap() { doubles++; }
        public void onLongPress() { holds++; }
        public void onDrag(float dx, float dy) { drags++; this.dx = dx; this.dy = dy; }
        public void onDragEnd() { ends++; }
        public void onDragCancel() { cancels++; }
    }
    private static final class Clock implements PetGestures.Scheduler {
        long now;
        private static final class Task {
            final Runnable work; final long due;
            Task(Runnable work, long due) { this.work = work; this.due = due; }
        }
        private final List<Task> tasks = new ArrayList<>();
        public void postDelayed(Runnable work, long delay) { tasks.add(new Task(work, now + delay)); }
        public void remove(Runnable work) { tasks.removeIf(task -> task.work == work); }
        void advance(long target) {
            assertTrue(target >= now);
            while (true) {
                Task next = null;
                for (Task task : tasks) if (task.due <= target && (next == null || task.due < next.due)) next = task;
                if (next == null) break;
                tasks.remove(next); now = next.due; next.work.run();
            }
            now = target;
        }
    }
}

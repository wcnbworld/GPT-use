package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class ActionPlaybackTest {
    @Test public void clickBoundActionsLoadWholeClipRegardlessOfActionName(){
        for(int taps=1;taps<=8;taps++)assertTrue(ActionPlayback.requiresComplete("click"+taps));
        assertTrue(ActionPlayback.requiresComplete("hold"));
        assertTrue(ActionPlayback.requiresComplete("walk_left"));assertTrue(ActionPlayback.requiresComplete("walk_right"));
        for(String trigger:new String[]{"idle","manual","drag","focus"})assertFalse(ActionPlayback.requiresComplete(trigger));
        assertFalse(ActionPlayback.requiresComplete(null));
    }
    @Test public void eightyFourFramesAtTwentyFourFpsNeedThreePointFiveSeconds(){
        assertEquals(3500,ActionPlayback.duration(100,24,84));
        assertEquals(4500,ActionPlayback.duration(4500,24,84));
        assertEquals(83,ActionPlayback.index(3459,0,24,84,false,false));
        assertTrue(ActionPlayback.requiresComplete("click1"));
    }
    @Test public void longClipCannotExpireBeforeItsTouchFramesAreReached(){
        assertEquals(64000,ActionPlayback.duration(4500,8,512));assertEquals(4500,ActionPlayback.duration(4500,8,12));assertEquals(512000,ActionPlayback.duration(100,1,512));
    }
    @Test public void partialFramesHoldLastPoseInsteadOfLoopingTheIdleBeginning(){
        assertEquals(0,ActionPlayback.index(100,100,8,8,true,false));assertEquals(7,ActionPlayback.index(1100,100,8,8,true,false));assertEquals(7,ActionPlayback.index(4000,100,8,8,true,false));
    }
    @Test public void fullClipResumesAtLastShownFrameAndCannotSkipTheTouchMovement(){
        long start=ActionPlayback.resumeStart(4000,100,8,8);
        assertEquals(7,ActionPlayback.index(4000,start,8,512,false,false));assertEquals(8,ActionPlayback.index(4125,start,8,512,false,false));
        long delay=start-100;assertEquals(64_100+delay,start+64_000);
    }
    @Test public void fastDecodePreservesAlreadyVisibleProgress(){
        long start=ActionPlayback.resumeStart(400,100,8,8);assertEquals(100,start);assertEquals(2,ActionPlayback.index(400,start,8,512,false,false));
    }
    @Test public void reducedMotionAndSingleFrameRemainStable(){assertEquals(0,ActionPlayback.index(4000,100,8,512,false,true));assertEquals(0,ActionPlayback.index(4000,100,8,1,false,false));assertEquals(0,ActionPlayback.index(4000,100,8,0,false,false));}
    @Test public void transparentInitialPrefixIsNotMistakenForMissingTouchArt(){
        assertTrue(ActionPlayback.needsFullProbe(true,0,32));
        assertFalse(ActionPlayback.needsFullProbe(true,1,32));
        assertFalse(ActionPlayback.needsFullProbe(true,0,8));
        assertFalse(ActionPlayback.needsFullProbe(false,0,32));
    }
    @Test public void gestureBoundSleepArtHasAnEndInsteadOfSleepingForever(){
        assertEquals(5500,ActionPlayback.deadline("sleep","click1",1000,4500));
        assertEquals(5500,ActionPlayback.deadline("sleep","hold",1000,4500));
        assertEquals(0,ActionPlayback.deadline("sleep","sleep",1000,4500));
        assertEquals(0,ActionPlayback.deadline("sleep","manual",1000,4500));
    }
    @Test public void closingInteractionBubbleEndsOnlyItsOwnSingleTap(){
        assertTrue(ActionPlayback.closesTap(7,7,"click1"));
        assertFalse(ActionPlayback.closesTap(-1,7,"click1"));
        assertFalse(ActionPlayback.closesTap(7,8,"click1"));
        for(String t:new String[]{"hold","click2","sleep","walk_left","idle"})assertFalse(ActionPlayback.closesTap(7,7,t));
    }
    @Test public void headPatPlaysExactlyOneCycleInsteadOfLoopingForConfiguredDwell(){
        assertEquals(3500,ActionPlayback.actionDuration("touch","摸头",4500,24,84));
        assertEquals(3500,ActionPlayback.actionDuration("custom_1234567890123456","摸头动作",100,24,84));
        assertEquals(10500,ActionPlayback.actionDuration("touch","摸头",120000,8,84));
        assertEquals(4500,ActionPlayback.actionDuration("touch","摸头",4500,24,1));
        assertEquals(4500,ActionPlayback.actionDuration("touch","摸头",4500,24,0));
    }
    @Test public void closingSpeechStopsButClosingHeadPatDoesNotInterruptIt(){
        assertTrue(ActionPlayback.closesTapImmediately(7,7,"click1","custom_1234567890123456","说话"));
        assertTrue(ActionPlayback.closesTapImmediately(7,7,"click1","touch","说话"));
        assertFalse(ActionPlayback.closesTapImmediately(7,7,"click1","touch","摸头"));
        assertFalse(ActionPlayback.closesTapImmediately(7,7,"click1","custom_1234567890123456","摸头"));
        assertFalse(ActionPlayback.closesTapImmediately(7,8,"click1","happy","说话"));
        assertFalse(ActionPlayback.closesTapImmediately(-1,7,"click1","happy","说话"));
    }
}

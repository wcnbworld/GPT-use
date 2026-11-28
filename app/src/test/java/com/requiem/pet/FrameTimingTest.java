package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;
public class FrameTimingTest {
 int[] d={40,150,70};
 @Test public void originalVariableDelaysDetermineFrame(){assertEquals(0,FrameTiming.index(39,0,d,3,false,false));assertEquals(1,FrameTiming.index(40,0,d,3,false,false));assertEquals(2,FrameTiming.index(190,0,d,3,false,false));assertEquals(0,FrameTiming.index(260,0,d,3,false,false));}
 @Test public void stagedLoadHoldsLastAvailableFrame(){assertEquals(1,FrameTiming.index(1000,0,d,2,true,false));}
 @Test public void reducedMotionShowsFirstFrame(){assertEquals(0,FrameTiming.index(1000,0,d,3,false,true));}
 @Test public void nextRefreshTracksRemainingDelay(){assertEquals(140,FrameTiming.delay(50,0,d,3,false));}
 @Test public void resumeDoesNotSkipUnloadedFrames(){assertEquals(960,FrameTiming.resume(1000,0,d,2));}
 @Test public void durationUsesActualIntervals(){assertEquals(260,FrameTiming.duration(d,3));}
}

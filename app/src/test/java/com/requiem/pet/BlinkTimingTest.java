package com.requiem.pet;
import org.junit.Test;import java.util.Random;import static org.junit.Assert.*;
public class BlinkTimingTest {
 BlinkTiming clock(){return new BlinkTiming(new Random(){@Override public int nextInt(int bound){return 0;}});}
 @Test public void beginsAfterNaturalRest(){BlinkTiming b=clock();assertEquals(-1,b.frame(0,true));assertEquals(-1,b.frame(3499,true));assertEquals(0,b.frame(3500,true));}
 @Test public void sixPhasesCloseThenOpenIn220ms(){BlinkTiming b=clock();b.frame(0,true);long[] times={3500,3535,3565,3610,3645,3680};for(int i=0;i<times.length;i++)assertEquals(i,b.frame(times[i],true));assertEquals(-1,b.frame(3720,true));}
 @Test public void interruptionCannotResumeClosedEyes(){BlinkTiming b=clock();b.frame(0,true);b.frame(3500,true);assertEquals(-1,b.frame(3550,false));assertEquals(-1,b.frame(8000,true));assertEquals(-1,b.frame(11499,true));assertEquals(0,b.frame(11500,true));}
 @Test public void inactiveStateDoesNotScheduleFrames(){BlinkTiming b=clock();b.frame(100,false);assertEquals(Long.MAX_VALUE,b.delay(100));}
 @Test public void phaseRefreshUsesRemainingTime(){BlinkTiming b=clock();b.frame(0,true);assertEquals(3500,b.delay(0));b.frame(3500,true);assertEquals(35,b.delay(3500));assertEquals(16,b.delay(3530));}
 @Test public void missedTimeDoesNotReplayMultipleBlinks(){BlinkTiming b=clock();b.frame(0,true);b.frame(3500,true);assertEquals(-1,b.frame(100000,true));assertEquals(-1,b.frame(103499,true));assertEquals(0,b.frame(103500,true));}
 @Test public void upperRandomRestBoundIsSevenAndHalfSeconds(){BlinkTiming b=new BlinkTiming(new Random(){@Override public int nextInt(int bound){return bound-1;}});b.frame(0,true);assertEquals(-1,b.frame(7499,true));assertEquals(0,b.frame(7500,true));}
 @Test public void explicitHideResetStartsANewRest(){BlinkTiming b=clock();b.frame(0,true);b.frame(3500,true);b.reset();assertEquals(Long.MAX_VALUE,b.delay(3600));assertEquals(-1,b.frame(5000,true));}
}

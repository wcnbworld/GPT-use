package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class WatchCapturePolicyTest {
    @Test public void acceptsOnlyTheTwoSupportedModes(){
        assertEquals("screenshot",WatchCapturePolicy.mode(WatchCapturePolicy.SCREENSHOT));
        assertEquals("sharing",WatchCapturePolicy.mode(WatchCapturePolicy.SHARING));
        try{WatchCapturePolicy.mode("auto-fallback");fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void stoppedLockedOrTypingDoesNotScheduleACapture(){
        WatchCapturePolicy p=new WatchCapturePolicy();assertEquals(-1,p.begin(0,3,false));assertFalse(p.fresh(0));
        assertTrue(p.begin(0,3,true)>=0);
    }
    @Test public void noOverlapAndNoRepeatedCompletion(){
        WatchCapturePolicy p=new WatchCapturePolicy();int ticket=p.begin(0,3,true);
        assertEquals(-1,p.begin(9000,3,true));assertTrue(p.complete(ticket,10000,true));assertFalse(p.complete(ticket,11000,true));
    }
    @Test public void configuredCadenceIsNotClampedToFiveSecondsAndCachedImagesExpire(){
        WatchCapturePolicy p=new WatchCapturePolicy();int ticket=p.begin(100,2,true);p.complete(ticket,200,true);
        assertEquals(-1,p.begin(2099,2,true));assertTrue(p.begin(2100,2,true)>=0);
        assertTrue(p.fresh(6700));assertFalse(p.fresh(6701));
        p.reset();ticket=p.begin(0,60,true);p.complete(ticket,100,true);
        assertEquals(-1,p.begin(59999,60,true));assertTrue(p.begin(60000,60,true)>=0);
    }
    @Test public void longIntervalsKeepTheLastFrameUsableUntilTheNextCaptureIsDue(){
        WatchCapturePolicy p=new WatchCapturePolicy();int ticket=p.begin(0,60,true);p.complete(ticket,100,true);
        assertTrue(p.fresh(10000,60));assertTrue(p.fresh(66600,60));assertFalse(p.fresh(66601,60));
        assertEquals(2,WatchCapturePolicy.seconds(2));assertEquals(300,WatchCapturePolicy.seconds(300));
        for(int invalid:new int[]{0,1,301})try{WatchCapturePolicy.seconds(invalid);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void delayedDuplicateCallbackCannotCompleteTheNextRequest(){
        WatchCapturePolicy p=new WatchCapturePolicy();int old=p.begin(0,2,true);assertTrue(p.complete(old,100,true));
        int next=p.begin(2000,2,true);assertFalse(p.complete(old,2100,true));assertTrue(p.complete(next,2200,true));
    }
    @Test public void savingAnIntervalKeepsAPendingCaptureAndItsFrame(){
        WatchCapturePolicy p=new WatchCapturePolicy();int ticket=p.begin(0,3,true);p.reschedule();
        assertEquals(-1,p.begin(100,12,true));assertTrue(p.complete(ticket,200,true));assertTrue(p.fresh(201,12));
        p.reschedule();assertTrue(p.fresh(202,12));assertTrue(p.begin(202,12,true)>=0);
    }
    @Test public void failedCaptureDropsOldImageAndBacksOff(){
        WatchCapturePolicy p=new WatchCapturePolicy();int t=p.begin(0,2,true);p.complete(t,100,true);
        t=p.begin(2000,2,true);assertTrue(p.complete(t,2200,false));assertFalse(p.fresh(2300));
        assertEquals(-1,p.begin(12199,2,true));assertTrue(p.begin(12200,2,true)>=0);
    }
    @Test public void switchingModeOrStoppingRejectsPreviousSessionResults(){
        WatchCapturePolicy p=new WatchCapturePolicy();int old=p.begin(0,3,true);p.reset();int next=p.begin(10,3,true);
        assertFalse(p.complete(old,20,true));assertFalse(p.fresh(20));assertTrue(p.complete(next,30,true));assertTrue(p.fresh(30));
        p.reset();assertFalse(p.fresh(31));assertFalse(p.complete(next,40,true));
    }
    @Test public void repeatedScreenshotsStillUseExistingChangeGate(){
        WatchCapturePolicy capture=new WatchCapturePolicy();TogetherWatchPolicy watch=new TogetherWatchPolicy();
        int[] colors=new int[ScreenChangePolicy.COLUMNS*ScreenChangePolicy.ROWS];java.util.Arrays.fill(colors,0xffdddddd);
        ScreenChangePolicy.Signature frame=new ScreenChangePolicy.Signature(1080,2400,colors);
        int ticket=capture.begin(0,3,true);capture.complete(ticket,100,true);
        assertFalse(watch.eligible(100,frame,capture.fresh(100),false,"shop"));
        assertTrue(watch.eligible(1000,frame,capture.fresh(1000),false,"shop"));
        watch.attempted(1000,3);watch.completed(2000,frame,true);
        ticket=capture.begin(3000,3,true);capture.complete(ticket,3100,true);
        assertFalse(watch.eligible(6000,new ScreenChangePolicy.Signature(1080,2400,colors),capture.fresh(6000),false,"shop"));
        assertFalse(watch.eligible(10000,frame,capture.fresh(10000),false,"shop"));
    }
}

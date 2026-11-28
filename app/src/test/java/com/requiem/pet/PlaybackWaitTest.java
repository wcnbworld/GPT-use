package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class PlaybackWaitTest {
    @Test public void lateOldPackCannotCompleteCurrentPackPlayback(){PlaybackWait w=new PlaybackWait();w.begin("touch","q",1,100);w.begin("touch","normal",1,200);assertFalse(w.finish("touch","q",1,300));assertTrue(w.waiting("touch","normal",1,300));assertTrue(w.finish("touch","normal",1,400));assertFalse(w.waiting("touch","normal",1,500));}
    @Test public void repeatedSameActionOnlyAcceptsLatestTrigger(){PlaybackWait w=new PlaybackWait();w.begin("touch","q",1,100);w.begin("touch","q",2,200);assertFalse(w.finish("touch","q",1,300));assertTrue(w.finish("touch","q",2,300));}
    @Test public void stoppedOverlayAndTimeoutCannotFreezeAnActionForever(){PlaybackWait w=new PlaybackWait();w.begin("touch","q",1,100);w.clear();assertFalse(w.waiting("touch","q",1,200));w.begin("touch","q",2,500);assertTrue(w.waiting("touch","q",2,60499));assertFalse(w.waiting("touch","q",2,60500));assertFalse(w.finish("touch","q",2,60501));}
    @Test public void pendingDecodeDoesNotProtectDifferentAction(){PlaybackWait w=new PlaybackWait();w.begin("touch","q",1,100);assertFalse(w.waiting("idle","q",1,200));assertFalse(w.waiting("touch","normal",1,200));assertTrue(w.waiting("touch","q",1,200));}
    @Test public void initialFramesStartPlaybackOnceAndFullLibraryArrivalDoesNotRestartIt(){PlaybackWait w=new PlaybackWait();w.begin("touch","q",7,100);assertTrue(w.finish("touch","q",7,150));assertFalse(w.finish("touch","q",7,4000));assertFalse(w.waiting("touch","q",7,4500));}
    @Test public void loadingRemainderProtectsCurrentClipButStopsAfterCompletionOrTimeout(){
        PlaybackWait w=new PlaybackWait();w.begin("touch","q",1,100);assertTrue(w.finish("touch","q",1,200));
        w.begin("touch","q",1,200);assertTrue(w.waiting("touch","q",1,10000));assertTrue(w.finish("touch","q",1,12000));assertFalse(w.waiting("touch","q",1,13000));
        w.begin("touch","q",2,14000);assertFalse(w.finish("touch","q",2,74000));
    }
    @Test public void slowDecodeAndQueuedDrawDoNotConsumeVisibleDwell(){
        PetState state=new PetState();state.interact("touch",1000);
        PlaybackWait w=new PlaybackWait();w.begin("touch","q",1,100);
        w.tick(state,"q",1,12000,11100,true);assertEquals("touch",state.action);
        assertTrue(w.show(state,"q",1,12000,11100,4500));
        assertEquals(16500,state.actionUntil);
        w.tick(state,"q",1,16499,15599,true);assertEquals("touch",state.action);
        w.tick(state,"q",1,16500,15600,true);assertEquals("idle",state.action);
    }
    @Test public void cachedSameActionRetriggerGetsNewFullDwellAndRejectsOldFrame(){
        PetState state=new PetState();state.interact("touch",1000);
        PlaybackWait w=new PlaybackWait();w.begin("touch","q",1,100);
        assertTrue(w.show(state,"q",1,1100,200,4500));
        state.interact("touch",2000);w.begin("touch","q",2,1100);
        assertFalse(w.show(state,"q",1,7000,6100,4500));
        w.tick(state,"q",2,7000,6100,true);assertEquals("touch",state.action);
        assertTrue(w.show(state,"q",2,7000,6100,4500));assertEquals(11500,state.actionUntil);
        assertFalse(w.show(state,"q",2,7100,6200,4500));assertEquals(11500,state.actionUntil);
    }
    @Test public void visibleLongClipStartsItsWholeCycleAfterSlowFirstDraw(){
        PetState state=new PetState();state.interact("touch",1000);
        PlaybackWait w=new PlaybackWait();w.begin("touch","normal",8,100);
        w.tick(state,"normal",8,11000,10100,true);
        assertTrue(w.show(state,"normal",8,11000,10100,ActionPlayback.duration(4500,8,512)));
        assertEquals(75000,state.actionUntil);
        w.tick(state,"normal",8,74000,73100,true);assertEquals("touch",state.action);
        w.tick(state,"normal",8,75000,74100,true);assertEquals("idle",state.action);
    }
}

package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;
public class OutsideFrozenFrameTest {
 @Test public void repeatedQuestionsKeepSameStill(){OutsideFrozenFrame f=new OutsideFrozenFrame();int token=f.begin(true,true);assertTrue(f.preparing());f.ready(token,"jpeg");assertFalse(f.preparing());for(int i=0;i<3;i++){assertTrue(f.current(token));assertEquals("jpeg",f.data());assertTrue(f.front());}}
 @Test public void resumedOrClosedRejectsLateEncoder(){OutsideFrozenFrame f=new OutsideFrozenFrame();int token=f.begin(true,false);f.clear();f.ready(token,"old");assertFalse(f.present());assertNull(f.data());assertFalse(f.current(token));}
 @Test public void newStillRejectsOldEncoder(){OutsideFrozenFrame f=new OutsideFrozenFrame();int old=f.begin(true,false),now=f.begin(true,true);f.ready(old,"old");assertTrue(f.preparing());assertNull(f.data());f.ready(now,"new");assertEquals("new",f.data());assertTrue(f.front());}
 @Test public void missingOrFailedStillCannotSend(){OutsideFrozenFrame f=new OutsideFrozenFrame();int token=f.begin(false,false);f.ready(token,"wrong");assertFalse(f.present());assertNull(f.data());token=f.begin(true,false);f.ready(token,null);assertFalse(f.preparing());assertNull(f.data());}
 @Test public void pausedManualOnlyAndNeverInBackground(){for(boolean visible:new boolean[]{false,true})for(boolean paused:new boolean[]{false,true})for(boolean frozen:new boolean[]{false,true})assertEquals(visible&&paused==frozen,OutsidePolicy.preparedAllowed(visible,paused,frozen));assertFalse(OutsidePolicy.due(true,true,false,false,99999,-1));}
}

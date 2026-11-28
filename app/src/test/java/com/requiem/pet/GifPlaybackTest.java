package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;import org.json.*;
public class GifPlaybackTest {
 @Test public void originalTimingIsDefaultForLegacyActions()throws Exception{JSONObject row=new JSONObject().put("id","idle").put("name","待机").put("trigger","manual").put("probability",100).put("holdMs",1000).put("fps",12).put("durationMs",4500);assertEquals("original",ActionRules.validate(row).getString("gifTiming"));row.put("gifTiming","uniform");assertEquals("uniform",ActionRules.validate(row).getString("gifTiming"));}
 @Test public void modesSelectDifferentTimelines(){int[] delays={50,2000,50};assertTrue(GifPlayback.original("original"));assertFalse(GifPlayback.original("uniform"));assertEquals(1,FrameTiming.index(900,0,delays,3,false,false));assertEquals(0,ActionPlayback.index(900,0,10,3,false,false));assertEquals(2100,FrameTiming.duration(delays,3));}
 @Test public void invalidModeCannotBeSaved(){for(String mode:new String[]{"",null,"fast","<script>"})try{GifPlayback.require(mode);fail();}catch(IllegalArgumentException expected){}}
 @Test public void gifNeverStartsWithOnlyFirstEightFrames(){for(boolean edge:new boolean[]{true,false})for(boolean complete:new boolean[]{true,false})assertFalse(FrameLoadPolicy.staged(edge,complete,false,true));assertEquals(Integer.MAX_VALUE,FrameLoadPolicy.initialLimit(true));assertEquals(8,FrameLoadPolicy.initialLimit(false));}
 @Test public void gifMissingAnyPreparedFrameCannotBePlayedAsComplete(){assertFalse(FrameLoadPolicy.wholeGifReady(84,8));assertFalse(FrameLoadPolicy.wholeGifReady(84,83));assertTrue(FrameLoadPolicy.wholeGifReady(84,84));assertFalse(FrameLoadPolicy.partial(true,84,84,true));assertTrue(FrameLoadPolicy.partial(true,84,8,false));}
}

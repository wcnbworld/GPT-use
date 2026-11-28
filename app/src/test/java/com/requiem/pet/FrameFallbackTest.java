package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;
public class FrameFallbackTest {
 @Test public void missingActionUsesSamePackIdle(){assertEquals("idle",FrameFallback.choose(JsonData.object("idle",84,"touch",0),"touch"));}
 @Test public void missingIdleCanUseAnotherImportedBody(){assertEquals("touch",FrameFallback.choose(JsonData.object("idle",0,"touch",84,"edge_left",10),"idle"));}
 @Test public void edgeArtIsNotUsedAsBodyOrAcrossPacks(){assertEquals("",FrameFallback.choose(JsonData.object("edge_left",10),"idle"));assertEquals("",FrameFallback.choose(JsonData.object(),"touch"));}
 @Test public void failedDecodeKeepsUsableCustomFrameButResetCanShowSample(){assertTrue(FrameFallback.retain(true,true,true));assertFalse(FrameFallback.retain(true,false,true));assertFalse(FrameFallback.retain(true,true,false));assertFalse(FrameFallback.retain(false,true,true));}
 @Test public void emptyPackStillSupportsSample(){assertFalse(FrameFallback.imported(JsonData.object("idle",0)));assertTrue(FrameFallback.imported(JsonData.object("touch",84)));}
}

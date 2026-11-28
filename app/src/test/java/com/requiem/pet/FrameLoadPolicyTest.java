package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;
public class FrameLoadPolicyTest {
 @Test public void thirteenMegabyteSheetDecodesOnce(){assertTrue(FrameLoadPolicy.largeSheet(13L*1024*1024,84));assertFalse(FrameLoadPolicy.staged(false,false,true));assertFalse(FrameLoadPolicy.staged(true,false,true));}
 @Test public void smallIdleClipsMayStillShowPrefixWhileLoading(){assertTrue(FrameLoadPolicy.staged(false,false,false));assertFalse(FrameLoadPolicy.staged(false,true,false));}
 @Test public void oneLargePictureIsNotMisclassifiedAsSheet(){assertFalse(FrameLoadPolicy.largeSheet(13L*1024*1024,1));assertFalse(FrameLoadPolicy.largeSheet(1024,84));}
 @Test public void incompleteOrFallbackArtNeverBecomesCompleteCache(){assertFalse(FrameLoadPolicy.cacheable(false,true,8));assertFalse(FrameLoadPolicy.cacheable(true,false,84));assertFalse(FrameLoadPolicy.cacheable(true,true,0));assertTrue(FrameLoadPolicy.cacheable(true,true,84));}
 @Test public void warmingIsBoundedByFrameCountAndBytes(){assertTrue(FrameLoadPolicy.warm(0,0,1024));assertFalse(FrameLoadPolicy.warm(4,0,1024));assertFalse(FrameLoadPolicy.warm(1,4L*1024*1024,1));}
 @Test public void cacheBudgetScalesAndHasAnUpperBound(){assertEquals(8L*1024*1024,FrameLoadPolicy.cacheBytes(64L*1024*1024));assertEquals(48L*1024*1024,FrameLoadPolicy.cacheBytes(1024L*1024*1024));}
}

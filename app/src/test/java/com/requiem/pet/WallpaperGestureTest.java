package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class WallpaperGestureTest {
 @Test public void shortHeadTapTriggersPat(){assertEquals("click1",WallpaperGesture.finish(true,true,1,2,8,150,false));}
 @Test public void swipeAwayAndBackCannotTriggerPat(){assertEquals("",WallpaperGesture.finish(true,true,0,0,8,400,true));}
 @Test public void pageSwipeDoesNotTrigger(){assertEquals("",WallpaperGesture.finish(true,true,40,0,8,300,false));}
 @Test public void outsideHeadDoesNotTrigger(){assertEquals("",WallpaperGesture.finish(false,true,0,0,8,100,false));assertEquals("",WallpaperGesture.finish(true,false,0,0,8,100,false));}
 @Test public void headHoldUsesExistingHoldRules(){assertEquals("hold",WallpaperGesture.finish(true,true,0,0,8,1200,false));}
 @Test public void ambiguousAndInvalidDurationIgnored(){assertEquals("",WallpaperGesture.finish(true,true,0,0,8,800,false));assertEquals("",WallpaperGesture.finish(true,true,0,0,8,-1,false));}
}

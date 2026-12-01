package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class WallpaperFrameScheduleTest {
 @Test public void denseTouchUpdatesCannotPostponeFrame(){WallpaperFrameSchedule s=new WallpaperFrameSchedule();assertTrue(s.request(100,0));for(int now=101;now<200;now++)assertFalse(s.request(now,0));assertEquals(100,s.dueAt());}
 @Test public void slowScheduledFrameExpeditedByTouch(){WallpaperFrameSchedule s=new WallpaperFrameSchedule();s.request(100,160);assertTrue(s.request(120,0));assertEquals(120,s.dueAt());}
 @Test public void drawingCannotOverwriteUrgentFrame(){WallpaperFrameSchedule s=new WallpaperFrameSchedule();s.request(100,0);assertFalse(s.request(100,16));assertEquals(100,s.dueAt());}
 @Test public void consumedFrameAcceptsNextRequest(){WallpaperFrameSchedule s=new WallpaperFrameSchedule();s.request(100,0);s.consumed();assertTrue(s.request(108,0));assertEquals(108,s.dueAt());}
 @Test public void hideClearsPendingFrame(){WallpaperFrameSchedule s=new WallpaperFrameSchedule();s.request(100,16);s.stop();assertTrue(s.request(500,0));assertEquals(500,s.dueAt());}
 @Test public void laterAnimationDeadlineDoesNotReplaceEarlierOne(){WallpaperFrameSchedule s=new WallpaperFrameSchedule();s.request(100,20);assertFalse(s.request(110,50));assertEquals(120,s.dueAt());}
}

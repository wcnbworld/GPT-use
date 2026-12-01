package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;
public class WallpaperLayoutTest {
 @Test public void centerIsRelativeToScreen(){assertEquals(0,WallpaperLayout.position(1000,0),0);assertEquals(1000,WallpaperLayout.position(1000,100),0);assertEquals(500,WallpaperLayout.position(1000,50),0);assertEquals(540,WallpaperLayout.position(1000,54),0);}
 @Test public void relativePlacementSurvivesRotation(){assertEquals(270,WallpaperLayout.position(1080,25),0);assertEquals(600,WallpaperLayout.position(2400,25),0);}
 @Test public void settingsAreBounded(){assertEquals(0,WallpaperLayout.percent(-10));assertEquals(100,WallpaperLayout.percent(500));assertEquals(50,WallpaperLayout.size(-1));assertEquals(150,WallpaperLayout.size(999));}
}

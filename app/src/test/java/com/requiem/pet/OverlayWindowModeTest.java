package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;
public class OverlayWindowModeTest {
 @Test public void freeMotionNeverUsesAnAnimatedCropContainer(){for(String s:new String[]{null,"","full","walk_left","walk_right"})assertFalse(OverlayWindowMode.cropped(s));}
 @Test public void stationaryEdgeModesStillReleaseBlankWindowArea(){for(String s:new String[]{"head","half","tab"})assertTrue(OverlayWindowMode.cropped(s));}
}

package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class FloatingComposeLayoutTest {
    @Test public void KeyboardDoesNotShrinkCardUntilAvailableHeightRequiresIt(){
        assertArrayEquals(new int[]{376,148},FloatingComposeLayout.size(400,800,520,148,12));
        assertArrayEquals(new int[]{376,148},FloatingComposeLayout.size(400,440,520,148,12));
        assertArrayEquals(new int[]{376,96},FloatingComposeLayout.size(400,96,520,148,12));
    }
    @Test public void WideAndNarrowScreensKeepSideMarginsWithoutAddingBottomGap(){
        assertArrayEquals(new int[]{520,148},FloatingComposeLayout.size(780,400,520,148,12));
        assertArrayEquals(new int[]{256,148},FloatingComposeLayout.size(280,600,520,148,12));
        assertArrayEquals(new int[]{1,1},FloatingComposeLayout.size(20,0,520,148,12));
    }
    @Test public void historyPanelUsesTwoThirdsScreenAndFollowsKeyboardWithoutBottomGap(){
        assertArrayEquals(new int[]{376,533},FloatingComposeLayout.panel(400,800,800,520,120,96,12));
        assertArrayEquals(new int[]{376,440},FloatingComposeLayout.panel(400,800,440,520,120,96,12));
        assertArrayEquals(new int[]{376,280},FloatingComposeLayout.panel(400,800,280,520,120,96,12));
    }
    @Test public void shortLandscapeAndTinyImeFramesKeepComposerReachable(){
        assertArrayEquals(new int[]{520,266},FloatingComposeLayout.panel(800,400,400,520,120,96,12));
        assertArrayEquals(new int[]{376,96},FloatingComposeLayout.panel(400,800,96,520,120,96,12));
    }
}

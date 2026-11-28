package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class SheetDecodePlanTest {
    private static final long MB=1024L*1024;
    @Test public void eightyFourFramesKeepPhoneDisplayResolutionWhenTheyFit(){
        int sample=SheetDecodePlan.sample(7200,8400,12,7,600,SheetDecodePlan.sheetBudget(256*MB));
        assertEquals(2,sample);
        assertTrue(1200/sample>=600);
        SpriteLayout grid=new SpriteLayout(12,7,84,7200/sample,8400/sample);
        int[] last=grid.rect(83,7200/sample,8400/sample);
        assertEquals(7200/sample,last[2]);assertEquals(8400/sample,last[3]);
    }
    @Test public void ordinaryEightyFourFrameSheetIsNotBlurredByTotalFrameCount(){
        assertEquals(1,SheetDecodePlan.sample(3600,3500,12,7,423,SheetDecodePlan.sheetBudget(256*MB)));
    }
    @Test public void densityAndAppearanceDeterminePhysicalDisplayPixels(){
        assertEquals(423,SheetDecodePlan.displayPixels(128,"q",3));
        assertEquals(634,SheetDecodePlan.displayPixels(128,"normal",3));
        assertEquals(141,SheetDecodePlan.displayPixels(128,"q",1));
    }
    @Test public void samplingDoesNotUndershootDisplayBetweenPowersOfTwo(){
        assertEquals(1,SheetDecodePlan.sample(3600,3500,12,7,384,96*MB));
        assertEquals(2,SheetDecodePlan.sample(3600,3500,12,7,250,96*MB));
    }
    @Test public void oversizedSheetsStillRespectHeapBudget(){
        long budget=SheetDecodePlan.sheetBudget(128*MB);
        int sample=SheetDecodePlan.sample(14400,16800,12,7,634,budget);
        assertTrue((double)14400*16800*4/sample/sample<=budget);
        assertEquals(0,sample&(sample-1));
    }
    @Test public void budgetLeavesRoomForCopiedFramesAndPreviousAction(){
        assertEquals(256*MB/3,SheetDecodePlan.sheetBudget(256*MB));
        assertEquals(96*MB,SheetDecodePlan.sheetBudget(1024*MB));
    }
    @Test public void unevenGridAndOffsetPreserveFinalCell(){
        int sample=SheetDecodePlan.sample(7213,8427,12,7,600,96*MB);
        SpriteLayout grid=new SpriteLayout(12,7,80,7213/sample,8427/sample,4);
        int[] end=grid.rect(79,7213/sample,8427/sample);
        assertEquals(7213/sample,end[2]);assertEquals(8427/sample,end[3]);
    }
    @Test public void extremelyDenseGridUsesRegionFallbackInsteadOfZeroWidthCells(){assertEquals(0,SheetDecodePlan.sample(100000,100000,100000,100000,256,96*MB));}
    @Test public void smallSheetNeverUpsamplesSource(){assertEquals(1,SheetDecodePlan.sample(192,168,12,7,634,96*MB));}
}

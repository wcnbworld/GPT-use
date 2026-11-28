package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class SpriteLayoutTest {
    @Test public void nonDivisibleImageUsesEveryPixelAndRowMajorOrder(){SpriteLayout grid=new SpriteLayout(3,2,6,10,7);assertArrayEquals(new int[]{0,0,3,3},grid.rect(0,10,7));assertArrayEquals(new int[]{6,3,10,7},grid.rect(5,10,7));}
    @Test public void largeImageHasNoPixelOrFileSizeRestriction(){SpriteLayout grid=new SpriteLayout(8,4,31,64000,48000);assertArrayEquals(new int[]{0,0,8000,12000},grid.rect(0,64000,48000));assertEquals(31,grid.count);}
    @Test(expected=IllegalArgumentException.class)public void tooManyFramesCannotAllocateUnboundedBitmaps(){new SpriteLayout(100,100,10000,1000,1000);}
    @Test(expected=IllegalArgumentException.class)public void emptyOrSubpixelCellsRejected(){new SpriteLayout(4,1,4,3,20);}
    @Test public void filenameAndStripDetectionRemainEditableSuggestions(){assertArrayEquals(new int[]{4,2},SpriteLayout.guess("walk_4x2.png",400,200,null));assertArrayEquals(new int[]{4,1},SpriteLayout.guess("walk.png",400,100,null));assertArrayEquals(new int[]{1,1},SpriteLayout.guess("pose.png",75,100,null));}
    @Test public void transparentGuttersSuggestGrid(){int[] pixels=new int[12*6];for(int y=1;y<5;y++)for(int x=1;x<11;x++)if(x<5||x>6)pixels[y*12+x]=0xffaabbcc;assertArrayEquals(new int[]{2,1},SpriteLayout.guess("sheet.png",12,6,pixels));}
    @Test public void largeGridCanImportAFiniteSegmentFromAnyRow(){SpriteLayout grid=new SpriteLayout(32,32,12,3200,3200,512);assertArrayEquals(new int[]{0,1600,100,1700},grid.rect(0,3200,3200));}
    @Test public void partialLastRowCanExcludeBlankCells(){SpriteLayout grid=new SpriteLayout(4,2,5,400,200);assertArrayEquals(new int[]{0,100,100,200},grid.rect(4,400,200));}
}

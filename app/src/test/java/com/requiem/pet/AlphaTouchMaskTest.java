package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;

public class AlphaTouchMaskTest {
    private boolean hit(int[] runs,int x,int y){for(int i=0;i<runs.length;i+=4)if(x>=runs[i]&&x<runs[i+2]&&y>=runs[i+1]&&y<runs[i+3])return true;return false;}
    @Test public void transparentMarginsAndHolesAreNotPartOfTheTouchRegion(){
        int[] pixels=new int[12*10];for(int y=2;y<8;y++)for(int x=3;x<9;x++)pixels[y*12+x]=0xff112233;
        pixels[5*12+6]=0;int[] runs=AlphaTouchMask.runs(12,10,pixels);
        assertFalse(hit(runs,0,0));assertFalse(hit(runs,2,5));assertFalse(hit(runs,9,5));assertFalse(hit(runs,6,5));
        assertTrue(hit(runs,3,2));assertTrue(hit(runs,8,7));assertTrue(hit(runs,5,5));
    }
    @Test public void separatedVisiblePartsDoNotBecomeOneBoundingBox(){
        int[] pixels=new int[10*8];pixels[3*10+1]=0xff000000;pixels[3*10+8]=0xff000000;
        int[] runs=AlphaTouchMask.runs(10,8,pixels);assertTrue(hit(runs,1,3));assertTrue(hit(runs,8,3));assertFalse(hit(runs,4,3));
        assertArrayEquals(new int[]{1,3,2,4,8,3,9,4},runs);
    }
    @Test public void alphaThresholdMatchesPetHitDetectionAndEmptyArtHasNoTouchArea(){
        assertArrayEquals(new int[0],AlphaTouchMask.runs(4,1,new int[]{0,0x01000000,0x10000000,0x1f000000}));
        assertArrayEquals(new int[]{2,0,4,1},AlphaTouchMask.runs(4,1,new int[]{0,0x1f000000,0x20000000,0xff000000}));
    }
    @Test public void largeImageMaskIsBoundedAndKeepsVisiblePixelsAndMargins(){
        int w=1025,h=2051;int[] pixels=new int[w*h];pixels[1000*w+512]=0xff000000;pixels[(h-1)*w+w-1]=0xff000000;
        int[] runs=AlphaTouchMask.runs(w,h,pixels);assertTrue(hit(runs,512,1000));assertTrue(hit(runs,w-1,h-1));assertFalse(hit(runs,0,0));
        assertTrue(runs.length<=256*128*4);
        for(int i=0;i<runs.length;i+=4){assertTrue(runs[i]>=0);assertTrue(runs[i+1]>=0);assertTrue(runs[i+2]<=w);assertTrue(runs[i+3]<=h);}
    }
    @Test public void faintVisibleArtIsKeptForCroppingWithoutExpandingInputMask(){
        int[] pixels={0,0x01000000,0x1f000000,0xff000000};int[] visual=AlphaTouchMask.runs(4,1,pixels,1),touch=AlphaTouchMask.runs(4,1,pixels);
        assertTrue(hit(visual,1,0));assertFalse(hit(touch,1,0));assertTrue(hit(touch,3,0));assertFalse(hit(visual,0,0));
    }
    @Test public void invalidImageIsRejected(){
        for(int[] size:new int[][]{{0,1},{1,0},{2,2}})try{AlphaTouchMask.runs(size[0],size[1],new int[1]);fail();}catch(IllegalArgumentException expected){}
    }
}

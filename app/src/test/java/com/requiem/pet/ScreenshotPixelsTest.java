package com.requiem.pet;
import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;
public class ScreenshotPixelsTest {
    int[] samples(int argb){int[] pixels=new int[ScreenChangePolicy.COLUMNS*ScreenChangePolicy.ROWS*9];Arrays.fill(pixels,argb);return pixels;}
    ScreenChangePolicy.Signature read(int[] pixels,int[] masks){return ScreenshotPixels.read(1080,2400,pixels,masks,1080,2400);}
    @Test public void pureWhiteIsContentRatherThanAMaskedPixel(){
        ScreenChangePolicy.Signature white=read(samples(0xffffffff),new int[0]);
        for(int color:white.colors){assertEquals(0xffffff,color);assertNotEquals(ScreenChangePolicy.MASKED,color);}
        assertFalse(ScreenChangePolicy.blank(white));
        assertTrue(ScreenChangePolicy.different(white,read(samples(0xff555555),new int[0])));
        assertTrue(ScreenChangePolicy.different(read(samples(0xff555555),new int[0]),white));
    }
    @Test public void explicitOverlayAreasStillUseMaskedSentinel(){
        ScreenChangePolicy.Signature frame=read(samples(0xffffffff),new int[]{0,0,200,400});
        assertEquals(ScreenChangePolicy.MASKED,frame.colors[0]);assertEquals(0xffffff,frame.colors[frame.colors.length-1]);
        assertFalse(ScreenChangePolicy.different(frame,read(samples(0xffffffff),new int[0])));
    }
    @Test public void cellUsesAllNineSamplesForTextAndAntialiasingStability(){
        int[] pixels=samples(0xff000000);int stride=ScreenChangePolicy.COLUMNS*3;
        for(int y=0;y<3;y++)for(int x=0;x<3;x++)pixels[y*stride+x]=x==0?0xffffffff:0xff000000;
        assertEquals(0x555555,read(pixels,new int[0]).colors[0]);
    }
    @Test public void blackProtectedOrBlankFramesRemainDetectable(){assertTrue(ScreenChangePolicy.blank(read(samples(0xff000000),new int[0])));}
}

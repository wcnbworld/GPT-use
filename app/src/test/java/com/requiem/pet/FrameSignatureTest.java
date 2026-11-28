package com.requiem.pet;
import java.nio.ByteBuffer;
import org.junit.Test;
import static org.junit.Assert.*;
public class FrameSignatureTest {
    private ByteBuffer pixels(int width,int height,int stride,int step,int offset){
        ByteBuffer bytes=ByteBuffer.allocate(offset+(height-1)*stride+width*step);
        for(int y=0;y<height;y++)for(int x=0;x<width;x++){int at=offset+y*stride+x*step;bytes.put(at,(byte)x);bytes.put(at+1,(byte)y);bytes.put(at+2,(byte)80);bytes.put(at+3,(byte)255);}
        bytes.position(offset);return bytes;
    }
    @Test public void directSamplingKeepsRgbChannelsRowPaddingAndBufferPosition(){
        int w=96,h=144,stride=w*4+32;ByteBuffer bytes=pixels(w,h,stride,4,7);int position=bytes.position();
        ScreenChangePolicy.Signature s=FrameSignature.read(bytes,w,h,stride,4,1080,2400,new int[0]);
        assertEquals(position,bytes.position());assertEquals(96,s.width);assertEquals(144,s.height);
        assertEquals((1<<16)|(1<<8)|80,s.colors[0]);assertEquals((94<<16)|(142<<8)|80,s.colors[s.colors.length-1]);
        assertEquals((31<<16)|(61<<8)|80,s.colors[20*32+10]);
    }
    @Test public void captureMasksAndPixelStrideAreAppliedBeforeSampling(){
        ByteBuffer bytes=pixels(96,144,96*8,8,0);
        ScreenChangePolicy.Signature masked=FrameSignature.read(bytes,96,144,96*8,8,960,1440,new int[]{0,0,960,1440});
        for(int color:masked.colors)assertEquals(ScreenChangePolicy.MASKED,color);
        ScreenChangePolicy.Signature plain=FrameSignature.read(bytes,96,144,96*8,8,960,1440,new int[0]);assertEquals((1<<16)|(1<<8)|80,plain.colors[0]);
    }
    @Test public void bilinearResizePreservesUniformColorAndDetectsMeaningfulChanges(){
        ByteBuffer a=ByteBuffer.allocate(17*21*4),b=ByteBuffer.allocate(17*21*4);
        for(int i=0;i<17*21;i++){a.putInt(i*4,0xeeeeeeff);b.putInt(i*4,0x444444ff);}
        ScreenChangePolicy.Signature first=FrameSignature.read(a,17,21,17*4,4,1080,2400,new int[0]);
        ScreenChangePolicy.Signature same=FrameSignature.read(a,17,21,17*4,4,1080,2400,new int[0]);
        for(int color:first.colors)assertEquals(0xeeeeee,color);
        assertFalse(ScreenChangePolicy.different(first,same));assertTrue(ScreenChangePolicy.different(first,FrameSignature.read(b,17,21,17*4,4,1080,2400,new int[0])));
    }
    @Test public void truncatedPlanesAreRejectedWithoutReadingBeyondTheirLimit(){
        try{FrameSignature.read(ByteBuffer.allocate(20),10,10,40,4,1080,2400,new int[0]);fail();}catch(IllegalArgumentException expected){}
        try{FrameSignature.read(ByteBuffer.allocate(400),10,10,39,4,1080,2400,new int[0]);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void alphaChangesCannotHideAVisibleFrameChange(){
        ByteBuffer pixel=ByteBuffer.allocate(4);pixel.put(0,(byte)128);pixel.put(1,(byte)64);pixel.put(2,(byte)32);pixel.put(3,(byte)128);
        ScreenChangePolicy.Signature visible=FrameSignature.read(pixel,1,1,4,4,1080,2400,new int[0]);
        assertEquals(0xff8040,visible.colors[0]);pixel.put(3,(byte)0);
        ScreenChangePolicy.Signature transparent=FrameSignature.read(pixel,1,1,4,4,1080,2400,new int[0]);
        assertEquals(0,transparent.colors[0]);assertTrue(ScreenChangePolicy.different(visible,transparent));
    }
}

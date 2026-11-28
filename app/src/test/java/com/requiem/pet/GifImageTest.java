package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;import org.json.*;import java.io.*;import java.nio.charset.StandardCharsets;import java.util.*;
public class GifImageTest {
 private byte[] resource(String path)throws Exception{try(InputStream in=getClass().getResourceAsStream("/gif/"+path)){return in.readAllBytes();}}
 private void fixture(String name)throws Exception{byte[] bytes=resource(name+".gif");JSONObject expected=new JSONObject(new String(resource(name+".json"),StandardCharsets.UTF_8));JSONArray frames=expected.getJSONArray("frames");int[] index={0};int count=new GifImage(bytes).decode((w,h,pixels,delay)->{try{JSONObject e=frames.getJSONObject(index[0]++);assertEquals(expected.getInt("width"),w);assertEquals(expected.getInt("height"),h);assertEquals(e.getInt("delay"),delay);JSONArray data=e.getJSONArray("pixels");assertEquals(data.length(),pixels.length);for(int i=0;i<pixels.length;i++){int actual=pixels[i];if((actual>>>24)==0)actual=0;assertEquals(name+" frame "+(index[0]-1)+" pixel "+i,data.getInt(i),actual);}}catch(JSONException failure){throw new IOException(failure);}});assertEquals(frames.length(),count);}
 @Test public void disposalKeepComposesPartialFramesAndLocalPalettes()throws Exception{fixture("disposal1");}
 @Test public void disposalBackgroundPreservesTransparency()throws Exception{fixture("disposal2");}
 @Test public void disposalPreviousRestoresCanvas()throws Exception{fixture("disposal3");}
 @Test public void interlaceAndLzwDictionaryGrowthMatchReferenceDecoder()throws Exception{fixture("interlaced");}
 @Test public void truncatedDataNeverSucceeds()throws Exception{byte[] b=resource("disposal2.gif");for(int length:new int[]{5,13,b.length-1,b.length/2})try{new GifImage(Arrays.copyOf(b,length)).decode((w,h,p,d)->{});fail();}catch(IOException expected){}}
 @Test public void invalidSignatureIsRejected()throws Exception{try{new GifImage("not a GIF file".getBytes(StandardCharsets.US_ASCII));fail();}catch(IOException expected){}}
 @Test public void oversizeCanvasIsRejectedBeforeAllocation()throws Exception{byte[] b=resource("disposal1.gif");b[6]=(byte)255;b[7]=(byte)127;b[8]=(byte)255;b[9]=(byte)127;try{new GifImage(b);fail();}catch(IOException expected){assertTrue(expected.getMessage().contains("画布"));}}
 @Test public void zeroDelayUsesSafeDefault()throws Exception{byte[] b=resource("disposal1.gif");for(int i=0;i<b.length-7;i++)if((b[i]&255)==0x21&&(b[i+1]&255)==0xf9){b[i+4]=0;b[i+5]=0;break;}int[] n={0};new GifImage(b).decode((w,h,p,d)->{if(n[0]++==0)assertEquals(100,d);});}
 @Test public void rejectsExcessiveFrameCount()throws Exception{byte[] b=resource("disposal1.gif");int header=13+3*(2<<(b[10]&7));ByteArrayOutputStream out=new ByteArrayOutputStream();out.write(b,0,header);for(int i=0;i<129;i++)out.write(b,header,b.length-header-1);out.write(0x3b);try{new GifImage(out.toByteArray()).decode((w,h,p,d)->{});fail();}catch(IOException expected){assertTrue(expected.getMessage().contains("帧数"));}}
}


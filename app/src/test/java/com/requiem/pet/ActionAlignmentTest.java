package com.requiem.pet;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ActionAlignmentTest {
 @Test public void oldRulesKeepLegacyDrawing()throws Exception{assertFalse(ActionAlignment.validate(new JSONObject()).getBoolean("alignEnabled"));}
 @Test public void pngPaddingAndCroppedGifShareFootAndHeight(){
  float[] png=ActionAlignment.bounds(300,300,140,384,432,100,50,96,4);
  float[] gif=ActionAlignment.bounds(300,300,140,219,397,100,50,100,0);
  assertEquals(png[1]+png[3]*.96f,gif[1]+gif[3],.001f);
  assertEquals(png[3]*.92f,gif[3],.001f);
  assertEquals(png[0]+png[2]*.5f,gif[0]+gif[2]*.5f,.001f);
 }
 @Test public void materialScaleGrowsAroundTheSameFoot(){float[] a=ActionAlignment.bounds(300,300,140,219,397,100,45,97,2),b=ActionAlignment.bounds(300,300,140,219,397,180,45,97,2);assertEquals(a[1]+a[3]*.97f,b[1]+b[3]*.97f,.001f);assertEquals(a[0]+a[2]*.45f,b[0]+b[2]*.45f,.001f);assertEquals(a[3]*1.8f,b[3],.001f);}
 @Test public void matchesBundledIdleFootReference(){float[] a=ActionAlignment.bounds(384,432,432,219,397,100,50,100,0);assertEquals(414,a[1]+a[3],.001);assertEquals(397,a[3],.001);}
 @Test public void malformedAndTinyReferenceSpanRejected(){for(String json:new String[]{"{anchorX:101}","{anchorY:20,sizeTop:19}","{anchorX:20.2}","{alignEnabled:yes}"})assertThrows(Exception.class,()->ActionAlignment.validate(new JSONObject(json)));}
}

package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class OverlayCropTest {
 @Test public void rightEdgeTransparentMarginNoLongerCoversTheAdjacentLauncherIcon(){OverlayCrop c=OverlayCrop.of(156,230,90,12,156,150);assertEquals(510,c.screenX(420));assertEquals(66,c.width);assertFalse(c.covers(420,200,490,292));assertTrue(c.covers(420,200,540,270));}
 @Test public void leftEdgeAlsoReleasesTheInnerTransparentMargin(){OverlayCrop c=OverlayCrop.of(156,230,0,12,66,150);assertFalse(c.covers(0,200,100,292));assertTrue(c.covers(0,200,30,270));}
 @Test public void croppingDoesNotMoveOrRescaleTheCharacterOrItsTouchPoints(){for(int width:new int[]{144,384,600})for(int left:new int[]{0,20,80}){OverlayCrop c=OverlayCrop.of(width,500,left,35,width-10,400);for(int point=left;point<width-10;point++){int global=27+point;int physical=global-c.screenX(27);assertEquals(point,physical+c.left);assertEquals(global,c.screenX(27)-c.left+point);}assertEquals(27+35,c.screenY(27));}}
 @Test public void emptyAndOffCanvasFramesHaveNoInputArea(){for(OverlayCrop c:new OverlayCrop[]{OverlayCrop.of(300,400,0,0,0,0),OverlayCrop.of(300,400,400,500,600,700),OverlayCrop.of(0,0,0,0,20,20)}){assertTrue(c.empty);assertFalse(c.covers(0,0,0,0));assertEquals(1,c.width);assertEquals(1,c.height);}}
 @Test public void rightAnchoredWindowPreservesPhysicalPositionAcrossCrops(){
  int screen=1080,logicalX=800;
  for(OverlayCrop crop:new OverlayCrop[]{OverlayCrop.of(280,400,180,0,280,150),OverlayCrop.of(280,400,0,0,280,400)}){
   int x=crop.screenX(logicalX);
   assertEquals(x,screen-crop.width-OverlayCrop.rightOffset(screen,x,crop.width));
   assertEquals(0,OverlayCrop.rightOffset(screen,x,crop.width));
  }
 }
 @Test public void boundsAreClippedToTheLogicalViewport(){OverlayCrop c=OverlayCrop.of(100,200,-30,-20,130,250);assertEquals(0,c.left);assertEquals(0,c.top);assertEquals(100,c.width);assertEquals(200,c.height);}
 @Test public void animationUnionIsStableButNewActionAndViewportCanShrink(){OverlayCrop.Stable s=new OverlayCrop.Stable();s.update("head",156,230,100,10,156,160);OverlayCrop grown=s.update("head",156,230,90,20,156,150);assertEquals(90,grown.left);assertEquals(150,grown.height);OverlayCrop stable=s.update("head",156,230,110,30,156,140);assertEquals(grown.left,stable.left);assertEquals(grown.width,stable.width);OverlayCrop action=s.update("new-head",156,230,110,30,156,140);assertEquals(46,action.width);OverlayCrop resized=s.update("new-head",200,300,150,40,200,150);assertEquals(50,resized.width);}
 @Test public void rotatedTouchMappingMatchesTheOriginalLogicalCanvas(){
  for(int angle:new int[]{0,90,180,270}){int w=angle==90||angle==270?300:200,h=angle==90||angle==270?200:300;OverlayCrop c=OverlayCrop.of(w,h,20,30,w-10,h-10);
   float windowX=530-c.screenX(420),windowY=270-c.screenY(200);
   float[] after=PetRotation.logicalPoint(windowX+c.left,windowY+c.top,w,h,angle);
   float[] expected=angle==90?new float[]{70,190}:angle==180?new float[]{90,230}:angle==270?new float[]{130,110}:new float[]{110,70};
   assertArrayEquals(expected,after,0);
  }
 }
 @Test public void transientBlankFrameDoesNotCollapseAKnownDockWindow(){OverlayCrop.Stable s=new OverlayCrop.Stable();OverlayCrop before=s.update("head",150,200,40,20,150,180);OverlayCrop blank=s.update("head",150,200,0,0,0,0);assertFalse(blank.empty);assertEquals(before.width,blank.width);assertEquals(before.left,blank.left);}
 @Test public void newEmptyActionDoesNotReuseAnUnrelatedCrop(){OverlayCrop.Stable s=new OverlayCrop.Stable();s.update("old",150,200,40,20,150,180);assertTrue(s.update("new",150,200,0,0,0,0).empty);}
 @Test public void rotatingAnUnmeasuredDockLeavesRoomToDrawThenRecrops(){
  OverlayCrop.Stable stable=new OverlayCrop.Stable();
  stable.update("portrait",120,200,40,10,120,180);
  OverlayCrop unmeasured=stable.update("landscape",200,120,0,0,0,0);
  assertTrue(unmeasured.empty);
  OverlayCrop viewport=unmeasured.drawingViewport(200,120);
  assertEquals(200,viewport.width);assertEquals(120,viewport.height);
  assertEquals(0,viewport.left);assertEquals(0,viewport.top);
  OverlayCrop measured=stable.update("landscape",200,120,130,20,200,100);
  assertSame(measured,measured.drawingViewport(200,120));
  assertEquals(70,measured.width);assertEquals(80,measured.height);
 }
}

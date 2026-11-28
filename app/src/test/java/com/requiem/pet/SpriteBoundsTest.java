package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class SpriteBoundsTest {
    @org.junit.Test public void walkingUsesOneUnionAnchorForAllSwingingPoses(){
        float[] anchor=SpriteBounds.motionAnchor(new int[][]{{200,20,160},{200,35,180},{200,25,170}});
        org.junit.Assert.assertEquals(.1f,anchor[0],.0001f);org.junit.Assert.assertEquals(.9f,anchor[1],.0001f);
        org.junit.Assert.assertEquals(-12.8f,EdgeDock.contentOrigin(128,anchor[0]*128,anchor[1]*128,0,true),.0001f);
        org.junit.Assert.assertEquals(12.8f,EdgeDock.contentOrigin(128,anchor[0]*128,anchor[1]*128,1,true),.0001f);
    }
    @org.junit.Test public void normalizedClipAnchorHandlesUnevenFrameWidths(){
        float[] anchor=SpriteBounds.motionAnchor(new int[][]{{100,10,90},{101,11,91}});
        org.junit.Assert.assertEquals(.1f,anchor[0],.0001f);org.junit.Assert.assertEquals(91/101f,anchor[1],.0001f);
        float[] empty=SpriteBounds.motionAnchor(new int[0][]);org.junit.Assert.assertArrayEquals(new float[]{0,1},empty,0);
    }

    private void fill(int[] p,int w,int l,int t,int r,int b){for(int y=t;y<b;y++)for(int x=l;x<r;x++)p[y*w+x]=0xff7b6891;}
    @Test public void paddingAboveAndBesidePetDoesNotBecomeAnEmptyHeadCrop(){
        int[] p=new int[200*400];fill(p,200,120,310,180,390);
        assertArrayEquals(new int[]{120,310,180,390},SpriteBounds.occupied(200,400,p));
        assertArrayEquals(new int[]{120,310,180,361},SpriteBounds.head(200,400,p,false));
        assertArrayEquals(new int[]{120,310,180,332},SpriteBounds.head(200,400,p,true));
    }
    @Test public void headBoundsExcludeWideLowerBodyAndTrimUnusedColumns(){
        int[] p=new int[100*200];fill(p,100,40,20,60,60);fill(p,100,10,70,90,180);
        assertArrayEquals(new int[]{40,20,60,60},SpriteBounds.head(100,200,p,true));
    }
    @Test public void transparentOrBarelyVisibleAssetsDoNotReplaceVisiblePet(){
        int[] p=new int[16];assertNull(SpriteBounds.occupied(4,4,p));p[5]=0x10000000;assertNull(SpriteBounds.head(4,4,p,false));
        p[5]=0x11000000;assertArrayEquals(new int[]{1,1,2,2},SpriteBounds.head(4,4,p,false));
    }
    @Test public void alreadyCroppedLeftOrRightPeekHasUsefulContentInsteadOfCanvasPadding(){
        int[] left=new int[120*120],right=new int[120*120];fill(left,120,0,90,30,120);fill(right,120,90,0,120,30);
        assertArrayEquals(new int[]{0,90,30,120},SpriteBounds.occupied(120,120,left));
        assertArrayEquals(new int[]{90,0,120,30},SpriteBounds.occupied(120,120,right));
    }
    @Test public void sourceCropPreservesStandingScaleDespiteTransparentMargins(){
        int[] p=new int[200*400];fill(p,200,120,310,180,390);int[] head=SpriteBounds.head(200,400,p,false);
        float scale=EdgeDock.frameScale(128,140.8f,200,400);
        assertEquals(21.12f,(head[2]-head[0])*scale,.001f);
    }
    @Test public void edgeCropIgnoresWideBodyBelowTheVisibleWindow(){
        int[] p=new int[100*200];fill(p,100,40,10,60,40);fill(p,100,10,60,90,180);
        assertArrayEquals(new int[]{40,10,60,40},SpriteBounds.edge(100,200,p,30));
    }
    @Test public void rotatedContentIsAlignedUsingActualOpaquePixelsForBothSides(){
        int[] p=new int[100*100];fill(p,100,15,40,75,60);fill(p,100,55,15,75,60);
        int[] crop=SpriteBounds.occupied(100,100,p);
        for(int side=0;side<2;side++){
            float[] b=SpriteBounds.rotated(100,p,crop,EdgeDock.headTilt(side),1000);
            assertTrue(Float.isFinite(b[0]));assertTrue(b[2]>b[0]);
            float origin=EdgeDock.contentOrigin(102,b[0],b[2],side,true);
            assertEquals(side==0?0:102,origin+b[side==0?0:2],.0001f);
            double angle=Math.toRadians(EdgeDock.headTilt(side));float radius=(float)((Math.cos(angle)+Math.abs(Math.sin(angle)))/2);
            float min=Float.POSITIVE_INFINITY,max=Float.NEGATIVE_INFINITY;
            for(int y=crop[1];y<crop[3];y++)for(int x=crop[0];x<crop[2];x++)if((p[y*100+x]>>>24)>16){
                float rx=(float)(Math.cos(angle)*(x+.5-(crop[0]+crop[2])/2f)-Math.sin(angle)*(y+.5-(crop[1]+crop[3])/2f));
                min=Math.min(min,origin+rx-radius);max=Math.max(max,origin+rx+radius);
            }
            assertEquals(side==0?0:102,side==0?min:max,.0001f);
        }
    }
    @Test public void disconnectedContentCannotLeaveTheClippedWindowCompletelyEmpty(){
        int[] p=new int[101];p[0]=p[100]=0xffaabbcc;
        float[] b=SpriteBounds.rotated(1,p,new int[]{0,0,1,101},0,1);
        assertTrue(Float.isFinite(b[0]));assertTrue(Float.isFinite(b[2]));
        assertEquals(-50,(b[1]+b[3])/2,.0001f);
    }
    @Test public void rotatedPixelClippingDoesNotLeaveGapFromInvisibleCorners(){
        int[] p={0xffaabbcc};float[] b=SpriteBounds.rotated(1,p,new int[]{0,0,1,1},18,.1f);
        float half=(float)((.5+.05*Math.sin(Math.toRadians(18)))/Math.cos(Math.toRadians(18)));
        assertEquals(-half,b[0],.00001f);assertEquals(half,b[2],.00001f);
    }
}

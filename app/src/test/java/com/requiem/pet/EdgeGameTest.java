package com.requiem.pet;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class EdgeGameTest {
    @Test public void compactWindowsAreSmallAndFullModeRetainsTheOriginalSize() {
        assertEquals(128, EdgeDock.width(128, "full")); assertEquals(141, EdgeDock.height(128, "full"));
        assertEquals(102, EdgeDock.width(128, "head")); assertEquals(102, EdgeDock.height(128, "head"));
        assertEquals(24, EdgeDock.width(128, "tab")); assertEquals(48, EdgeDock.height(128, "tab"));
        assertEquals(58, EdgeDock.width(72, "head")); assertEquals(160, EdgeDock.width(200, "head"));
        try { EdgeDock.mode("invalid"); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void speakingExposesTheFullHeadAndDismissalRestoresExactlyHalf() {
        int full = 128;
        assertEquals(51, EdgeDock.visibleWidth(full, "head", false));
        assertEquals(51, EdgeDock.visibleWidth(full, "head", true));
        assertEquals(51, EdgeDock.visibleWidth(full, "head", false));
        assertEquals(102, EdgeDock.height(full, "head"));
        assertTrue(EdgeDock.visibleWidth(full, "head", true) < EdgeDock.width(full, "full"));
        assertEquals(24, EdgeDock.visibleWidth(full, "tab", true));
        assertEquals(128, EdgeDock.visibleWidth(full, "full", false));
    }
    @Test public void leftAndRightPeekRevealTheInnerHalfWithoutMovingVertically() {
        int head = 58, half = 29, screen = 390;
        assertEquals(-29, EdgeDock.headOffset(half, head, 0));
        assertEquals(0, EdgeDock.headOffset(half, head, 1));
        assertEquals(0, EdgeDock.headOffset(head, head, 0));
        assertEquals(0, EdgeDock.headOffset(head, head, 1));
        assertEquals(0, EdgeDock.x(0, half, screen)); assertEquals(361, EdgeDock.x(1, half, screen));
        assertEquals(332, EdgeDock.x(1, head, screen));
        assertEquals(100, EdgeDock.y(100, head, 844));
    }
    @Test public void headCropRetainsStandingFrameScaleInsteadOfFittingIntoHalfWidth() {
        assertEquals(18f,EdgeDock.headTilt(0),0);assertEquals(-18f,EdgeDock.headTilt(1),0);
        float scale=EdgeDock.frameScale(128,140.8f,200,220);
        assertEquals(.64f,scale,.00001f);assertEquals(102.4f,160*scale,.00001f);
        assertEquals(.64f,EdgeDock.frameScale(128,211.2f,200,330),.00001f);
        assertEquals(1.6f,EdgeDock.frameScale(320,352,200,220),.00001f);
    }
    @Test public void resizingAndRotationKeepBothPeekWidthsDockedAndOnScreen() {
        for (int size : new int[]{72, 128, 200}) for (boolean speaking : new boolean[]{false, true}) {
            int width = EdgeDock.visibleWidth(size, "head", speaking), height = EdgeDock.height(size, "head");
            for (int screen : new int[]{390, 844}) {
                int right = EdgeDock.x(1, width, screen); assertEquals(screen, right + width);
                assertTrue(width <= height);
                assertEquals(height, EdgeDock.width(size, "head"));
            }
        }
    }
    @Test public void docksRemainAtTheChosenEdgeAfterRotationOrResizing() {
        assertEquals(0, EdgeDock.x(0, 58, 390)); assertEquals(332, EdgeDock.x(1, 58, 390));
        assertEquals(786, EdgeDock.x(1, 58, 844)); assertEquals(820, EdgeDock.x(1, 24, 844));
        assertEquals(0, EdgeDock.x(1, 200, 100));
        assertEquals(0, EdgeDock.side(0, 128, 390)); assertEquals(1, EdgeDock.side(262, 128, 390));
    }
    @Test public void rotatingPreservesRelativeHeightAndRoundTripsWithoutDrifting() {
        int portraitHeight = 844, landscapeHeight = 390, head = 58;
        int middle = EdgeDock.reflow(393, portraitHeight, head, landscapeHeight, head);
        assertEquals(166, middle); assertEquals(393, EdgeDock.reflow(middle, landscapeHeight, head, portraitHeight, head));
        assertEquals(0, EdgeDock.reflow(0, portraitHeight, head, landscapeHeight, head));
        assertEquals(332, EdgeDock.reflow(786, portraitHeight, head, landscapeHeight, head));
        assertEquals(0, EdgeDock.reflow(50, 100, 200, 390, head));
    }
    @Test public void fullCharactersKeepTheirRelativeHorizontalPositionAndStayVisible() {
        assertEquals(262, EdgeDock.reflow(716, 844, 128, 390, 128));
        assertEquals(0, EdgeDock.y(-20, 141, 390)); assertEquals(249, EdgeDock.y(800, 141, 390));
    }
    @Test public void captureSizesFollowGameRotationWithoutChangingTheScaleOrRecreatingSameSize() {
        CaptureSize portrait = CaptureSize.of(1080, 2400), landscape = CaptureSize.of(2400, 1080);
        assertEquals(576, portrait.width); assertEquals(1280, portrait.height);
        assertEquals(1280, landscape.width); assertEquals(576, landscape.height);
        assertTrue(landscape.same(1280, 576)); assertFalse(landscape.same(portrait.width, portrait.height));
        CaptureSize small = CaptureSize.of(800, 600); assertTrue(small.same(800, 600));
        try { CaptureSize.of(0, 100); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void onlyNearlyBlackSharedFramesUseTheUnreadableFallback() {
        int[] colors = new int[32 * 48];
        assertTrue(ScreenChangePolicy.blank(new ScreenChangePolicy.Signature(720, 1280, colors)));
        Arrays.fill(colors, 0x141414); assertFalse(ScreenChangePolicy.blank(new ScreenChangePolicy.Signature(720, 1280, colors)));
        Arrays.fill(colors, 0); Arrays.fill(colors, 32 * 10, 32 * 20, 0xffffff);
        assertFalse(ScreenChangePolicy.blank(new ScreenChangePolicy.Signature(720, 1280, colors)));
        Arrays.fill(colors, ScreenChangePolicy.MASKED); assertFalse(ScreenChangePolicy.blank(new ScreenChangePolicy.Signature(720, 1280, colors)));
    }
    private ProactiveStatus.Input ready() {
        ProactiveStatus.Input in = new ProactiveStatus.Input();
        in.enabled = in.configured = in.running = in.unlocked = in.watching = in.casual = in.hasTopic = true;
        in.hour = 12; in.now = 10000; in.screenAt = 12000; in.casualAt = 15000;
        return in;
    }
    @Test public void anUnavailableGameFrameDoesNotBlockEnabledTextOnlyConversation() {
        ProactiveStatus.Input in = ready(); in.frameReady = false;
        ProactiveStatus status = ProactiveStatus.evaluate(in);
        assertEquals("waiting", status.state); assertEquals(15000, status.nextAt); assertTrue(status.message.contains("文字闲聊"));
        in.casual = false; assertEquals("frame", ProactiveStatus.evaluate(in).state);
    }
    @Test public void aBlackGameFrameCannotTriggerRepeatedVisualRequestsOrBypassIgnoredChatPauses() {
        ProactiveStatus.Input in = ready(); in.frameReady = in.unreadable = in.changed = true;
        assertEquals(15000, ProactiveStatus.evaluate(in).nextAt);
        in.waitingReply = true; assertEquals("reply", ProactiveStatus.evaluate(in).state);
        in.casual = false; assertEquals("blank", ProactiveStatus.evaluate(in).state);
    }
    @Test public void directionalArtworkDoesNotChangeWhenSpeaking() {
        assertEquals("edge_left",EdgeDock.action(0));assertEquals("edge_right",EdgeDock.action(1));
        assertEquals(256,EdgeDock.width(320,"head"));assertEquals(128,EdgeDock.visibleWidth(320,"head",false));
    }
    @Test public void speakingPixelsMeetPhysicalLeftAndRightEdgesDespiteCanvasPadding(){
        float viewport=102,screen=390,left=40,right=61;
        float origin=EdgeDock.contentOrigin(viewport,left,right,0,true);
        assertEquals(0,origin+left,.0001f);
        origin=EdgeDock.contentOrigin(viewport,left,right,1,true);
        assertEquals(screen,screen-viewport+origin+right,.0001f);
        assertEquals(right-left,(origin+right)-(origin+left),.0001f);
    }
    @Test public void idleContentCenterIsAtTheScreenEdgeSoOnlyInnerHalfShows(){
        for(float[] range:new float[][]{{0,102},{40,61},{-18,45}}){
            float center=(range[0]+range[1])/2;
            assertEquals(0,EdgeDock.contentOrigin(51,range[0],range[1],0,false)+center,.0001f);
            assertEquals(390,339+EdgeDock.contentOrigin(51,range[0],range[1],1,false)+center,.0001f);
        }
    }
    @Test public void droppingInMiddleNeverForcesEitherScreenEdge(){
        for(int x:new int[]{25,80,131,180,237})assertEquals(-1,EdgeDock.snapSide(x,128,390,24));
        assertEquals(-1,EdgeDock.snapSide(500,384,1080,72));
    }
    @Test public void onlyNearbyLeftOrRightDropsSnapWithAnInclusiveThreshold(){
        assertEquals(0,EdgeDock.snapSide(0,128,390,24));assertEquals(0,EdgeDock.snapSide(24,128,390,24));
        assertEquals(1,EdgeDock.snapSide(238,128,390,24));assertEquals(1,EdgeDock.snapSide(262,128,390,24));
        assertEquals(1,EdgeDock.snapSide(640,384,1080,72));
    }
    @Test public void edgeClicksRevealHalfThenFullWithoutBubbleChangingGeometry(){
        assertEquals("half",EdgeDock.nextStage("head"));assertEquals("full",EdgeDock.nextStage("half"));assertEquals("full",EdgeDock.nextStage("full"));
        assertEquals(128,EdgeDock.width(128,"half"));assertEquals(141,EdgeDock.height(128,"half"));
        assertEquals(EdgeDock.visibleWidth(128,"half",false),EdgeDock.visibleWidth(128,"half",true));
        assertEquals(EdgeDock.visibleWidth(128,"head",false),EdgeDock.visibleWidth(128,"head",true));
    }
    @Test public void bothDockStagesUseDirectionalArtInsteadOfIdleOrTouch(){
        for(String stage:new String[]{"head","half"}){
            assertTrue(EdgeDock.usesEdgeArtwork(stage));
            assertEquals("edge_left",EdgeDock.displayAction(stage,0,"idle"));
            assertEquals("edge_right",EdgeDock.displayAction(stage,1,"touch"));
        }
        assertEquals("touch",EdgeDock.displayAction("full",0,"touch"));
        assertFalse(EdgeDock.usesEdgeArtwork("full"));
        assertFalse(EdgeDock.usesEdgeArtwork("tab"));
    }
    @Test public void speechRequiresAtLeastHalfBodyAndNeverCollapsesAnOpenBody(){
        assertEquals("half",EdgeDock.bubbleStage("head",false));assertEquals("half",EdgeDock.bubbleStage("half",false));
        assertEquals("full",EdgeDock.bubbleStage("full",false));assertEquals("full",EdgeDock.bubbleStage("tab",false));
    }
    @org.junit.Test public void dragReleaseRequiresCloseApproachToEitherEdge(){
        int zone=EdgeDock.DRAG_SNAP_DISTANCE_DP;
        assertEquals(6,zone);
        assertEquals(-1,EdgeDock.snapSide(24,128,390,zone));
        assertEquals(-1,EdgeDock.snapSide(238,128,390,zone));
        assertEquals(-1,EdgeDock.snapSide(7,128,390,zone));
        assertEquals(-1,EdgeDock.snapSide(255,128,390,zone));
        assertEquals(0,EdgeDock.snapSide(6,128,390,zone));
        assertEquals(1,EdgeDock.snapSide(256,128,390,zone));
        assertEquals(0,EdgeDock.snapSide(0,128,390,zone));
        assertEquals(1,EdgeDock.snapSide(262,128,390,zone));
    }
    @org.junit.Test public void closeApproachZoneUsesTheSameDensityAsCoordinates(){
        int scale=3,zone=EdgeDock.DRAG_SNAP_DISTANCE_DP*scale;
        assertEquals(-1,EdgeDock.snapSide(7*scale,128*scale,390*scale,zone));
        assertEquals(0,EdgeDock.snapSide(6*scale,128*scale,390*scale,zone));
        assertEquals(1,EdgeDock.snapSide(256*scale,128*scale,390*scale,zone));
    }
    @Test public void transparentRightPaddingDoesNotTriggerEarlyDock(){
        // A 200px overlay has visible art only between 50 and 150.
        assertEquals(-1,EdgeDock.snapContentSide(190,50,150,400,6));
        assertEquals(-1,EdgeDock.snapContentSide(200,50,150,400,6));
        assertEquals(-1,EdgeDock.snapContentSide(243,50,150,400,6));
        assertEquals(1,EdgeDock.snapContentSide(244,50,150,400,6));
        assertEquals(1,EdgeDock.snapContentSide(250,50,150,400,6));
    }
    @Test public void transparentLeftPaddingDoesNotTriggerEarlyDock(){
        assertEquals(-1,EdgeDock.snapContentSide(0,50,150,400,6));
        assertEquals(-1,EdgeDock.snapContentSide(-43,50,150,400,6));
        assertEquals(0,EdgeDock.snapContentSide(-44,50,150,400,6));
        assertEquals(0,EdgeDock.snapContentSide(-50,50,150,400,6));
    }
    @Test public void freeWindowCanMovePaddingOffscreenWithoutClippingTheCharacter(){
        assertEquals(240,EdgeDock.clampContentX(240,50,150,400));
        assertEquals(250,EdgeDock.clampContentX(300,50,150,400));
        assertEquals(-50,EdgeDock.clampContentX(-80,50,150,400));
        assertEquals(-50,EdgeDock.contentX(0,50,150,400));
        assertEquals(250,EdgeDock.contentX(1,50,150,400));
    }
    @Test public void unpaddedContentRetainsWindowBasedLimits(){
        assertEquals(0,EdgeDock.clampContentX(-50,0,200,400));
        assertEquals(200,EdgeDock.clampContentX(250,0,200,400));
        assertEquals(-1,EdgeDock.snapContentSide(190,0,200,400,6));
        assertEquals(1,EdgeDock.snapContentSide(194,0,200,400,6));
    }
    @Test public void changedPoseCannotLeaveTheBodyCompletelyOffscreen(){
        // A narrow drag pose allowed x=-150; the next pose now occupies 20..90.
        assertEquals(-20,EdgeDock.recoverContentX(-150,20,90,400,16));
        assertEquals(310,EdgeDock.recoverContentX(380,40,90,400,16));
    }
    @Test public void visibleBodyNearTheEdgeIsNotNeedlesslyMoved(){
        assertEquals(240,EdgeDock.recoverContentX(240,50,150,400,16));
        assertEquals(-50,EdgeDock.recoverContentX(-50,50,150,400,16));
    }
    @Test public void tinyUntouchableSliverIsRecoveredButBlankFramesAreIgnored(){
        assertEquals(-20,EdgeDock.recoverContentX(-85,20,90,400,16));
        assertEquals(-85,EdgeDock.recoverContentX(-85,0,0,400,16));
    }
    @Test public void proactiveBubblesPreserveEveryDockStage(){
        for(String stage:new String[]{"head","half","tab","full"})
            assertEquals(stage,EdgeDock.bubbleStage(stage,true));
    }

    @Test public void characterActionsDoNotRenderAsDedicatedDockArtwork(){
        assertTrue(EdgeDock.dedicatedArtwork("edge_left"));
        assertTrue(EdgeDock.dedicatedArtwork("edge_right"));
        assertFalse(EdgeDock.dedicatedArtwork("custom_0123456789abcdef"));
        assertFalse(EdgeDock.dedicatedArtwork("touch"));
    }
    @Test public void speechTemporarilyRevealsTheHalfBodyAndKeepsManualStages(){
        assertEquals("head",EdgeDock.displayedStage("head",false,true));
        assertEquals("half",EdgeDock.displayedStage("head",true,true));
        assertEquals("head",EdgeDock.displayedStage("head",false,true));
        for(String stage:new String[]{"half","tab","full"}){
            assertEquals(stage,EdgeDock.displayedStage(stage,true,true));
            assertEquals(stage,EdgeDock.displayedStage(stage,false,true));
        }
    }

    @Test public void speakingRevealsAuthoredEdgeArtworkWithoutUsingTheReplyBody(){
        assertEquals("head",EdgeDock.displayedStage("head",true,false));
        String stage=EdgeDock.displayedStage("head",true,true);
        assertEquals("edge_left",EdgeDock.displayAction(stage,0,"custom_0123456789abcdef"));
        assertEquals("edge_right",EdgeDock.displayAction(stage,1,"custom_0123456789abcdef"));
        float width=70,viewport=128;
        assertEquals(0,EdgeDock.contentOrigin(viewport,0,width,0,true),0);
        assertEquals(viewport-width,EdgeDock.contentOrigin(viewport,0,width,1,true),0);
    }
    @Test public void peekUsesTheSameClipAnchorAsTheSourceCropChanges(){
        float[] anchor={0.2f,0.8f};
        for(int side:new int[]{0,1}){
            float first=EdgeDock.peekArtworkX(128,20,100,1.25f,anchor,side);
            float narrower=EdgeDock.peekArtworkX(128,30,100,1.25f,anchor,side);
            assertEquals(first+12.5f,narrower,0.001f);
        }
    }
    @Test public void revealEndsAtTheScreenEdgeEvenWhenTheCurrentFrameIsNarrower(){
        float viewport=128;
        for(int side:new int[]{0,1})for(float bodyWidth:new float[]{37.5f,75f}){
            float peekX=side==0?-14:viewport-10;
            assertEquals(peekX,EdgeDock.revealArtworkX(viewport,peekX,0,bodyWidth,0,25,side,0),0);
            float end=EdgeDock.revealArtworkX(viewport,peekX,0,bodyWidth,0,bodyWidth,side,1);
            assertEquals(side==0?0:viewport,side==0?end:end+bodyWidth,0);
        }
    }
    @Test public void rightRevealStartsAtTheActualPeekPositionWhenTheFrameIsNarrow(){
        float peekX=105;
        float start=EdgeDock.revealArtworkX(128,peekX,0,60,0,18,1,0);
        assertEquals(peekX,start,0);
        float next=EdgeDock.revealArtworkX(128,peekX,0,60,0,18,1,0.01f);
        assertTrue(Math.abs(next-start)<1);
    }
    @Test public void visiblePixelsReachBothScreenEdgesDuringReveal(){
        for(int side:new int[]{0,1}){
            float x=EdgeDock.keepVisibleAtEdge(40,128,12,70,side);
            if(side==0)assertTrue(x+12<=0);
            else assertTrue(x+70>=128);
        }
        assertEquals(90,EdgeDock.keepVisibleAtEdge(90,128,12,70,1),0);
    }
    @Test public void revealStartsAtThePeekPoseAndGlidesToTheAuthoredPose(){
        assertEquals(0,EdgeDock.revealProgress(-5),0);
        assertEquals(0,EdgeDock.revealProgress(0),0);
        assertEquals(0.5f,EdgeDock.revealProgress(90),0);
        assertEquals(1,EdgeDock.revealProgress(180),0);
        assertEquals(1,EdgeDock.revealProgress(200),0);
        assertTrue(EdgeDock.revealProgress(45)<0.25f);
        assertTrue(EdgeDock.revealProgress(135)>0.75f);
        assertEquals(63,EdgeDock.blend(40,86,EdgeDock.revealProgress(90)),0);
    }
}

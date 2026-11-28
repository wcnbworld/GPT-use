package com.requiem.pet;

/** Pixel-independent docking geometry. Compact modes use genuinely small windows, not transparent blockers. */
public final class EdgeDock {
    /** Small release-only magnetic zone; do not pull in a visibly distant dragged pet. */
    public static final int DRAG_SNAP_DISTANCE_DP=6;
    public static String mode(String value) {
        if (!"full".equals(value) && !"head".equals(value) && !"tab".equals(value) && !"half".equals(value)) throw new IllegalArgumentException("贴边显示模式无效");
        return value;
    }
    public static int width(int full, String mode) {
        mode(mode); return "tab".equals(mode) ? 24 : "head".equals(mode) ? Math.max(1, Math.round(full * .8f)) : full;
    }
    public static int height(int full, String mode) {
        return "tab".equals(mode) ? 48 : "head".equals(mode) ? width(full, mode) : Math.round(full * 1.1f);
    }
    public static int visibleWidth(int full, String mode, boolean speaking) {
        int width = width(full, mode);
        return "head".equals(mode) ? Math.max(1, (width + 1) / 2) : width;
    }
    public static String bubbleStage(String stage,boolean proactive){
        if(proactive)return stage;
        return "head".equals(stage)||"half".equals(stage)?"half":"full";
    }
    static String displayedStage(String stage,boolean replying,boolean hasEdgeArtwork){
        return replying&&hasEdgeArtwork&&"head".equals(stage)?"half":stage;
    }
    public static String nextStage(String stage){return "head".equals(stage)?"half":"full";}
    public static int headOffset(int visibleWidth, int headSize, int side) { return side == 0 ? visibleWidth - headSize : 0; }
    /** Origin of actual visible pixels, not the transparent window. */
    public static float contentOrigin(float viewport,float left,float right,int side,boolean speaking) {
        if(speaking)return side==0?-left:viewport-right;
        float center=(left+right)/2;return side==0?-center:viewport-center;
    }
    static final long REVEAL_MS=180;
    static float revealProgress(long elapsed){
        float progress=Math.max(0f,Math.min(1f,elapsed/(float)REVEAL_MS));
        return progress*progress*(3-2*progress);
    }
    static float blend(float start,float end,float progress){return start+(end-start)*progress;}

    static float peekArtworkX(float viewport,int contentLeft,int frameWidth,float scale,float[] anchor,int side){
        float width=frameWidth*scale;
        return contentOrigin(viewport,anchor[0]*width,anchor[1]*width,side,false)+contentLeft*scale;
    }

    static float revealArtworkX(float viewport,float peekX,float offsetFromPeek,float bodyWidth,
                                float offsetFromBody,float currentWidth,int side,float progress){
        float bodyX=contentOrigin(viewport,0,bodyWidth,side,true);
        return blend(peekX+offsetFromPeek,bodyX+offsetFromBody,progress);
    }
    static float keepVisibleAtEdge(float x,float viewport,float visibleLeft,float visibleRight,int side){
        float outsideDistance=side==0?x+visibleLeft:viewport-(x+visibleRight);
        float correction=Math.max(0,outsideDistance);
        return x+(side==0?-correction:correction);
    }
    public static int snapSide(int x,int width,int screen,int threshold){
        int left=Math.max(0,x),right=Math.max(0,screen-x-width);
        if(Math.min(left,right)>Math.max(0,threshold))return -1;
        return left==right?side(x,width,screen):left<right?0:1;
    }
    /** Distances are measured from rendered content, not the transparent overlay rectangle. */
    public static int snapContentSide(int x,int left,int right,int screen,int threshold){
        return snapSide(x+left,Math.max(1,right-left),screen,threshold);
    }
    public static int clampContentX(int x,int left,int right,int screen){
        int min=-left,max=Math.max(min,screen-right);
        return Math.max(min,Math.min(max,x));
    }
    /** Correct only a genuinely lost/untouchable body after a material or pose switch. */
    public static int recoverContentX(int x,int left,int right,int screen,int minimumVisible){
        int width=right-left;if(width<=0||screen<=0)return x;
        int required=Math.min(width,Math.min(screen,Math.max(1,minimumVisible)));
        int overlap=Math.max(0,Math.min(screen,x+right)-Math.max(0,x+left));
        return overlap>=required?x:clampContentX(x,left,right,screen);
    }
    public static int contentX(int side,int left,int right,int screen){return side==0?-left:screen-right;}
    public static float headTilt(int side) { return side == 0 ? 18f : -18f; }
    /** Use standing-body dimensions even while the visible window is cropped. */
    public static float frameScale(float bodyWidth,float bodyHeight,int imageWidth,int imageHeight) {
        return Math.min(bodyWidth/imageWidth,bodyHeight/imageHeight);
    }
    public static boolean usesEdgeArtwork(String stage){return "head".equals(stage)||"half".equals(stage);}
    public static String displayAction(String stage,int side,String bodyAction){return usesEdgeArtwork(stage)?action(side):bodyAction;}
    static boolean dedicatedArtwork(String action){return action(0).equals(action)||action(1).equals(action);}
    public static String action(int side) { return side==0?"edge_left":"edge_right"; }
    public static int side(int x, int width, int screenWidth) { return x + width / 2 < screenWidth / 2 ? 0 : 1; }
    public static int x(int side, int width, int screenWidth) { return side == 0 ? 0 : Math.max(0, screenWidth - width); }
    public static int reflow(int coordinate, int oldScreen, int oldWindow, int screen, int window) {
        int oldRange = Math.max(0, oldScreen - oldWindow), range = Math.max(0, screen - window);
        if (oldRange == 0) return 0;
        return Math.max(0, Math.min(range, Math.round(Math.max(0, Math.min(oldRange, coordinate)) * (float) range / oldRange)));
    }
    public static int y(int y, int height, int screenHeight) { return Math.max(0, Math.min(y, Math.max(0, screenHeight - height))); }
}

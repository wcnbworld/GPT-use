package com.requiem.pet;

/** Actual window crop; canvas offset preserves the logical character position and touch coordinates. */
final class OverlayCrop {
 final int left,top,width,height;final boolean empty;
 private OverlayCrop(int l,int t,int w,int h,boolean e){left=l;top=t;width=w;height=h;empty=e;}
 static OverlayCrop of(int width,int height,int left,int top,int right,int bottom){
  int l=Math.max(0,Math.min(width,left)),t=Math.max(0,Math.min(height,top)),r=Math.max(l,Math.min(width,right)),b=Math.max(t,Math.min(height,bottom));
  if(width<1||height<1||r<=l||b<=t)return new OverlayCrop(0,0,1,1,true);
  return new OverlayCrop(l,t,r-l,b-t,false);
 }
 // A blank measurement must leave enough room for the next draw to report artwork.
 OverlayCrop drawingViewport(int width,int height){return empty?of(width,height,0,0,width,height):this;}
 // Match the logical canvas to the measured surface's actual screen origin.
 // Negative offsets are valid when an old larger surface remains after shrinking.
 static OverlayCrop measuredViewportAt(int logicalX,int logicalY,int actualX,int actualY,int width,int height){
  if(width<1||height<1)throw new IllegalArgumentException("窗口尚未测量");
  return new OverlayCrop(actualX-logicalX,actualY-logicalY,width,height,false);
 }
 static int rightOffset(int screenWidth,int x,int width){return screenWidth-x-width;}
 int screenX(int logicalX){return logicalX+left;}int screenY(int logicalY){return logicalY+top;}
 boolean covers(int logicalX,int logicalY,int screenX,int screenY){return !empty&&screenX>=screenX(logicalX)&&screenX<screenX(logicalX)+width&&screenY>=screenY(logicalY)&&screenY<screenY(logicalY)+height;}
 static final class Stable {
  private String key="";private int width,height,l,t,r,b;private boolean occupied;
  OverlayCrop update(String nextKey,int w,int h,int left,int top,int right,int bottom){
   if(!key.equals(nextKey)||width!=w||height!=h){key=nextKey;width=w;height=h;occupied=false;}
   OverlayCrop next=of(w,h,left,top,right,bottom);if(next.empty)return occupied?of(w,h,l,t,r,b):next;
   if(!occupied){l=next.left;t=next.top;r=l+next.width;b=t+next.height;occupied=true;}else{l=Math.min(l,next.left);t=Math.min(t,next.top);r=Math.max(r,next.left+next.width);b=Math.max(b,next.top+next.height);}
   return of(w,h,l,t,r,b);
  }
 }
}

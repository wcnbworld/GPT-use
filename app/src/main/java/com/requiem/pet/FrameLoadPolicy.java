package com.requiem.pet;
final class FrameLoadPolicy {
 static long cacheBytes(long heap){return Math.max(4L*1024*1024,Math.min(48L*1024*1024,heap/8));}
 static boolean staged(boolean edge,boolean complete,boolean largeSheet){return !largeSheet&&(edge||!complete);}
 static boolean staged(boolean edge,boolean complete,boolean largeSheet,boolean gif){return !gif&&staged(edge,complete,largeSheet);}
 static int initialLimit(boolean gif){return gif?Integer.MAX_VALUE:8;}
 static boolean wholeGifReady(int metadataFrames,int decoded){return metadataFrames==0||metadataFrames==decoded;}
 static boolean partial(boolean initial,int expected,int loaded,boolean gif){return !gif&&initial&&expected>8&&loaded<expected;}
 static boolean largeSheet(long bytes,int count){return count>8&&bytes>=4L*1024*1024;}
 static boolean cacheable(boolean complete,boolean authored,int frames){return complete&&authored&&frames>0;}
 static boolean warm(int index,long used,long next){return index<4&&next>=0&&used+next<=4L*1024*1024;}
}

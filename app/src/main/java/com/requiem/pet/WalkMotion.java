package com.requiem.pet;
/** Smooth translation independent of the authored sprite frame rate. */
final class WalkMotion {
 static final int TICK_MS=33;
 private long previous=-1;private long remainder;
 void reset(){previous=-1;remainder=0;}
 int advance(long now,int remaining,int pixelsPerSecond){
  if(previous<0){previous=now;return 0;}
  long elapsed=Math.max(0,Math.min(100,now-previous));previous=now;
  remainder+=elapsed*Math.max(0,pixelsPerSecond);
  int distance=(int)Math.min(Math.abs((long)remaining),remainder/1000);
  remainder-=distance*1000L;return Integer.signum(remaining)*distance;
 }
}

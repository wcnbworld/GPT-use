package com.requiem.pet;

import java.util.Random;

/** One short natural blink after a random rest; interruption always returns to open eyes. */
final class BlinkTiming {
 private static final int[] DELAYS={35,30,45,35,35,40};
 private final Random random;
 private long next=-1,start=-1;
 BlinkTiming(Random random){this.random=random;}
 void reset(){next=start=-1;}
 int frame(long now,boolean eligible){
  if(!eligible){reset();return -1;}
  if(next<0){next=now+3500+random.nextInt(4001);return -1;}
  if(start<0){if(now<next)return -1;start=now;}
  long age=Math.max(0,now-start);
  for(int i=0;i<DELAYS.length;i++){if(age<DELAYS[i])return i;age-=DELAYS[i];}
  start=-1;next=now+3500+random.nextInt(4001);return -1;
 }
 long delay(long now){
  if(next<0)return Long.MAX_VALUE;
  if(start<0)return Math.max(16,next-now);
  long age=Math.max(0,now-start);
  for(int duration:DELAYS){if(age<duration)return Math.max(16,duration-age);age-=duration;}
  return 16;
 }
}

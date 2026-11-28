package com.requiem.pet;
/** Variable GIF frame intervals; sprite sheets retain their configured FPS. */
final class FrameTiming {
 static long duration(int[] delays,int available){long sum=0;for(int i=0;i<Math.min(available,delays.length);i++)sum+=delays[i];return sum;}
 static int index(long now,long start,int[] delays,int available,boolean loading,boolean reduced){
  int n=Math.min(available,delays.length);if(n<=1||reduced)return 0;long cycle=duration(delays,n),at=Math.max(0,now-start);if(cycle<=0)return 0;
  if(loading&&at>=cycle)return n-1;at%=cycle;for(int i=0;i<n;i++){if(at<delays[i])return i;at-=delays[i];}return n-1;
 }
 static long delay(long now,long start,int[] delays,int available,boolean loading){
  int n=Math.min(available,delays.length);long cycle=duration(delays,n),at=Math.max(0,now-start);if(n==0||cycle<=0)return 100;
  if(loading&&at>=cycle)return 100;at%=cycle;for(int i=0;i<n;i++){if(at<delays[i])return Math.max(16,delays[i]-at);at-=delays[i];}return 100;
 }
 static long resume(long now,long start,int[] delays,int available){long last=duration(delays,Math.max(0,available-1));return now-Math.min(Math.max(0,now-start),last);}
}

package com.requiem.pet;
/** A monotonic deadline translated once for Android's notification chronometer. */
final class CountdownNotice {
 final long remaining,when;final boolean running;
 private CountdownNotice(long left,long wall){remaining=left;running=left>0;when=wall+left;}
 static CountdownNotice at(long deadline,long elapsed,long wall){return new CountdownNotice(deadline<=0?0:Math.max(0,deadline-elapsed),wall);}
 static boolean same(long current,long requested,long due){return due>0&&current==requested;}
 static boolean sameBoot(int saved,int current){return saved<0||current<0||saved==current;}
}

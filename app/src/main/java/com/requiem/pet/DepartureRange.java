package com.requiem.pet;
/** One-time upgrade of the previous 300m setting; subsequent explicit values stay unchanged. */
final class DepartureRange {
 static final int DEFAULT=100,MIN=100,MAX=2000;
 static boolean valid(int meters){return meters>=MIN&&meters<=MAX;}
 static int resolveStored(int saved,boolean exists,boolean upgraded){return resolve(saved,exists||upgraded);}
 static int resolve(int saved,boolean upgraded){int value=!upgraded&&saved==300?DEFAULT:saved;return Math.max(MIN,Math.min(MAX,value));}
}

package com.requiem.pet;
/** Free animations use the v163 direct window; only stationary docks need a crop parent. */
final class OverlayWindowMode {
 static boolean cropped(String mode){return "head".equals(mode)||"half".equals(mode)||"tab".equals(mode);}
}

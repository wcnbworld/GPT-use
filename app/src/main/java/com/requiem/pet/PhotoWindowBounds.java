package com.requiem.pet;
/** Clamp the complete floating panel to the usable screen, including small landscape displays. */
final class PhotoWindowBounds {
    static int clamp(int value,int screen,int panel){return Math.max(0,Math.min(value,Math.max(0,screen-panel)));}
}

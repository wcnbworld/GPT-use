package com.requiem.pet;
/** Composer size only; WindowManager BOTTOM gravity owns IME-aware positioning. */
final class FloatingComposeLayout {
    static int[] panel(int screenWidth,int screenHeight,int availableHeight,int preferredWidth,int composerHeight,int minimumHistory,int sideGap){
        int desired=Math.max(composerHeight+minimumHistory,(int)((long)screenHeight*2/3));
        return size(screenWidth,availableHeight,preferredWidth,desired,sideGap);
    }
    static int[] size(int screenWidth,int availableHeight,int preferredWidth,int preferredHeight,int sideGap){
        return new int[]{Math.max(1,Math.min(preferredWidth,screenWidth-2*sideGap)),
            Math.max(1,Math.min(preferredHeight,availableHeight))};
    }
}

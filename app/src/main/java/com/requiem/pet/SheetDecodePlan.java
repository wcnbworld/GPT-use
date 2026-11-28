package com.requiem.pet;

/** Keep cells at display resolution; reserve heap for both the sheet and copied frames. */
final class SheetDecodePlan {
    static long sheetBudget(long heapBytes) {
        return Math.max(4L*1024*1024, Math.min(96L*1024*1024, heapBytes/3));
    }
    static int displayPixels(int size, String pack, float density) {
        return Math.max(1, (int)Math.ceil(Math.max(size, Appearance.height(size, pack))*density));
    }
    static int sample(int width,int height,int columns,int rows,int displayPixels,long budget){
        int sample=1;
        double cell=Math.max(width/(double)columns,height/(double)rows);
        // Do not undershoot the displayed cell just to save a decode step.
        while(sample<(1<<28)&&cell/(sample*2.0)>=Math.max(1,displayPixels))sample*=2;
        while(sample<(1<<28)&&(double)width*height*4/sample/sample>budget)sample*=2;
        return width/sample<columns||height/sample<rows?0:sample;
    }
}

package com.requiem.pet;

/** Bounded source-space alpha runs. Only the input mask is sampled; artwork stays unchanged. */
final class AlphaTouchMask {
    static int[] runs(int width,int height,int[] pixels){return runs(width,height,pixels,32);}
    static int[] runs(int width,int height,int[] pixels,int threshold){
        if(threshold<1||threshold>255||width<1||height<1||(long)width*height!=pixels.length)throw new IllegalArgumentException("Invalid alpha image");
        int step=(int)(((long)Math.max(width,height)+255)/256),cols=(width+step-1)/step,rows=(height+step-1)/step;
        boolean[] occupied=new boolean[cols*rows];
        for(int y=0;y<height;y++)for(int x=0;x<width;x++)if((pixels[y*width+x]>>>24)>=threshold)occupied[(y/step)*cols+x/step]=true;
        java.util.ArrayList<Integer> result=new java.util.ArrayList<>();
        for(int y=0;y<rows;y++)for(int x=0;x<cols;){
            if(!occupied[y*cols+x]){x++;continue;}
            int left=x++;while(x<cols&&occupied[y*cols+x])x++;
            result.add(left*step);result.add(y*step);result.add(Math.min(width,x*step));result.add(Math.min(height,(y+1)*step));
        }
        int[] runs=new int[result.size()];for(int i=0;i<runs.length;i++)runs[i]=result.get(i);return runs;
    }
}

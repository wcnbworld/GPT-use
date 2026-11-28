package com.requiem.pet;
/** Nine samples per cell; normalize ARGB before applying the separate MASKED sentinel. */
final class ScreenshotPixels {
    static ScreenChangePolicy.Signature read(int width,int height,int[] samples,int[] masks,int screenWidth,int screenHeight){
        int cols=ScreenChangePolicy.COLUMNS,rows=ScreenChangePolicy.ROWS;
        if(samples.length!=cols*rows*9||width<=0||height<=0||screenWidth<=0||screenHeight<=0)throw new IllegalArgumentException("截屏采样尺寸无效");
        int[] colors=new int[cols*rows];
        for(int row=0;row<rows;row++)for(int col=0;col<cols;col++){
            int red=0,green=0,blue=0;
            for(int dy=0;dy<3;dy++)for(int dx=0;dx<3;dx++){
                int color=samples[(row*3+dy)*cols*3+col*3+dx];red+=(color>>16)&255;green+=(color>>8)&255;blue+=color&255;
            }
            colors[row*cols+col]=((red/9)<<16)|((green/9)<<8)|(blue/9);
            for(int i=0;i+3<masks.length;i+=4)
                if((col+1)*(long)screenWidth/cols>=masks[i]&&col*(long)screenWidth/cols<=masks[i+2]&&(row+1)*(long)screenHeight/rows>=masks[i+1]&&row*(long)screenHeight/rows<=masks[i+3]){colors[row*cols+col]=ScreenChangePolicy.MASKED;break;}
        }
        return new ScreenChangePolicy.Signature(width,height,colors);
    }
}

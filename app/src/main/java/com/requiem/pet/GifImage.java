package com.requiem.pet;
import java.io.*;import java.util.*;

/** Bounded GIF87a/89a reader. Emits composited ARGB canvases, including disposal and interlace. */
final class GifImage {
 static final int MAX_BYTES=32*1024*1024,MAX_FRAMES=512,MAX_PIXELS=4*1024*1024;
 interface Frame {void accept(int width,int height,int[] argb,int delay)throws IOException;}
 private final byte[] data;private int p,width,height,bg;private int[] global;
 GifImage(byte[] bytes)throws IOException{data=bytes;if(bytes.length>MAX_BYTES||!isGif(bytes))throw new IOException("不是可读取的 GIF，或文件超过32MB");p=6;width=u16();height=u16();if(width<1||height<1||(long)width*height>MAX_PIXELS)throw new IOException("GIF画布过大，最多约400万像素");int flags=u8(),index=u8();u8();if((flags&128)!=0){global=table(2<<(flags&7));bg=index>=0&&index<global.length?global[index]:0;}}
 static boolean isGif(byte[] b){return b.length>=6&&b[0]=='G'&&b[1]=='I'&&b[2]=='F'&&b[3]=='8'&&(b[4]=='7'||b[4]=='9')&&b[5]=='a';}
 int width(){return width;}int height(){return height;}
 private int u8()throws IOException{if(p>=data.length)throw new IOException("GIF文件不完整");return data[p++]&255;}
 private int u16()throws IOException{return u8()|(u8()<<8);}
 private int[] table(int size)throws IOException{int[] colors=new int[size];for(int i=0;i<size;i++)colors[i]=0xff000000|(u8()<<16)|(u8()<<8)|u8();return colors;}
 private byte[] blocks()throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();int size;while((size=u8())!=0){if(p+size>data.length)throw new IOException("GIF数据块损坏");out.write(data,p,size);p+=size;}return out.toByteArray();}
 private void skipBlocks()throws IOException{int size;while((size=u8())!=0){if(p+size>data.length)throw new IOException("GIF数据块损坏");p+=size;}}
 int decode(Frame consumer)throws IOException{
  int[] canvas=new int[width*height],saved=null;int count=0,disposal=0,transparent=-1,delay=100;long work=0;
  int previousDisposal=0,previousTransparent=-1,px=0,py=0,pw=0,ph=0;
  for(;;){
   if(Thread.currentThread().isInterrupted())throw new IOException("GIF导入已取消");
   int block=u8();if(block==0x3b){if(count==0)throw new IOException("GIF没有动画帧");return count;}
   if(block==0x21){int label=u8();if(label==0xf9){if(u8()!=4)throw new IOException("GIF控制块损坏");int flags=u8();disposal=(flags>>2)&7;if(disposal>3)throw new IOException("GIF处置方式无效");int raw=u16()*10;delay=raw==0?100:Math.max(20,raw);int index=u8();transparent=(flags&1)!=0?index:-1;if(u8()!=0)throw new IOException("GIF控制块不完整");}else skipBlocks();continue;}
   if(block!=0x2c)throw new IOException("GIF数据格式无效");
   int x=u16(),y=u16(),w=u16(),h=u16(),flags=u8();if(w<1||h<1||(long)x+w>width||(long)y+h>height)throw new IOException("GIF帧超出画布");
   if(++count>MAX_FRAMES||(work+=(long)width*height)>128L*1024*1024)throw new IOException("GIF帧数或总像素过多，请缩小或缩短动画");
   int[] palette=(flags&128)!=0?table(2<<(flags&7)):global;if(palette==null)throw new IOException("GIF缺少调色板");
   int minimum=u8();byte[] pixels=lzw(blocks(),minimum,w*h);
   if(count==1)Arrays.fill(canvas,transparent>=0?0:bg);
   else if(previousDisposal==2){for(int row=py;row<py+ph;row++)Arrays.fill(canvas,row*width+px,row*width+px+pw,previousTransparent>=0?0:bg);}
   else if(previousDisposal==3&&saved!=null)System.arraycopy(saved,0,canvas,0,canvas.length);
   saved=disposal==3?canvas.clone():null;
   boolean interlaced=(flags&64)!=0;int source=0;
   if(interlaced){int[] starts={0,4,2,1},steps={8,8,4,2};for(int pass=0;pass<4;pass++)for(int row=starts[pass];row<h;row+=steps[pass]){draw(canvas,pixels,source,palette,transparent,x,y+row,w);source+=w;}}
   else for(int row=0;row<h;row++){draw(canvas,pixels,source,palette,transparent,x,y+row,w);source+=w;}
   consumer.accept(width,height,canvas,delay);
   previousDisposal=disposal;previousTransparent=transparent;px=x;py=y;pw=w;ph=h;disposal=0;transparent=-1;delay=100;
  }
 }
 private void draw(int[] canvas,byte[] indices,int offset,int[] palette,int transparent,int x,int y,int w)throws IOException{for(int column=0;column<w;column++){int color=indices[offset+column]&255;if(color==transparent)continue;if(color>=palette.length)throw new IOException("GIF颜色索引无效");canvas[y*width+x+column]=palette[color];}}
 private static byte[] lzw(byte[] input,int minimum,int expected)throws IOException{
  if(minimum<2||minimum>8)throw new IOException("GIF压缩参数无效");
  int clear=1<<minimum,end=clear+1,available=clear+2,bits=minimum+1,old=-1,first=0,position=0,out=0,bit=0;boolean ended=false;
  short[] prefix=new short[4096];byte[] suffix=new byte[4096],stack=new byte[4097],result=new byte[expected];for(int i=0;i<clear;i++)suffix[i]=(byte)i;
  while(bit+bits<=input.length*8){
   int code=0;for(int i=0;i<bits;i++)code|=((input[(bit+i)>>3]>>((bit+i)&7))&1)<<i;bit+=bits;
   if(code==clear){available=clear+2;bits=minimum+1;old=-1;continue;}
   if(code==end){ended=true;break;}
   if(code>available||code>=4096)throw new IOException("GIF压缩数据损坏");
   int incoming=code;position=0;
   if(old<0){if(code>=clear||out>=expected)throw new IOException("GIF压缩数据损坏");result[out++]=suffix[code];first=code;old=code;continue;}
   if(code==available){stack[position++]=(byte)first;code=old;}
   while(code>=clear){if(code>=available||position>=4096)throw new IOException("GIF字典损坏");stack[position++]=suffix[code];code=prefix[code]&65535;}
   first=suffix[code]&255;stack[position++]=(byte)first;
   while(position>0){if(out>=expected)throw new IOException("GIF像素数据过长");result[out++]=stack[--position];}
   if(available<4096){prefix[available]=(short)old;suffix[available]=(byte)first;available++;if(available==(1<<bits)&&bits<12)bits++;}
   old=incoming;
  }
  if(!ended||out!=expected)throw new IOException("GIF像素数据不完整");return result;
 }
}

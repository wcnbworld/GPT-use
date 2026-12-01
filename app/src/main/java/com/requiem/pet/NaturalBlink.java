package com.requiem.pet;

import android.content.Context;
import android.graphics.*;
import java.io.InputStream;
import java.util.Random;

/** Shared, bounded eye patches decoded from the user's unmodified 6x4 sprite sheet. */
final class NaturalBlink {
 private static final int WIDTH=384,HEIGHT=432,LEFT=145,TOP=98,RIGHT=238,BOTTOM=131;
 private static volatile Assets ready;
 private static boolean requested;
 private static final class Assets {
  final Bitmap reference;final Bitmap[] eyes;
  Assets(Bitmap reference,Bitmap[] eyes){this.reference=reference;this.eyes=eyes;}
 }
 private final Context context;
 private final BlinkTiming timing=new BlinkTiming(new Random());
 private final LiveFrameIdentityCache<Bitmap> identity=new LiveFrameIdentityCache<>();
 private final RectF destination=new RectF();
 private int frame=-1;
 NaturalBlink(Context context){this.context=context.getApplicationContext();}
 private Assets assets(){
  Assets loaded=ready;
  if(loaded==null)synchronized(NaturalBlink.class){if(!requested){requested=true;
   Thread worker=new Thread(()->{
    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
    Bitmap reference=null;Bitmap[] eyes=new Bitmap[6];BitmapRegionDecoder decoder=null;
    try(InputStream in=context.getAssets().open("live-pet/blink-sheet.png")){
     decoder=BitmapRegionDecoder.newInstance(in,false);
     if(decoder==null||decoder.getWidth()!=WIDTH*6||decoder.getHeight()!=HEIGHT*4)throw new IllegalStateException("Invalid blink sheet grid");
     BitmapFactory.Options options=new BitmapFactory.Options();options.inPreferredConfig=Bitmap.Config.ARGB_8888;
     reference=decoder.decodeRegion(new Rect(0,0,WIDTH,HEIGHT),options);
     for(int i=0;i<eyes.length;i++){int cell=i+9,x=cell%6*WIDTH,y=cell/6*HEIGHT;eyes[i]=decoder.decodeRegion(new Rect(x+LEFT,y+TOP,x+RIGHT,y+BOTTOM),options);if(eyes[i]==null)throw new IllegalStateException("Missing blink frame");}
     if(reference==null)throw new IllegalStateException("Missing blink reference");
     ready=new Assets(reference,eyes);reference=null;eyes=null;
    }catch(Exception|OutOfMemoryError ignored){}
    finally{if(decoder!=null)decoder.recycle();if(reference!=null)reference.recycle();if(eyes!=null)for(Bitmap eye:eyes)if(eye!=null)eye.recycle();}
   },"pet-blink-assets");worker.setDaemon(true);worker.start();
  }}
  return loaded;
 }
 boolean matches(Bitmap source){
  Assets loaded=assets();if(loaded==null||source==null||source.isRecycled())return false;
  return identity.matches(source,source.getGenerationId(),()->source.getWidth()==WIDTH&&source.getHeight()==HEIGHT&&source.sameAs(loaded.reference));
 }
 boolean update(long now,boolean eligible){frame=timing.frame(now,eligible&&assets()!=null);return frame>=0;}
 boolean draw(Canvas canvas,RectF bounds,Paint paint){
  Assets loaded=ready;if(frame<0||loaded==null)return false;
  destination.set(bounds.left+bounds.width()*LEFT/WIDTH,bounds.top+bounds.height()*TOP/HEIGHT,
   bounds.left+bounds.width()*RIGHT/WIDTH,bounds.top+bounds.height()*BOTTOM/HEIGHT);
  canvas.drawBitmap(loaded.eyes[frame],null,destination,paint);return true;
 }
 long delay(long now){return timing.delay(now);}
 void reset(){frame=-1;timing.reset();}
 void release(){reset();identity.clear();}
}

package com.requiem.pet;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.service.wallpaper.WallpaperService;
import android.view.*;
import org.json.JSONObject;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.*;

/** Scene behind launcher icons; background selection never reads the user's system wallpaper. */
public final class PetWallpaperService extends WallpaperService {
    private static volatile PetEngine activeEngine;
    static boolean largeCharacterVisible(){
        PetEngine engine=activeEngine;
        return engine!=null&&engine.visible&&engine.surfaceReady&&engine.renderedFrames>0&&!engine.destroyed;
    }
    static void desktopReplying(boolean replying){
        PetEngine engine=activeEngine;
        if(engine!=null&&engine.desktopReply!=replying){engine.desktopReply=replying;engine.kick();}
    }
    static JSONObject performance(){PetEngine engine=activeEngine;return engine==null?JsonData.object("active",false):engine.performance();}
    private static final CopyOnWriteArrayList<Runnable> refreshers = new CopyOnWriteArrayList<>();
    static File backgroundFile(Context context) { return new File(context.getFilesDir(),"wallpaper_other_bg.jpg"); }
    static String testAction(String pack,String id){
        PetEngine engine=activeEngine;if(engine==null)return "请先启用桌宠动态壁纸";
        if("live2d".equals(engine.repository.wallpaperMode()))return "原有动作测试需要切回原有大形象";
        if(!pack.equals(engine.repository.appearance())||!WallpaperActionPlayer.allowed(engine.repository.catalog().items(pack),engine.frames.counts(pack),id))return "动作不存在或没有导入素材";
        engine.handler.post(()->{if(!engine.destroyed&&!"live2d".equals(engine.repository.wallpaperMode())&&pack.equals(engine.repository.appearance())){engine.player.test(engine.repository.catalog().items(pack),engine.frames.counts(pack),id,SystemClock.uptimeMillis());engine.kick();}});return "";
    }
    static void stopTest(){PetEngine engine=activeEngine;if(engine!=null)engine.handler.post(()->{engine.player.stopTest();engine.kick();});}
    static void changed() { for(Runnable refresh:refreshers)refresh.run(); }
    static void importBackground(Context context, Uri uri) throws IOException {
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
        try(InputStream in=context.getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,bounds);}
        if(bounds.outWidth<=0||bounds.outHeight<=0)throw new IOException("无法读取图片");
        BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=1;
        while(Math.max(bounds.outWidth,bounds.outHeight)/options.inSampleSize>2560)options.inSampleSize*=2;
        Bitmap image;
        try(InputStream in=context.getContentResolver().openInputStream(uri)){image=BitmapFactory.decodeStream(in,null,options);}
        if(image==null)throw new IOException("无法读取图片");
        File temporary=File.createTempFile("wallpaper-background-",".tmp",context.getFilesDir());
        try {
            try(FileOutputStream output=new FileOutputStream(temporary)){
                if(!image.compress(Bitmap.CompressFormat.JPEG,92,output))throw new IOException("保存图片失败");
                output.getFD().sync();
            }
            Files.move(temporary.toPath(),backgroundFile(context).toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        } finally {image.recycle();temporary.delete();}
        changed();
    }
    @Override public Engine onCreateEngine(){return new PetEngine();}

    private final class PetEngine extends Engine {
        private final Handler handler=new Handler(Looper.getMainLooper());
        private final ExecutorService images=Executors.newSingleThreadExecutor();
        private final PetRepository repository=PetRepository.get(PetWallpaperService.this);
        private final FrameStore frames=new FrameStore(PetWallpaperService.this,320,true);
        private final WallpaperActionPlayer player=new WallpaperActionPlayer(new java.util.Random(),id->{JSONObject rule=repository.catalog().item(repository.appearance(),id);return frames.actionDuration(repository.appearance(),id,rule==null?id:rule.optString("name"),rule==null?4500:rule.optLong("durationMs",4500),repository.actionFps(id),frames.frameCount(repository.appearance(),id));});
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final RectF destination=new RectF();
        private final Choreographer choreographer=Choreographer.getInstance();
        private final WallpaperFrameSchedule frameSchedule=new WallpaperFrameSchedule();
        private final Choreographer.FrameCallback loop=time->{frameSchedule.consumed();draw();};
        private final SharedPreferences settings=getSharedPreferences("requiem",MODE_PRIVATE);
        private final Runnable refresh=()->handler.post(()->{if(!this.destroyed){reloadBackground();syncCharacterMode();kick();}});
        private PetView actionView;
        private WallpaperIdleView idleView;
        private volatile WallpaperLive2dRenderer live2dRenderer;
        private boolean live2dRequested;
        private Bitmap background;
        private long backgroundStamp=Long.MIN_VALUE,backgroundGeneration,countsRevision=-1;
        private String countsPack="";
        private JSONObject counts=new JSONObject();
        private boolean visible,destroyed,imported,headDown,bodyDown,footDown,gestureCanceled,surfaceReady;
        private boolean hardwareCanvas=true,desktopReply;
        private long renderedFrames,totalDrawNanos,maxDrawNanos,slowFrames,hardwareFrames,softwareFrames,touchEvents,drawErrors,postErrors,hardwareFallbacks;
        JSONObject performance(){
            WallpaperLive2dRenderer renderer=live2dRenderer;
            boolean live=renderer!=null&&renderer.ready();
            return JsonData.object("active",visible,"preview",isPreview(),"frames",renderedFrames,"averageDrawMs",renderedFrames==0?0:totalDrawNanos/1000000.0/renderedFrames,"maxDrawMs",maxDrawNanos/1000000.0,"framesOver32Ms",slowFrames,"hardwareFrames",hardwareFrames,"softwareFrames",softwareFrames,"touchEvents",touchEvents,"drawErrors",drawErrors,"postErrors",postErrors,"hardwareFallbacks",hardwareFallbacks,"surfaceReady",surfaceReady,"wallpaperMode",live?"live2d":"sprite","action",live?renderer.currentAction():player.action(),"linkedToSmall",!live&&linked(),"autonomy",settings.getString("wallpaperAutonomy","balanced"));}
        private int width,height;
        private float transformScale=1f,translateX,translateY,downX,downY;
        private long downAt,trackingUntil,lastTouchUpAt=-10000;

        @Override public void onCreate(SurfaceHolder holder){
            super.onCreate(holder);setTouchEventsEnabled(true);setOffsetNotificationsEnabled(false);
            actionView=new PetView(PetWallpaperService.this,frames);
            actionView.wallpaperHost(this::kick);actionView.wallpaperPlayer(player);
            idleView=new WallpaperIdleView(PetWallpaperService.this);
            syncCharacterMode();
            refreshers.add(refresh);if(!isPreview())activeEngine=this;
        }
        private boolean replying(){return desktopReply||repository.replying();}
        private boolean live2dMode(){
            WallpaperLive2dRenderer renderer=live2dRenderer;
            return renderer!=null&&renderer.ready();
        }
        private void syncCharacterMode(){
            boolean requested="live2d".equals(repository.wallpaperMode());
            if(requested==live2dRequested)return;
            live2dRequested=requested;
            headDown=false;bodyDown=false;footDown=false;gestureCanceled=true;
            imported=false;
            trackingUntil=0;
            if(requested){
                player.stopTest();
                idleView.resetGaze();
                actionView.resetBlink();
                WallpaperLive2dRenderer renderer=new WallpaperLive2dRenderer(PetWallpaperService.this);
                if(renderer.ready()){
                    live2dRenderer=renderer;
                    if(visible)renderer.onVisible(SystemClock.uptimeMillis(),replying());
                }else renderer.release();
            }else{
                WallpaperLive2dRenderer renderer=live2dRenderer;
                live2dRenderer=null;
                if(renderer!=null)renderer.release();
            }
        }
        private void kick(){requestFrame(0);}
        private void requestFrame(long delay){
            if(visible&&surfaceReady&&!destroyed&&frameSchedule.request(SystemClock.uptimeMillis(),delay)){
                choreographer.removeFrameCallback(loop);
                choreographer.postFrameCallbackDelayed(loop,Math.max(0,delay));
            }
        }
        private void stopFrames(){choreographer.removeFrameCallback(loop);frameSchedule.stop();}
        @Override public void onSurfaceCreated(SurfaceHolder holder){super.onSurfaceCreated(holder);surfaceReady=true;repository.wallpaperVisible(this,visible);kick();}
        @Override public void onVisibilityChanged(boolean shown){
            visible=shown;repository.wallpaperVisible(this,shown&&surfaceReady);
            stopFrames();
            if(!shown&&activeEngine==this)PetService.desktopWallpaperHidden();
            if(shown){syncCharacterMode();reloadBackground();if(live2dRenderer!=null)live2dRenderer.onVisible(SystemClock.uptimeMillis(),replying());kick();}else{headDown=false;bodyDown=false;footDown=false;gestureCanceled=true;idleView.resetGaze();actionView.resetBlink();if(live2dRenderer!=null)live2dRenderer.onHidden(SystemClock.uptimeMillis());}
        }
        @Override public void onSurfaceChanged(SurfaceHolder holder,int format,int w,int h){super.onSurfaceChanged(holder,format,w,h);width=w;height=h;kick();}
        @Override public void onSurfaceRedrawNeeded(SurfaceHolder holder){kick();}
        @Override public void onSurfaceDestroyed(SurfaceHolder holder){surfaceReady=false;idleView.resetGaze();actionView.resetBlink();repository.wallpaperVisible(this,false);stopFrames();if(activeEngine==this)PetService.desktopWallpaperHidden();super.onSurfaceDestroyed(holder);}
        @Override public void onDestroy(){
            destroyed=true;visible=false;repository.wallpaperVisible(this,false);refreshers.remove(refresh);
            stopFrames();if(activeEngine==this){activeEngine=null;PetService.desktopWallpaperHidden();}handler.removeCallbacksAndMessages(null);backgroundGeneration++;images.shutdownNow();
            actionView.closeWallpaperHost();idleView.release();if(live2dRenderer!=null)live2dRenderer.release();if(background!=null)background.recycle();background=null;
            super.onDestroy();
        }
        private void reloadBackground(){
            File file=backgroundFile(PetWallpaperService.this);long stamp=file.isFile()?file.lastModified():-1L;
            if(stamp==backgroundStamp)return;
            backgroundStamp=stamp;long generation=++backgroundGeneration;
            if(stamp<0){if(background!=null)background.recycle();background=null;kick();return;}
            images.submit(()->{
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                Bitmap decoded=null;
                try{BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(file.getPath(),o);int sample=1;while(Math.max(o.outWidth,o.outHeight)/sample>2560)sample*=2;o.inSampleSize=sample;o.inJustDecodeBounds=false;decoded=BitmapFactory.decodeFile(file.getPath(),o);}catch(RuntimeException|OutOfMemoryError ignored){}
                final Bitmap result=decoded;
                // Always post to main so bitmap ownership changes cannot race drawing.
                handler.post(()->{if(destroyed||generation!=backgroundGeneration){if(result!=null)result.recycle();return;}if(result!=null){Bitmap old=background;background=result;if(old!=null)old.recycle();}kick();});
            });
        }
        private void draw(){
            if(!visible||!surfaceReady||destroyed)return;
            long began=System.nanoTime();
            Canvas canvas=null;
            try{
                if(hardwareCanvas){
                    try{canvas=getSurfaceHolder().lockHardwareCanvas();}
                    catch(RuntimeException unavailable){hardwareCanvas=false;hardwareFallbacks++;}
                }
                if(canvas==null)canvas=getSurfaceHolder().lockCanvas();
                if(canvas==null){requestFrame(32);return;}
                if(canvas.isHardwareAccelerated())hardwareFrames++;else softwareFrames++;
                width=canvas.getWidth();height=canvas.getHeight();
                canvas.drawColor(0xFFE8F1EA);
                if(background!=null&&!background.isRecycled()){
                    float scale=Math.max(width/(float)background.getWidth(),height/(float)background.getHeight());
                    float w=background.getWidth()*scale,h=background.getHeight()*scale;
                    destination.set((width-w)/2,(height-h)/2,(width+w)/2,(height+h)/2);
                    canvas.drawBitmap(background,null,destination,paint);
                }
                int percent=settings.getInt("wallpaperPetSize",settings.getInt("desktopLargePetSize",100));
                percent=Math.max(50,Math.min(150,percent));
                if(live2dMode()){
                    live2dRenderer.setLayout(settings.getInt("wallpaperPetX",50),settings.getInt("wallpaperPetY",54),percent);
                    live2dRenderer.draw(canvas,width,height,repository,replying(),settings.getString("wallpaperAutonomy","balanced"));
                }else{
                    String pack=repository.appearance();long revision=frames.revision();
                    if(revision!=countsRevision||!pack.equals(countsPack)){counts=frames.counts(pack);countsRevision=revision;countsPack=pack;}
                    player.update(repository.catalog().items(pack),counts,repository.action(),repository.actionSequence(),linked(),replying(),settings.getString("wallpaperAutonomy","balanced"),SystemClock.uptimeMillis(),repository.wallpaperAction());
                    String action=player.action();
                    imported=!WallpaperActionPlayer.BUILTIN_IDLE.equals(action)&&(counts.optInt(action)>0||counts.optInt("idle")>0&&"idle".equals(WallpaperActionPlayer.role(repository.catalog().item(pack,"idle"))));
                    if(imported){
                        float density=getResources().getDisplayMetrics().density;
                        float baseW=repository.size()*density,baseH=repository.bodyHeight()*density;
                        int logicalW=Math.max(1,Math.round(baseW*2.2f)),logicalH=Math.max(1,Math.round(baseH*2.2f));
                        if(actionView.getWidth()!=logicalW||actionView.getHeight()!=logicalH){
                            actionView.windowViewport(logicalW,logicalH,OverlayCrop.of(logicalW,logicalH,0,0,logicalW,logicalH));
                            actionView.layout(0,0,logicalW,logicalH);
                        }
                        transformScale=Math.min(width*.72f/(actionView.alignedMaterial()?baseH*384f/432f:baseW),height*.42f/baseH)*percent/100f;
                        float centerX=WallpaperLayout.position(width,settings.getInt("wallpaperPetX",50));
                        float centerY=WallpaperLayout.position(height,settings.getInt("wallpaperPetY",54));
                        translateX=centerX-logicalW*transformScale*.5f;translateY=centerY-logicalH*transformScale*.5f;
                        int save=canvas.save();canvas.translate(translateX,translateY);canvas.scale(transformScale,transformScale);actionView.draw(canvas);canvas.restoreToCount(save);
                    }else{
                        idleView.scale(percent);idleView.position(settings.getInt("wallpaperPetX",50),settings.getInt("wallpaperPetY",54));if(idleView.getWidth()!=width||idleView.getHeight()!=height)idleView.layout(0,0,width,height);idleView.draw(canvas);
                    }
                }
            }catch(RuntimeException ignored){drawErrors++;}
            finally{
                if(canvas!=null){
                    try{getSurfaceHolder().unlockCanvasAndPost(canvas);}catch(RuntimeException ignored){postErrors++;}
                    long elapsed=System.nanoTime()-began;renderedFrames++;totalDrawNanos+=elapsed;maxDrawNanos=Math.max(maxDrawNanos,elapsed);if(elapsed>32000000L)slowFrames++;
                }
            }
            if(visible&&surfaceReady&&!destroyed){
                long now=SystemClock.uptimeMillis();
                boolean following=now<trackingUntil||replying();
                if(live2dMode()){
                    long delay=live2dRenderer.recommendedDelayMs(repository.reduceMotion(),replying());
                    requestFrame(following&&!repository.reduceMotion()?0:delay);
                }else{
                    long delay=Math.min(imported?actionView.wallpaperFrameDelay():160,imported?actionView.blinkDelay(now):idleView.blinkDelay(now));
                    requestFrame(following?0:Math.max(16,Math.min(160,delay)));
                }
            }
        }
        private boolean linked(){return repository.overlayActive&&repository.dockSide()<0;}
        private void pat(){
            if(replying()||player.manuallyControlled())return;
            String id=player.pat(repository.catalog().items(repository.appearance()),counts,SystemClock.uptimeMillis());
            if(linked()&&"pat".equals(WallpaperActionPlayer.role(repository.catalog().item(repository.appearance(),id))))repository.wallpaperPat(id);
            PetService.invalidatePet();
        }
        private boolean headHit(float x,float y){
            if(!imported)return idleView.headHit(x,y);
            float localX=(x-translateX)/transformScale,localY=(y-translateY)/transformScale;
            actionView.wallpaperHitRegions();
            Rect bounds=actionView.freePaintedBounds(actionView.getWidth(),actionView.getHeight());
            return bounds!=null&&localY<bounds.top+bounds.height()*.42f&&actionView.containsPet(localX,localY);
        }
        private void eat(){
            if(replying())return;
            player.eat(repository.catalog().items(repository.appearance()),counts,SystemClock.uptimeMillis());
            PetService.invalidatePet();
        }
        private boolean bodyHit(float x,float y){
            if(!imported)return idleView.bodyHit(x,y);
            float localX=(x-translateX)/transformScale,localY=(y-translateY)/transformScale;
            actionView.wallpaperHitRegions();
            Rect bounds=actionView.freePaintedBounds(actionView.getWidth(),actionView.getHeight());
            return bounds!=null&&localY>=bounds.top+bounds.height()*.42f&&actionView.containsPet(localX,localY);
        }
        @Override public Bundle onCommand(String command,int x,int y,int z,Bundle extras,boolean resultRequested){
            if("android.wallpaper.tap".equals(command)&&visible&&!destroyed){
                long now=SystemClock.uptimeMillis();
                if(live2dMode()){
                    live2dRenderer.gaze(x,y,now);
                    trackingUntil=now+1600;
                    if(now-lastTouchUpAt>250){
                        if(live2dRenderer.headHit(x,y))live2dRenderer.onHeadTap(now,replying());
                        else if(live2dRenderer.bodyHit(x,y))live2dRenderer.onBodyTap(now,replying());
                        else if(live2dRenderer.footHit(x,y))live2dRenderer.onFootTap(now,replying());
                    }
                    kick();
                    return super.onCommand(command,x,y,z,extras,resultRequested);
                }
                idleView.gaze(x,y);actionView.wallpaperTouch((x-translateX)/transformScale,(y-translateY)/transformScale);
                trackingUntil=now+1600;
                // Some launchers only send wallpaper tap commands; others send both paths.
                if(now-lastTouchUpAt>250){if(headHit(x,y)){pat();}else if(bodyHit(x,y)){eat();}}
                kick();
            }
            return super.onCommand(command,x,y,z,extras,resultRequested);
        }
        @Override public void onTouchEvent(MotionEvent event){
            if(event==null||destroyed||!visible)return;
            touchEvents++;
            int action=event.getActionMasked();float x=event.getX(),y=event.getY();long now=SystemClock.uptimeMillis();
            boolean isL2d=live2dMode();
            if(action==MotionEvent.ACTION_DOWN){
                downX=x;downY=y;downAt=now;
                headDown=isL2d?live2dRenderer.headHit(x,y):headHit(x,y);
                bodyDown=!headDown&&(isL2d?live2dRenderer.bodyHit(x,y):bodyHit(x,y));
                footDown=isL2d&&!headDown&&!bodyDown&&live2dRenderer.footHit(x,y);
                gestureCanceled=false;
            }
            if(action==MotionEvent.ACTION_MOVE||action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_UP){
                if(isL2d)live2dRenderer.gaze(x,y,now);
                else{idleView.gaze(x,y);actionView.wallpaperTouch((x-translateX)/transformScale,(y-translateY)/transformScale);}
                trackingUntil=now+1600;kick();
            }
            float dx=x-downX,dy=y-downY,slop=ViewConfiguration.get(PetWallpaperService.this).getScaledTouchSlop();
            if(dx*dx+dy*dy>slop*slop||event.getPointerCount()>1)gestureCanceled=true;
            if(action==MotionEvent.ACTION_CANCEL){headDown=false;bodyDown=false;footDown=false;gestureCanceled=true;}
            if(action==MotionEvent.ACTION_UP){
                lastTouchUpAt=now;
                long held=now-downAt;
                boolean upHead=isL2d?live2dRenderer.headHit(x,y):headHit(x,y);
                boolean upBody=isL2d?live2dRenderer.bodyHit(x,y):bodyHit(x,y);
                boolean upFoot=isL2d&&live2dRenderer.footHit(x,y);
                String trigger=WallpaperGesture.finish(headDown,upHead,dx,dy,slop,held,gestureCanceled);
                boolean bodyTap=bodyDown&&upBody&&!gestureCanceled&&dx*dx+dy*dy<=slop*slop;
                boolean footTap=footDown&&upFoot&&!gestureCanceled&&dx*dx+dy*dy<=slop*slop;
                headDown=false;bodyDown=false;footDown=false;
                if(isL2d){
                    if("click1".equals(trigger)||"hold".equals(trigger))live2dRenderer.onHeadTap(now,replying());
                    else if(bodyTap)live2dRenderer.onBodyTap(now,replying());
                    else if(footTap)live2dRenderer.onFootTap(now,replying());
                }else{
                    if("click1".equals(trigger)){pat();}
                    else if("hold".equals(trigger)){pat();}
                    else if(bodyTap){eat();}
                }
                kick();
            }
        }
    }
}

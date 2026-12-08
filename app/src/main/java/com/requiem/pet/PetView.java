package com.requiem.pet;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/** Placeholder vector puppet, or ordered imported frames at 8fps. */
public final class PetView extends View {
    private Runnable wallpaperInvalidator;
    private WallpaperActionPlayer wallpaperPlayer;
    void wallpaperPlayer(WallpaperActionPlayer player){wallpaperPlayer=player;}
    private String viewAction(){return wallpaperPlayer==null?repository.action():wallpaperPlayer.action();}
    private long viewSequence(){return wallpaperPlayer==null?repository.actionSequence():wallpaperPlayer.sequence();}
    private void viewReady(String action,long sequence,int count){if(wallpaperPlayer==null)repository.framesReady(action,sequence,count);else wallpaperPlayer.presented(sequence,android.os.SystemClock.uptimeMillis());}
    private void viewWaiting(String action,long sequence){if(wallpaperPlayer==null)repository.awaitingFrames(action,sequence);}
    private void viewExtend(String action,String pack,long sequence,long delay){if(wallpaperPlayer==null)repository.extendPlayback(action,pack,sequence,delay);else wallpaperPlayer.extend(delay);}
    void wallpaperHost(Runnable redraw){wallpaperInvalidator=redraw;liveEffects.localTracking(redraw!=null);}
    void wallpaperHitRegions(){refreshTouchRegion();}
    void wallpaperTouch(float x,float y){liveEffects.onTouch(x,y,frameBounds,android.os.SystemClock.uptimeMillis());}
    @Override public void invalidate(){super.invalidate();if(wallpaperInvalidator!=null)wallpaperInvalidator.run();}
    void resetBlink(){liveEffects.resetBlink();}
    long blinkDelay(long now){return liveEffects.blinkDelay(now);}
    long wallpaperFrameDelay(){return repository.reduceMotion()?160:animationDelay(viewAction());}
    void closeWallpaperHost(){releaseWindowResources();wallpaperInvalidator=null;}
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF frameBounds = new RectF();
    private final Rect headSource = new Rect();
    private Bitmap hitBitmap;
    private final Rect hitSource = new Rect();
    private final Matrix hitInverse = new Matrix();
    private final Matrix hitForward = new Matrix();
    private final Region vectorHit = new Region();
    private final Region windowTouch=new Region();
    private Region dockTapTouch;
    private String lastTouchMode="";
    private final Rect freeContentBounds=new Rect(),freePaintedBounds=new Rect();
    private final TouchableWindowRegion touchWindow;
    private final float[] hitPoint = new float[2];
    String dockWindowMode(){return dockMode;}
    int dockWindowSide(){return dockSide;}
    int dockWindowAngle(){return cameraAngle;}
    private Runnable boundsChanged,layoutMismatch;
    void windowLayoutMismatch(Runnable listener){layoutMismatch=listener;}
    private final Rect windowCrop=new Rect();
    private int viewportWidth,viewportHeight;
    void windowBoundsChanged(Runnable listener){boundsChanged=listener;}
    private final Rect artworkBounds=new Rect();private String lastCropKey="";
    private int artworkWidth,artworkHeight;
    Rect visibleArtworkBounds(String key,int width,int height){
        return lastCropKey.equals(key)&&artworkWidth==width&&artworkHeight==height?new Rect(artworkBounds):new Rect();
    }
    String windowCropKey(){return dockMode+":"+dockSide+":"+cameraAngle+":"+loadedPack+":"+loadedAction+":"+loadGeneration+":"+framesInstalled+":"+installedAuthoredCount;}
    void windowViewport(int width,int height,OverlayCrop crop){
        int right=crop.left+crop.width,bottom=crop.top+crop.height;
        if(viewportWidth==width&&viewportHeight==height&&windowCrop.left==crop.left
            &&windowCrop.top==crop.top&&windowCrop.right==right&&windowCrop.bottom==bottom)return;
        viewportWidth=width;
        viewportHeight=height;
        windowCrop.set(crop.left,crop.top,right,bottom);
        touchWindow.changed();
        postInvalidateOnAnimation();
    }
    void beginDockTap(){if(dockTapTouch==null)dockTapTouch=new Region(windowTouch);}
    void endDockTap(){
        if(dockTapTouch!=null){dockTapTouch=null;touchWindow.changed();}
    }
    private Region physicalWindowTouch(){Region region=new Region(dockTapTouch==null?windowTouch:dockTapTouch);region.translate(-windowCrop.left,-windowCrop.top);region.op(0,0,windowCrop.width(),windowCrop.height(),Region.Op.INTERSECT);return region;}
    private boolean tabHit;
    private int cameraAngle,lastDrawingScale=100,lastDrawingViewport=100;private String lastDrawingPack="";
    public void cameraAngle(int angle){
        if(cameraAngle!=angle)finishDockReveal();
        cameraAngle=angle;invalidate();
    }
    private int logicalWidth(){return PetRotation.swaps(cameraAngle)?viewportHeight:viewportWidth;}
    private int logicalHeight(){return PetRotation.swaps(cameraAngle)?viewportWidth:viewportHeight;}

    /** Test the last drawn frame, not the transparent rectangle of its overlay window. */
    public boolean containsPet(float x,float y) {
        if (repository.eyeTracking()) liveEffects.onTouch(x, y, frameBounds, android.os.SystemClock.uptimeMillis());
        if(x<0||y<0||x>=getWidth()||y>=getHeight())return false;
        float[] logical=PetRotation.logicalPoint(x+windowCrop.left,y+windowCrop.top,viewportWidth,viewportHeight,cameraAngle);x=logical[0];y=logical[1];
        if(tabHit)return true;
        Bitmap bitmap=hitBitmap;
        if(bitmap==null||bitmap.isRecycled())return vectorHit.contains((int)x,(int)y);
        float padding=2*getResources().getDisplayMetrics().density;
        try{
            for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++) {
                hitPoint[0]=x+dx*padding;hitPoint[1]=y+dy*padding;hitInverse.mapPoints(hitPoint);
                int px=(int)Math.floor(hitPoint[0]),py=(int)Math.floor(hitPoint[1]);
                if(hitSource.contains(px,py)&&Color.alpha(bitmap.getPixel(px,py))>=32)return true;
            }
            return false;
        }catch(IllegalStateException recycled){
            return vectorHit.contains((int)x,(int)y);
        }
    }
    private void bitmapHit(Bitmap frame,Rect source,RectF destination,float angle,float x,float y) {
        hitBitmap=frame;
        hitSource.set(source==null?new Rect(0,0,frame.getWidth(),frame.getHeight()):source);
        Matrix transform=new Matrix();transform.setRectToRect(new RectF(hitSource),destination,Matrix.ScaleToFit.FILL);
        transform.postRotate(angle);transform.postTranslate(x,y);transform.invert(hitInverse);hitForward.set(transform);
    }
    /** Reuse the last painted alpha hit region; never rescan pixels or resize the free window. */
    Rect freeArtworkBounds(int width,int height){
        if(!"full".equals(dockMode)||!"full".equals(lastTouchMode)||viewportWidth!=width||viewportHeight!=height||windowTouch.isEmpty())return new Rect(0,0,width,height);
        return new Rect(freeContentBounds.isEmpty()?windowTouch.getBounds():freeContentBounds);
    }
    Rect freePaintedBounds(int width,int height){
        if(!"full".equals(dockMode)||!"full".equals(lastTouchMode)||viewportWidth!=width||viewportHeight!=height||freePaintedBounds.isEmpty())return null;
        return new Rect(freePaintedBounds);
    }
    public String touchRegionStatus(){return touchWindow.status();}
    private Matrix physicalTransform(){Matrix matrix=new Matrix();if(cameraAngle==90){matrix.setRotate(90);matrix.postTranslate(viewportWidth,0);}else if(cameraAngle==180){matrix.setRotate(180);matrix.postTranslate(viewportWidth,viewportHeight);}else if(cameraAngle==270){matrix.setRotate(270);matrix.postTranslate(0,viewportHeight);}return matrix;}
    private void refreshTouchRegion(){
        Region next=new Region();Rect visual=new Rect();
        if(viewportWidth>0&&viewportHeight>0){
            if(hitBitmap!=null&&!hitBitmap.isRecycled()){
                Regions measured=frameRegions.get(hitBitmap);
                if(measured!=null){Matrix physical=physicalTransform();Matrix transform=new Matrix();transform.setConcat(physical,hitForward);next.set(measured.touchRegion(hitSource,transform,viewportWidth,viewportHeight,OverlayWindowMode.cropped(dockMode)));visual.set(measured.visualBounds);}
            }else{
                Path path=new Path();
                if(tabHit)path.addRoundRect(0,0,logicalWidth(),logicalHeight(),logicalWidth()/2f,logicalWidth()/2f,Path.Direction.CW);
                else vectorHit.getBoundaryPath(path);
                path.transform(physicalTransform());next.setPath(path,new Region(0,0,viewportWidth,viewportHeight));if(!next.isEmpty())visual.set(0,0,viewportWidth,viewportHeight);
            }
        }
        if(!dockRevealClip.isEmpty()){
            next.op(dockRevealClip,Region.Op.INTERSECT);
            if(!visual.intersect(dockRevealClip))visual.setEmpty();
        }
        freeContentBounds.setEmpty();freePaintedBounds.setEmpty();
        if("full".equals(dockMode)&&!next.isEmpty()){
            next.getBounds(freePaintedBounds);freeContentBounds.set(freePaintedBounds);
            // Union anchors were prepared once across the clip; do not drag by a narrow single pose.
            if(cameraAngle==0&&hitBitmap!=null&&!hitBitmap.isRecycled()){
                int left=Math.max(0,(int)Math.floor(frameBounds.left+bodyAnchorLeft*frameBounds.width()));
                int right=Math.min(viewportWidth,(int)Math.ceil(frameBounds.left+bodyAnchorRight*frameBounds.width()));
                if(right>left){freeContentBounds.left=left;freeContentBounds.right=right;}
            }
        }
        lastTouchMode=dockMode;
        if(!windowTouch.equals(next)){windowTouch.set(next);touchWindow.changed();}
        String key=windowCropKey();
        if(!artworkBounds.equals(visual)||!lastCropKey.equals(key)||artworkWidth!=viewportWidth||artworkHeight!=viewportHeight){
            artworkBounds.set(visual);lastCropKey=key;artworkWidth=viewportWidth;artworkHeight=viewportHeight;
            if(boundsChanged!=null)boundsChanged.run();
        }
    }
    private float bodyOffsetX(float width,float left,float right){
        if(screenAligned)return EdgeDock.contentOrigin(logicalWidth(),left*width,right*width,dockSide,true);
        return (logicalWidth()-width)/2;
    }
    private void vectorHit(boolean normal,boolean edge) {
        Path shape=new Path();Matrix transform=new Matrix();
        float baseWidth=Math.round(repository.size()*getResources().getDisplayMetrics().density),baseHeight=Math.round(repository.bodyHeight()*getResources().getDisplayMetrics().density);
        shape.addOval(28,32,172,162,Path.Direction.CW);
        if(edge) {
            float scale=repository.size()*getResources().getDisplayMetrics().density/200f*(normal?.55f:1f);
            double angle=Math.toRadians(EdgeDock.headTilt(dockSide));
            float radius=(float)Math.hypot(72*scale*Math.cos(angle),65*scale*Math.sin(angle));
            float x=EdgeDock.contentOrigin(logicalWidth(),-radius,radius,dockSide,false);
            transform.setTranslate(-100,-97);transform.postScale(scale,scale);transform.postRotate(EdgeDock.headTilt(dockSide));transform.postTranslate(x,logicalHeight()/2f);
        }else if(normal) {
            transform.setScale(.55f,.55f);transform.postTranslate(45,0);shape.transform(transform);transform.reset();
            shape.addRect(65,83,135,320,Path.Direction.CW);shape.addRect(44,145,156,247,Path.Direction.CW);
            transform.setScale(baseWidth/200f,baseHeight/330f);
            transform.postTranslate(bodyOffsetX(baseWidth,44/200f,156/200f),(logicalHeight()-baseHeight)/2);
        }else {
            shape.addPath(cloak);transform.setScale(baseWidth/200f,baseHeight/220f);
            transform.postTranslate(bodyOffsetX(baseWidth,28/200f,173/200f),(logicalHeight()-baseHeight)/2);
        }
        shape.transform(transform);vectorHit.setPath(shape,new Region(0,0,logicalWidth(),logicalHeight()));
    }
    private final Path cloak = new Path(), hair = new Path(), star = new Path();
    private final PetRepository repository;
    private final FrameStore store;
    private List<Bitmap> frames = new ArrayList<>();private int[] renderedDelays=new int[0];
    private static final class Regions {
        final Rect body,head,edge;final float[] left,right;
        final Region alpha=new Region(),visible=new Region(),transformed=new Region(),revealVisible=new Region();final Rect visualBounds=new Rect();
        final Rect lastSource=new Rect();final Matrix lastTransform=new Matrix();int lastWidth=-1,lastHeight=-1;boolean lastVisual;
        Regions(int[] body,int[] head,int[] edge,float[] left,float[] right,int[] runs,int[] visualRuns){this.body=rect(body);this.head=rect(head);this.edge=rect(edge);this.left=left;this.right=right;for(int i=0;i<runs.length;i+=4)alpha.op(runs[i],runs[i+1],runs[i+2],runs[i+3],Region.Op.UNION);for(int i=0;i<visualRuns.length;i+=4)visible.op(visualRuns[i],visualRuns[i+1],visualRuns[i+2],visualRuns[i+3],Region.Op.UNION);}
        Region touchRegion(Rect source,Matrix transform,int width,int height,boolean needVisual){
            if(lastWidth!=width||lastHeight!=height||!lastSource.equals(source)||!lastTransform.equals(transform)||lastVisual!=needVisual){
                Region clipped=new Region(alpha);clipped.op(source,Region.Op.INTERSECT);Path path=clipped.getBoundaryPath();path.transform(transform);
                if(needVisual){Region visual=new Region(visible);visual.op(source,Region.Op.INTERSECT);Path visualPath=visual.getBoundaryPath();visualPath.transform(transform);visual.setPath(visualPath,new Region(0,0,width,height));visualBounds.set(visual.getBounds());}else visualBounds.setEmpty();lastVisual=needVisual;
                transformed.setPath(path,new Region(0,0,width,height));lastSource.set(source);lastTransform.set(transform);lastWidth=width;lastHeight=height;
            }
            return transformed;
        }
        private static Rect rect(int[] b){return new Rect(b[0],b[1],b[2],b[3]);}
    }
    private static final java.util.concurrent.ExecutorService recycler=java.util.concurrent.Executors.newSingleThreadExecutor(task->{Thread thread=new Thread(()->{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);task.run();},"pet-frame-release");thread.setDaemon(true);return thread;});
    private static final class Clip {
        final String key,pack,source;final List<Bitmap> images;final java.util.Map<Bitmap,Regions> regions;final int[] delays;final float[] anchor,edgeAnchor;final boolean specific,complete,cacheable;final int count;final long bytes;
        Clip(String key,String pack,String source,List<Bitmap> images,java.util.Map<Bitmap,Regions> regions,int[] delays,float[] anchor,float[] edgeAnchor,boolean specific,boolean complete,boolean authored,int count){this.key=key;this.pack=pack;this.source=source;this.images=images;this.regions=regions;this.delays=delays;this.anchor=anchor;this.edgeAnchor=edgeAnchor;this.specific=specific;this.complete=complete;this.cacheable=FrameLoadPolicy.cacheable(complete,authored,images.size());this.count=count;long total=0;for(Bitmap b:images)total+=b.getAllocationByteCount()+4096L;this.bytes=total;}
        void discard(){List<Bitmap> old=new ArrayList<>(images);images.clear();regions.clear();recycler.execute(()->{for(Bitmap b:old)if(!b.isRecycled())b.recycle();});}
    }
    private final FrameCache<Clip> warmClips=new FrameCache<>(FrameLoadPolicy.cacheBytes(Runtime.getRuntime().maxMemory()),3,Clip::discard);
    private Clip activeClip;private String cacheIdentity="";private long cacheHits,cacheMisses,lastFullLoadMs;
    void clearWarmCache(){warmClips.clear();}
    org.json.JSONObject frameLoadDiagnostics(){return JsonData.object("hits",cacheHits,"misses",cacheMisses,"cachedBytes",warmClips.bytes(),"cachedClips",warmClips.size(),"activeBytes",activeClip==null?0:activeClip.bytes,"lastFullLoadMs",lastFullLoadMs,"loading",!framesInstalled||loadingFrames);}
    private void retireFrames(){hitBitmap=null;if(activeClip!=null){Clip old=activeClip;activeClip=null;if(old.cacheable&&old.key.startsWith(cacheIdentity+":"))warmClips.put(old.key,old,old.bytes);else old.discard();}else if(!frames.isEmpty()){List<Bitmap> old=new ArrayList<>(frames);recycler.execute(()->{for(Bitmap b:old)if(!b.isRecycled())b.recycle();});}frames=new ArrayList<>();frameRegions=new java.util.IdentityHashMap<>();renderedDelays=new int[0];}
    private void installClip(Clip clip,boolean partial){
        OverlayTrace.record("installClip","source",clip.source,"frames",clip.images.size(),
            "partial",partial,"edge",clip.specific,"anchorLeft",clip.anchor[0],"anchorRight",clip.anchor[1],
            "edgeLeft",clip.edgeAnchor[0],"edgeRight",clip.edgeAnchor[1]);
        retireFrames();activeClip=clip;renderedPack=clip.pack;frames=clip.images;frameRegions=clip.regions;renderedDelays=clip.delays;bodyAnchorLeft=clip.anchor[0];bodyAnchorRight=clip.anchor[1];loadedEdge=clip.specific;loadingFrames=partial;renderedSourceAction=clip.source;framesInstalled=true;installedAuthoredCount=clip.count;}
    private java.util.Map<Bitmap,Regions> frameRegions=new java.util.IdentityHashMap<>();
    private boolean screenAligned;
    private float bodyAnchorLeft,bodyAnchorRight=1;
    public void screenEdge(boolean aligned,int side){if(screenAligned!=aligned||dockSide!=side){screenAligned=aligned;dockSide=side;invalidate();}}
    private String loadedAction = "", loadedPack = "";
    private long loadedRevision = -1, loadedSequence=-1, animationStart;
    private String dockMode = "full";
    private boolean loadedEdge, loadedForEdge;
    private java.util.concurrent.ExecutorService loader=java.util.concurrent.Executors.newSingleThreadExecutor();
    private java.util.concurrent.Future<?> loadTask;
    private long loadGeneration;
    private final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());

    private int dockSide;
    private boolean dockRevealing;
    private long dockRevealStart;
    private int dockRevealY,dockRevealWidth,dockRevealHeight;
    private final Rect dockRevealSource=new Rect(),dockRevealClip=new Rect();

    boolean dockRevealActive(){return dockRevealing;}
    void startDockReveal(int previousScreenYDifference,int previousWidth,int previousHeight){
        if(repository.reduceMotion()||!loadedEdge||!ownsMaterial(repository.appearance(),EdgeDock.action(dockSide)))return;
        dockRevealing=true;
        dockRevealStart=-1;
        dockRevealY=previousScreenYDifference;dockRevealWidth=previousWidth;dockRevealHeight=previousHeight;
        invalidate();
    }
    private void finishDockReveal(){
        if(!dockRevealing)return;
        dockRevealing=false;
        if(boundsChanged!=null)boundsChanged.run();
    }

    public void dockMode(String mode, int side) {
        if(!"half".equals(mode)||dockSide!=side)finishDockReveal();
        dockMode = EdgeDock.mode(mode); dockSide = side;
        setContentDescription("half".equals(mode)?repository.petName()+"贴边半身。单击展开完整人物，拖动移动。":"full".equals(mode) ? repository.petName()+"。单击互动，双击悬浮聊天，连续四击打开看看外面，长按执行所选功能，拖动移动。" : repository.petName()+"贴边收起。单击展开，双击悬浮聊天，连续四击打开看看外面，长按执行所选功能，拖动移动。");
        invalidate();
    }
    private boolean loadingFrames,framesInstalled;
    private int installedAuthoredCount;
    private long presentedSequence=-1;
    private String renderedSourceAction="",renderedPack="";
    public boolean dragging;
    public PetView(Context context) { this(context, new FrameStore(context)); }
    private final PetLiveEffects liveEffects;
    private ChibiHeadLive2dRenderer chibiRenderer;
    private final RectF chibiHitBounds = new RectF();
    private final int[] screenLoc = new int[2];
    ChibiHeadLive2dRenderer chibiRenderer() {
        if (chibiRenderer == null) chibiRenderer = new ChibiHeadLive2dRenderer(getContext());
        return chibiRenderer;
    }
    boolean chibiOverlayActive() {
        return wallpaperInvalidator == null && repository.chibiLive2dOverlay() && chibiRenderer().ensureLoaded();
    }

    private void releaseChibi() {
        if (chibiRenderer != null) {
            chibiRenderer.release();
            chibiRenderer = null;
        }
    }

    public PetView(Context context, FrameStore store) {
        super(context);
        this.store = store;
        this.liveEffects = new PetLiveEffects(context);
        repository = PetRepository.get(context);
        touchWindow=new TouchableWindowRegion(this,this::physicalWindowTouch);
        // A crop offset and its surface size must become visible in the same frame.
        getViewTreeObserver().addOnPreDrawListener(()->{
            boolean ready=getWidth()==windowCrop.width()&&getHeight()==windowCrop.height();
            if(!ready&&layoutMismatch!=null)layoutMismatch.run();
            return ready;
        });
        setContentDescription(repository.petName()+"桌宠。单击互动，双击悬浮聊天，连续四击打开看看外面，长按执行所选功能，拖动移动。");
        cloak.moveTo(58, 129); cloak.cubicTo(31, 155, 33, 183, 28, 192);
        cloak.quadTo(52, 212, 71, 190); cloak.quadTo(100, 214, 124, 191);
        cloak.quadTo(147, 210, 173, 188); cloak.cubicTo(158, 169, 163, 143, 142, 129); cloak.close();
        hair.moveTo(45, 91); hair.cubicTo(45, 24, 154, 23, 157, 97);
        hair.lineTo(138, 72); hair.lineTo(126, 91); hair.lineTo(100, 68); hair.lineTo(82, 91);
        hair.lineTo(68, 73); hair.close();
        star.moveTo(99, 141); star.lineTo(104, 153); star.lineTo(117, 154);
        star.lineTo(107, 163); star.lineTo(110, 176); star.lineTo(99, 169);
        star.lineTo(88, 176); star.lineTo(91, 163); star.lineTo(81, 154); star.lineTo(94, 153); star.close();
    }
    private void color(String color) { paint.setColor(Color.parseColor(color)); paint.setStyle(Paint.Style.FILL); }
    private void ellipse(Canvas canvas, float l, float t, float r, float b, String color) {
        color(color); canvas.drawOval(l, t, r, b, paint);
    }
    private final Runnable animationFrame=()->{if(isAttachedToWindow()&&getVisibility()==VISIBLE)invalidate();};
    private boolean materialShown(){return activeClip!=null&&!frames.isEmpty()&&!chibiOverlayActive();}
    String displayPack(){return ActionScale.sourcePack(materialShown(),activeClip==null?"":activeClip.pack,repository.appearance());}
    int displayScale(){if(chibiOverlayActive())return 100;return EdgeDock.usesEdgeArtwork(dockMode)?100:ActionScale.displayed(materialShown(),materialShown()?repository.actionScale(displayPack(),activeClip.source):100);}
    boolean alignedMaterial(){org.json.JSONObject r=materialShown()?repository.catalog().item(displayPack(),activeClip.source):null;return r!=null&&r.optBoolean("alignEnabled",false);}
    private String alignmentViewportKey="";private int alignmentViewportPercent=100;
    int displayViewportScale(){
        if(chibiOverlayActive())return 100;
        int percent=displayScale();if(!alignedMaterial())return percent;
        org.json.JSONObject r=repository.catalog().item(displayPack(),activeClip.source);
        String key=activeClip.key+":"+r+":"+repository.size()+":"+getResources().getDisplayMetrics().densityDpi;
        if(key.equals(alignmentViewportKey))return alignmentViewportPercent;
        float density=getResources().getDisplayMetrics().density,w=repository.size()*density,h=displayBodyHeight()*density,needed=1;
        for(Bitmap frame:frames){Regions region=frameRegions.get(frame);if(region==null)continue;
            float[] b=ActionAlignment.bounds(w,h,h,frame.getWidth(),frame.getHeight(),percent,r.optInt("anchorX",50),r.optInt("anchorY",95),r.optInt("sizeTop",5));
            float left=b[0]+region.body.left*b[2]/frame.getWidth(),right=b[0]+region.body.right*b[2]/frame.getWidth();
            float top=b[1]+region.body.top*b[3]/frame.getHeight(),bottom=b[1]+region.body.bottom*b[3]/frame.getHeight();
            needed=Math.max(needed,Math.max(Math.max(w/2-left,right-w/2)*2/w,Math.max(h/2-top,bottom-h/2)*2/h));
        }
        alignmentViewportKey=key;alignmentViewportPercent=Math.min(200,Math.max(Math.max(100,percent),(int)Math.ceil(needed*100)));return alignmentViewportPercent;
    }
    float displayBodyHeight(){if(chibiOverlayActive())return repository.size();return Appearance.height(repository.size(),displayPack());}
    private boolean ownsMaterial(String pack,String action){return materialShown()&&pack.equals(activeClip.pack)&&action.equals(activeClip.source);}
    private int displayFps(String action){return materialShown()?repository.actionFps(displayPack(),activeClip.source):repository.actionFps(action);}
    private boolean useOriginalTiming(String action){return renderedDelays.length>0&&materialShown()&&repository.originalGif(displayPack(),activeClip.source);}
    private long animationDelay(String action){return Math.min(liveEffects.blinkDelay(android.os.SystemClock.uptimeMillis()),baseAnimationDelay(action));}
    private long baseAnimationDelay(String action){return repository.reduceMotion()?1000:useOriginalTiming(action)?FrameTiming.delay(android.os.SystemClock.uptimeMillis(),animationStart,renderedDelays,frames.size(),loadingFrames):Math.max(16,1000/displayFps(action));}
    private void scheduleAnimation(long delay){removeCallbacks(animationFrame);postDelayed(animationFrame,delay);}
    private long traceDrawAt;
    private String traceDrawState="";
    private void traceDraw(long began){
        long now=android.os.SystemClock.uptimeMillis();
        String state=dockMode+":"+dockSide+":"+loadedAction+":"+renderedSourceAction+":"+loadGeneration+":"+loadingFrames+":"+dockRevealing+":"+dragging;
        if(state.equals(traceDrawState)&&now-began<32&&(!(dockRevealing||dragging)||now-traceDrawAt<50))return;
        traceDrawState=state;traceDrawAt=now;
        int[] location=new int[2];getLocationOnScreen(location);
        OverlayTrace.record("draw","state",state,"elapsedMs",now-began,
            "screenX",location[0],"screenY",location[1],"viewWidth",getWidth(),"viewHeight",getHeight(),
            "viewportWidth",viewportWidth,"viewportHeight",viewportHeight,"crop",windowCrop.toShortString(),
            "source",hitSource.toShortString(),"destination",frameBounds.toShortString(),
            "visible",artworkBounds.toShortString(),"frameCount",frames.size(),"specificEdge",loadedEdge,
            "originalTiming",renderedDelays.length>0);
    }
    @Override protected void onDraw(Canvas canvas){
        long began=android.os.SystemClock.uptimeMillis();
        super.onDraw(canvas);int save=canvas.save();
        try{
            canvas.translate(-windowCrop.left,-windowCrop.top);
            if(cameraAngle==90){canvas.translate(viewportWidth,0);canvas.rotate(90);}
            else if(cameraAngle==180){canvas.translate(viewportWidth,viewportHeight);canvas.rotate(180);}
            else if(cameraAngle==270){canvas.translate(0,viewportHeight);canvas.rotate(270);}
            drawPet(canvas);
        }finally{canvas.restoreToCount(save);if(wallpaperInvalidator==null){refreshTouchRegion();traceDraw(began);}}
    }
    private void drawPet(Canvas canvas) {
        Bitmap previousFrame=hitBitmap;
        hitBitmap=null;vectorHit.setEmpty();tabHit=false;dockRevealClip.setEmpty();
        if (!repository.chibiLive2dOverlay()) releaseChibi();
        if ("tab".equals(dockMode)) {
            tabHit=true;
            color("#8F7CA4"); canvas.drawRoundRect(0, 0, logicalWidth(), logicalHeight(), logicalWidth() / 2f, logicalWidth() / 2f, paint);
            color("#FFF9FF"); paint.setTextSize(logicalWidth() * .65f); paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(dockSide == 0 ? "›" : "‹", logicalWidth() / 2f, logicalHeight() / 2f + paint.getTextSize() * .35f, paint);
            paint.setTextAlign(Paint.Align.LEFT); return;
        }
        if (chibiOverlayActive()) {
            ChibiHeadLive2dRenderer chibi = chibiRenderer();
            chibiHitBounds.setEmpty();
            getLocationOnScreen(screenLoc);
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            String curAction = viewAction();
            boolean speakingNow = SpeechMouthLevel.isFresh(android.os.SystemClock.uptimeMillis())
                    || PetLiveEffects.isSpeaking(curAction, repository.actionTrigger(curAction), repository.actionName(curAction));
            float baseSizePx = repository.size() * dm.density;
            chibi.draw(canvas, logicalWidth(), logicalHeight(), baseSizePx, screenLoc[0], screenLoc[1],
                    dm.widthPixels, dm.heightPixels, dockMode, dockSide, dragging, speakingNow,
                    repository.eyeTracking(), repository.naturalBlink(), repository.expressionOverlay(),
                    repository.audioLipSync(), repository.reduceMotion(), chibiHitBounds);
            if (!chibiHitBounds.isEmpty()) {
                vectorHit.set(Math.round(chibiHitBounds.left), Math.round(chibiHitBounds.top),
                        Math.round(chibiHitBounds.right), Math.round(chibiHitBounds.bottom));
            } else {
                vectorHit.set(0, 0, logicalWidth(), logicalHeight());
            }
            long sequence = viewSequence();
            if (!dragging && sequence != presentedSequence) {
                viewReady(curAction, sequence, 0);
                presentedSequence = sequence;
            }
            if (isAttachedToWindow() && getVisibility() == VISIBLE && (!repository.reduceMotion() || chibi.isBusyWithMotion())) {
                postInvalidateOnAnimation();
            }
            return;
        }
        String action = dragging ? repository.passiveAction("drag") : viewAction();
        String pack = repository.appearance();
        boolean normal = "normal".equals(pack);
        boolean edge = EdgeDock.usesEdgeArtwork(dockMode);
        action=EdgeDock.displayAction(dockMode,dockSide,action);
        if (!pack.equals(loadedPack) || !action.equals(loadedAction) || loadedRevision != store.revision() || loadedForEdge!=edge) {
            loadedPack=pack;loadedAction=action;loadedForEdge=edge;loadedRevision=store.revision();
            scheduleFrames(pack,action,edge,loadedRevision);
        }
        int visualScale=displayScale();String visualPack=displayPack();
        int drawingViewport=displayViewportScale();
        if(visualScale!=lastDrawingScale||drawingViewport!=lastDrawingViewport||!visualPack.equals(lastDrawingPack)){lastDrawingViewport=drawingViewport;lastDrawingScale=visualScale;lastDrawingPack=visualPack;PetService.actionSizeChanged(this);}
        long now = android.os.SystemClock.uptimeMillis();
        if(loadedSequence!=viewSequence()){loadedSequence=viewSequence();if(!edge&&framesInstalled&&ownsMaterial(pack,action))animationStart=now;}
        // Start the action's dwell only when its frames (or explicit fallback) can be drawn.
        long sequence=viewSequence();
        if(!edge&&!dragging&&framesInstalled&&action.equals(loadedAction)&&sequence!=presentedSequence){
            viewReady(action,sequence,installedAuthoredCount);
            presentedSequence=sequence;if(ownsMaterial(pack,action)||!materialShown())animationStart=now;
            if(loadingFrames&&installedAuthoredCount>0)viewWaiting(action,sequence);
        }
        if(dockRevealing&&(!edge||!loadedEdge||!ownsMaterial(pack,action)))finishDockReveal();
        if (!frames.isEmpty()) {
            String actionTrigger=repository.actionTrigger(action),actionName=repository.actionName(action);
            boolean lipSync=!edge&&repository.audioLipSync()&&frames.size()>=2&&PetLiveEffects.isSpeaking(action,actionTrigger,actionName)&&SpeechMouthLevel.isFresh(now);
            int index=lipSync?SpeechMouthLevel.selectFrame(frames.size(),now):(useOriginalTiming(action)?FrameTiming.index(now,animationStart,renderedDelays,frames.size(),loadingFrames,repository.reduceMotion()):ActionPlayback.index(now,animationStart,displayFps(action),frames.size(),loadingFrames,repository.reduceMotion()));
            Bitmap frame = frames.get(index);
            if(!edge&&loadedEdge&&dragging&&previousFrame!=null&&!previousFrame.isRecycled()&&!hitSource.isEmpty()){
                // Keep the displayed dock pose attached to the moving window until
                // the requested body material is ready, preserving its crop and scale.
                canvas.drawBitmap(previousFrame,hitSource,frameBounds,paint);
                bitmapHit(previousFrame,hitSource,frameBounds,0,0,0);
                if(isAttachedToWindow()&&getVisibility()==VISIBLE)scheduleAnimation(16);
                return;
            }
            if (edge) {
                if(loadedEdge&&ownsMaterial(pack,action)) {
                    boolean revealed="half".equals(dockMode);
                    float fullWidth=repository.size()*getResources().getDisplayMetrics().density;
                    float fit=EdgeDock.frameScale(fullWidth,displayBodyHeight()*getResources().getDisplayMetrics().density,frame.getWidth(),frame.getHeight());
                    Regions region=frameRegions.get(frame);
                    Rect content=revealed?region.body:region.edge;
                    float x=revealed
                        ?EdgeDock.contentOrigin(logicalWidth(),0,content.width()*fit,dockSide,true)
                        :EdgeDock.peekArtworkX(logicalWidth(),content.left,frame.getWidth(),fit,activeClip.edgeAnchor,dockSide);
                    float y=0;
                    if(dockRevealing){
                        if(dockRevealStart<0)dockRevealStart=now;
                        float progress=repository.reduceMotion()?1:EdgeDock.revealProgress(now-dockRevealStart);
                        if(progress>=1)finishDockReveal();
                        else{
                            float bodyProgress=progress;
                            content=dockRevealSource;
                            content.set(Math.round(EdgeDock.blend(region.edge.left,region.body.left,bodyProgress)),
                                Math.round(EdgeDock.blend(region.edge.top,region.body.top,bodyProgress)),
                                Math.round(EdgeDock.blend(region.edge.right,region.body.right,bodyProgress)),
                                Math.round(EdgeDock.blend(region.edge.bottom,region.body.bottom,bodyProgress)));
                            float start=EdgeDock.peekArtworkX(logicalWidth(),region.edge.left,frame.getWidth(),fit,activeClip.edgeAnchor,dockSide);
                            x=EdgeDock.revealArtworkX(logicalWidth(),start,(content.left-region.edge.left)*fit,
                                region.body.width()*fit,(content.left-region.body.left)*fit,content.width()*fit,dockSide,progress);
                            y=EdgeDock.blend(dockRevealY,0,progress);
                            int clipWidth=Math.round(EdgeDock.blend(dockRevealWidth,logicalWidth(),progress));
                            int clipHeight=Math.round(EdgeDock.blend(dockRevealHeight,logicalHeight(),progress));
                            int clipX=dockSide==0?0:logicalWidth()-clipWidth;
                            int clipY=Math.round(y);
                            dockRevealClip.set(clipX,clipY,clipX+clipWidth,clipY+clipHeight);
                            // Match the visible rows after the final reveal clip, then anchor
                            // their outside edge using the same rule on both screen sides.
                            region.revealVisible.set(region.visible);
                            region.revealVisible.op(content,Region.Op.INTERSECT);
                            int visibleTop=content.top+(int)Math.ceil((clipY-y)/fit);
                            int visibleBottom=content.top+(int)Math.floor((clipY+clipHeight-y)/fit);
                            region.revealVisible.op(content.left,visibleTop,content.right,visibleBottom,Region.Op.INTERSECT);
                            if(!region.revealVisible.isEmpty()){
                                Rect visible=region.revealVisible.getBounds();
                                x=EdgeDock.keepVisibleAtEdge(x,logicalWidth(),(visible.left-content.left)*fit,
                                    (visible.right-content.left)*fit,dockSide);
                            }
                        }
                    }
                    frameBounds.set(x,y,x+content.width()*fit,y+content.height()*fit);
                    int saved=canvas.save();
                    if(!dockRevealClip.isEmpty())canvas.clipRect(dockRevealClip);
                    canvas.drawBitmap(frame,content,frameBounds,paint);
                    canvas.restoreToCount(saved);
                    bitmapHit(frame,content,frameBounds,0,0,0);
                    if(isAttachedToWindow()&&getVisibility()==VISIBLE){
                        if(dockRevealing)postInvalidateOnAnimation();
                        else scheduleAnimation(animationDelay(action));
                    }
                    return;
                }
                headSource.set(frameRegions.get(frame).head);
                float size = logicalHeight(), scale = EdgeDock.frameScale(repository.size()*getResources().getDisplayMetrics().density,displayBodyHeight()*getResources().getDisplayMetrics().density,frame.getWidth(),frame.getHeight());
                float w = headSource.width() * scale, h = headSource.height() * scale;
                float[] rotated=dockSide==0?frameRegions.get(frame).left:frameRegions.get(frame).right;
                float x=EdgeDock.contentOrigin(logicalWidth(),rotated[0]*scale,rotated[2]*scale,dockSide,false);
                float y=(size-(rotated[1]+rotated[3])*scale)/2;
                frameBounds.set(-w/2,-h/2,w/2,h/2);
                canvas.save();canvas.translate(x,y);canvas.rotate(EdgeDock.headTilt(dockSide));canvas.drawBitmap(frame,headSource,frameBounds,paint);canvas.restore();
                bitmapHit(frame,headSource,frameBounds,EdgeDock.headTilt(dockSide),x,y);
                if (isAttachedToWindow() && getVisibility() == VISIBLE) scheduleAnimation(animationDelay(action));
                return;
            }
            float density=getResources().getDisplayMetrics().density;float scale=EdgeDock.frameScale(repository.size()*density,displayBodyHeight()*density,frame.getWidth(),frame.getHeight())*visualScale/100f;
            float w = frame.getWidth() * scale, h = frame.getHeight() * scale;
            float x=bodyOffsetX(w,bodyAnchorLeft,bodyAnchorRight);
            frameBounds.set(x,(logicalHeight()-h)/2,x+w,(logicalHeight()+h)/2);
            org.json.JSONObject alignment=materialShown()?repository.catalog().item(displayPack(),activeClip.source):null;
            if(alignment!=null&&alignment.optBoolean("alignEnabled",false)){
                float[] b=ActionAlignment.bounds(logicalWidth(),logicalHeight(),displayBodyHeight()*density,frame.getWidth(),frame.getHeight(),visualScale,alignment.optInt("anchorX",50),alignment.optInt("anchorY",95),alignment.optInt("sizeTop",5));
                if(screenAligned)b[0]=bodyOffsetX(b[2],bodyAnchorLeft,bodyAnchorRight);
                frameBounds.set(b[0],b[1],b[0]+b[2],b[1]+b[3]);
            }
            int[] viewLoc=new int[2];getLocationOnScreen(viewLoc);
            android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
            boolean liveAnimate=liveEffects.drawFrameAndEffects(canvas,frame,frameBounds,action,actionTrigger,actionName,now,viewLoc[0],viewLoc[1],dm.widthPixels,dm.heightPixels,false,dragging,repository.reduceMotion(),repository.eyeTracking(),repository.expressionOverlay(),repository.naturalBlink()&&frames.size()==1);
            bitmapHit(frame,null,frameBounds,0,0,0);
            if((liveAnimate||lipSync)&&isAttachedToWindow()&&getVisibility()==VISIBLE&&!repository.reduceMotion())postInvalidateOnAnimation();
        } else {
            // Imported art is decoding; do not flash the sample puppet in the meantime.
            if(!framesInstalled&&FrameFallback.imported(store.counts(pack))){if(isAttachedToWindow())scheduleAnimation(100);return;}
            vectorHit(normal,edge);
            canvas.save();
            boolean head = edge;
            if(head){
                float scale=repository.size()*getResources().getDisplayMetrics().density/200f*(normal?.55f:1f);
                double angle=Math.toRadians(EdgeDock.headTilt(dockSide));
                float radius=(float)Math.hypot(72*scale*Math.cos(angle),65*scale*Math.sin(angle));
                float x=EdgeDock.contentOrigin(logicalWidth(),-radius,radius,dockSide,false);
                canvas.translate(x,logicalHeight()/2f);canvas.rotate(EdgeDock.headTilt(dockSide));canvas.scale(scale,scale);canvas.translate(-100,-97);
            }
            else if (normal) {
                float baseWidth=Math.round(repository.size()*getResources().getDisplayMetrics().density),baseHeight=Math.round(repository.bodyHeight()*getResources().getDisplayMetrics().density);
                canvas.translate(bodyOffsetX(baseWidth,44/200f,156/200f),(logicalHeight()-baseHeight)/2);
                canvas.scale(baseWidth / 200f, baseHeight / 330f);
                normalBody(canvas);
                canvas.translate(45, 0); canvas.scale(.55f, .55f); head = true;
            } else {float baseWidth=Math.round(repository.size()*getResources().getDisplayMetrics().density),baseHeight=Math.round(repository.bodyHeight()*getResources().getDisplayMetrics().density);canvas.translate(bodyOffsetX(baseWidth,28/200f,173/200f),(logicalHeight()-baseHeight)/2);canvas.scale(baseWidth/200f,baseHeight/220f);}
            boolean sleep = "sleep".equals(action);
            float bob = head || repository.reduceMotion() || sleep ? 0 : (float) Math.sin(now / 450.0) * 3;
            if (!head) ellipse(canvas, 42, 197, 160, 210, "#22726094");
            canvas.translate(0, bob);
            if (!head && ("walk".equals(action) || "drag".equals(action))) canvas.rotate((float) Math.sin(now / 150.0) * 6, 100, 190);
            ellipse(canvas, 28, 32, 172, 162, "#605076");
            color("#66547D");
            if (!head) canvas.drawPath(cloak, paint);
            ellipse(canvas, 41, 36, 159, 151, "#EBE6F4");
            ellipse(canvas, 52, 58, 148, 147, "#F9EBE3");
            color("#E8E1F0");
            canvas.drawPath(hair, paint);
            ellipse(canvas, 59, 113, 78, 124, "#F1C5C9"); ellipse(canvas, 121, 113, 140, 124, "#F1C5C9");
            color("#51445F"); paint.setStrokeWidth(4); paint.setStrokeCap(Paint.Cap.ROUND);
            if (sleep) { canvas.drawLine(76, 105, 87, 107, paint); canvas.drawLine(113, 107, 124, 105, paint); }
            else { canvas.drawRoundRect(76, 98, 84, 113, 4, 4, paint); canvas.drawRoundRect(116, 98, 124, 113, 4, 4, paint); }
            paint.setStyle(Paint.Style.STROKE); canvas.drawArc(91, 114, 110, 128, 20, 140, false, paint);
            color("#D9C29C");
            if (!head) canvas.drawPath(star, paint);
            if (!head && sleep) { color("#736193"); paint.setTextSize(25); canvas.drawText("z", 151, 40, paint); canvas.drawText("z", 169, 23, paint); }
            if (!head && ("touch".equals(action) || "happy".equals(action))) { color("#C98FAD"); paint.setTextSize(28); canvas.drawText("♥", 153, 35, paint); }
            if (!head && "feed".equals(action)) { ellipse(canvas, 121, 151, 159, 181, "#D4B590"); ellipse(canvas, 131, 158, 136, 163, "#806657"); ellipse(canvas, 144, 169, 149, 174, "#806657"); }
            canvas.restore();
        }
        if (isAttachedToWindow() && getVisibility() == VISIBLE) scheduleAnimation(animationDelay(action));
    }
    boolean hasDockArtwork(int side){
        return store.frameCount(repository.appearance(),EdgeDock.action(side))>0;
    }

    private void scheduleFrames(String pack,String action,boolean edge,long revision){
        long sequence=viewSequence();viewWaiting(action,sequence);framesInstalled=false;
        org.json.JSONObject rule=repository.catalog().item(pack,action);
        final boolean completeAction=ActionPlayback.requiresComplete(rule==null?"":rule.optString("trigger"));
        long generation=++loadGeneration;if(loadTask!=null)loadTask.cancel(true);
        String identity=pack+":"+revision+":"+repository.size()+":"+getResources().getDisplayMetrics().densityDpi;
        if(!identity.equals(cacheIdentity)){warmClips.clear();cacheIdentity=identity;}
        final String clipKey=identity+":"+action+":"+edge;
        if(activeClip!=null&&activeClip.complete&&activeClip.key.startsWith(identity+":")&&activeClip.key.endsWith(":"+edge)&&pack.equals(activeClip.pack)){
            int authored=store.frameCount(pack,action);
            String source=authored>0?action:store.fallbackAction(pack,action);
            if(source.equals(activeClip.source)){framesInstalled=true;loadingFrames=false;installedAuthoredCount=authored;cacheHits++;lastFullLoadMs=0;invalidate();return;}
        }
        Clip ready=warmClips.take(clipKey);if(ready!=null){cacheHits++;installClip(ready,false);animationStart=android.os.SystemClock.uptimeMillis();lastFullLoadMs=0;invalidate();return;}
        cacheMisses++;final long began=android.os.SystemClock.uptimeMillis();
        if(loader.isShutdown())loader=java.util.concurrent.Executors.newSingleThreadExecutor();
        loadTask=loader.submit(()->{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            int[] sourceTiming=store.frameDurations(pack,action);
            boolean staged=FrameLoadPolicy.staged(edge,completeAction,sourceTiming.length==0&&store.largeSheet(pack,action),sourceTiming.length>0);
            boolean visible=false,authoredVisible=false;
            for(int stage=0;stage<2;stage++){
                if(Thread.currentThread().isInterrupted())return;
                boolean initial=staged&&stage==0;
                List<Bitmap> next=initial?store.loadInitial(pack,action,false):store.load(pack,action,false);
                int[] timing=sourceTiming;java.util.Map<Bitmap,Regions> regions=measureFrames(next,"normal".equals(pack),timing.length>0,edge);
                if(!FrameLoadPolicy.wholeGifReady(timing.length,next.size())){for(Bitmap bitmap:next)bitmap.recycle();next.clear();regions.clear();}
                // An empty prefix can be transparent while later authored frames are valid.
                // Resolve the whole action before declaring its art missing/unreadable.
                if(ActionPlayback.needsFullProbe(initial,next.size(),store.frameCount(pack,action)))continue;
                boolean specific=edge&&EdgeDock.dedicatedArtwork(action)&&!next.isEmpty(),usedIdle=false;String fallback="idle";
                if(next.isEmpty()&&!Thread.currentThread().isInterrupted()){
                    fallback=store.fallbackAction(pack,action);
                    if(!fallback.isEmpty()){usedIdle=true;next=initial?store.loadInitial(pack,fallback,false):store.load(pack,fallback,false);timing=store.frameDurations(pack,fallback);regions=measureFrames(next,"normal".equals(pack),timing.length>0,edge);if(!FrameLoadPolicy.wholeGifReady(timing.length,next.size())){for(Bitmap bitmap:next)bitmap.recycle();next.clear();regions.clear();}}
                }
                List<Bitmap> result=next;java.util.Map<Bitmap,Regions> measured=regions;final int[] decodedDelays=timing;
                if(Thread.currentThread().isInterrupted()){for(Bitmap frame:result)frame.recycle();return;}
                // A later failed decode must not erase the first valid frame already shown.
                if(stage==1&&visible&&(result.isEmpty()||usedIdle&&authoredVisible)){
                    for(Bitmap frame:result)frame.recycle();
                    main.post(()->{
                        if(generation!=loadGeneration||(!isAttachedToWindow()&&wallpaperInvalidator==null)||revision!=store.revision())return;
                        long now=android.os.SystemClock.uptimeMillis();
                        if(presentedSequence==viewSequence()){
                            long resumed=useOriginalTiming(action)?FrameTiming.resume(now,animationStart,renderedDelays,frames.size()):ActionPlayback.resumeStart(now,animationStart,displayFps(action),frames.size());
                            viewExtend(action,pack,viewSequence(),Math.max(0,resumed-animationStart));animationStart=resumed;
                        }
                        loadingFrames=false;invalidate();
                    });
                    return;
                }
                visible|=!result.isEmpty();authoredVisible|=!usedIdle&&!result.isEmpty();
                boolean first=stage==0;
                int[][] anchorFrames=new int[result.size()][3];
                int[][] edgeFrames=specific?new int[result.size()][3]:null;
                int anchorCount=0;
                for(Bitmap frame:result){
                    Regions region=measured.get(frame);
                    if(specific&&region.visible.isEmpty())continue;
                    anchorFrames[anchorCount]=new int[]{frame.getWidth(),region.body.left,region.body.right};
                    if(specific)edgeFrames[anchorCount]=new int[]{frame.getWidth(),region.edge.left,region.edge.right};
                    anchorCount++;
                }
                float[] anchor=SpriteBounds.motionAnchor(anchorCount==anchorFrames.length?anchorFrames:java.util.Arrays.copyOf(anchorFrames,anchorCount));
                float[] edgeAnchor=specific?SpriteBounds.motionAnchor(java.util.Arrays.copyOf(edgeFrames,anchorCount)):anchor;
                int count=store.frameCount(pack,usedIdle?fallback:action),authoredCount=usedIdle?0:count;
                boolean partial=FrameLoadPolicy.partial(initial,count,result.size(),timing.length>0);
                String source=usedIdle?fallback:action;
                long warmed=0;for(int i=0;i<result.size();i++){Bitmap bitmap=result.get(i);long bytes=bitmap.getAllocationByteCount();if(!FrameLoadPolicy.warm(i,warmed,bytes))break;try{bitmap.prepareToDraw();}catch(RuntimeException|OutOfMemoryError unavailable){break;}warmed+=bytes;}
                final boolean authored=!usedIdle;
                main.post(()->{
                    if(generation!=loadGeneration||(!isAttachedToWindow()&&wallpaperInvalidator==null)||revision!=store.revision()){recycler.execute(()->{for(Bitmap frame:result)if(!frame.isRecycled())frame.recycle();});return;}
                    long now=android.os.SystemClock.uptimeMillis();
                    if(!first&&loadingFrames&&source.equals(renderedSourceAction)&&presentedSequence==viewSequence()){
                        long resumed=useOriginalTiming(action)?FrameTiming.resume(now,animationStart,renderedDelays,frames.size()):ActionPlayback.resumeStart(now,animationStart,displayFps(action),frames.size());
                        viewExtend(action,pack,viewSequence(),Math.max(0,resumed-animationStart));animationStart=resumed;
                    }
                    if(result.isEmpty()&&FrameFallback.retain(!frames.isEmpty(),pack.equals(renderedPack),FrameFallback.imported(store.counts(pack)))){
                        // A transient decode failure must not erase a working custom role.
                        framesInstalled=true;installedAuthoredCount=0;loadingFrames=false;invalidate();return;
                    }
                    boolean retainClock=materialShown()&&pack.equals(activeClip.pack)&&source.equals(activeClip.source)&&!source.equals(action);
                    installClip(new Clip(clipKey,pack,source,result,measured,decodedDelays,anchor,edgeAnchor,specific,!partial,authored,authoredCount),partial);if(!partial)lastFullLoadMs=android.os.SystemClock.uptimeMillis()-began;
                    if(first&&!retainClock)animationStart=now;invalidate();
                });
                if(!partial)return;
            }
        });
    }
    private java.util.Map<Bitmap,Regions> measureFrames(List<Bitmap> images,boolean normal,boolean keepBlank,boolean edgeMode) {
        java.util.Map<Bitmap,Regions> regions=new java.util.IdentityHashMap<>();
        java.util.Iterator<Bitmap> it=images.iterator();int[] pixels=null;
        while(it.hasNext()){
            Bitmap frame=it.next();
            if(Thread.currentThread().isInterrupted())break;
            try {
                int width=frame.getWidth(),height=frame.getHeight();if(pixels==null||pixels.length!=width*height)pixels=new int[width*height];
                frame.getPixels(pixels,0,width,0,0,width,height);
                int[] body=SpriteBounds.occupied(width,height,pixels),head=edgeMode?SpriteBounds.head(width,height,pixels,normal):body;
                if(body==null){if(!keepBlank){frame.recycle();it.remove();continue;}body=new int[]{0,0,width,height};head=body.clone();}
                int size=repository.size();float scale=EdgeDock.frameScale(size,Appearance.height(size,normal?"normal":"q"),width,height);
                float visibleHeight=EdgeDock.height(size,"head")/scale;
                int[] edge=edgeMode?SpriteBounds.edge(width,height,pixels,(int)Math.ceil(visibleHeight)):body;if(edge==null)edge=body.clone();
                regions.put(frame,new Regions(body,head,edge,edgeMode?rotatedBounds(width,pixels,head,18,visibleHeight):new float[]{0,0,0,0},edgeMode?rotatedBounds(width,pixels,head,-18,visibleHeight):new float[]{0,0,0,0},AlphaTouchMask.runs(width,height,pixels),edgeMode?AlphaTouchMask.runs(width,height,pixels,1):new int[0]));
            }catch(RuntimeException|OutOfMemoryError unreadable){frame.recycle();it.remove();}
        }
        return regions;
    }
    private static float[] rotatedBounds(int width,int[] pixels,int[] head,float angle,float height){float[] result=SpriteBounds.rotated(width,pixels,head,angle,height);return Float.isFinite(result[0])?result:new float[]{0,0,head[2]-head[0],head[3]-head[1]};}
    private void normalBody(Canvas canvas) {
        ellipse(canvas, 44, 319, 156, 329, "#22726094");
        color("#51445F"); canvas.drawRoundRect(69, 245, 88, 319, 7, 7, paint); canvas.drawRoundRect(112, 245, 131, 319, 7, 7, paint);
        color("#66547D"); Path body = new Path(); body.moveTo(79, 78); body.lineTo(121, 78);
        body.cubicTo(136, 128, 135, 190, 156, 269); body.quadTo(100, 283, 44, 269); body.cubicTo(65, 190, 64, 128, 79, 78); body.close(); canvas.drawPath(body, paint);
        color("#8F7CA4"); canvas.drawRoundRect(52, 104, 71, 207, 9, 9, paint); canvas.drawRoundRect(129, 104, 148, 207, 9, 9, paint);
        ellipse(canvas, 52, 198, 70, 216, "#F9EBE3"); ellipse(canvas, 130, 198, 148, 216, "#F9EBE3");
        canvas.save(); canvas.translate(0, -36); color("#D9C29C"); canvas.drawPath(star, paint); canvas.restore();
    }
    public boolean authoredReady(String pack,String action,long sequence){return framesInstalled&&pack.equals(loadedPack)&&action.equals(loadedAction)&&action.equals(renderedSourceAction)&&!frames.isEmpty()&&loadedSequence==sequence;}
    public boolean resolvedFallback(String pack,String action){return framesInstalled&&pack.equals(loadedPack)&&action.equals(loadedAction)&&(!action.equals(renderedSourceAction)||frames.isEmpty());}
    public void release(){hitBitmap=null;warmClips.clear();if(activeClip!=null){activeClip.discard();activeClip=null;}else if(!frames.isEmpty()){List<Bitmap> old=new ArrayList<>(frames);recycler.execute(()->{for(Bitmap b:old)if(!b.isRecycled())b.recycle();});}frames=new ArrayList<>();frameRegions=new java.util.IdentityHashMap<>();renderedDelays=new int[0];}
    @Override public boolean performClick() { super.performClick(); return true; }
    void releaseWindowResources(){releaseChibi();removeCallbacks(animationFrame);if(wallpaperInvalidator==null)repository.cancelFrameWait();loadGeneration++;if(loadTask!=null)loadTask.cancel(true);loader.shutdownNow();release();liveEffects.release();loadedAction="";}
    @Override protected void onDetachedFromWindow(){super.onDetachedFromWindow();releaseWindowResources();}
}

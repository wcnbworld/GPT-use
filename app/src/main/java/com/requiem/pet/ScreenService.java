package com.requiem.pet;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.util.*;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

/** Explicit MediaProjection session. Frames stay in memory and are cleared on stop. */
public final class ScreenService extends Service {
    public static final String STOP_TOGETHER="com.requiem.pet.STOP_TOGETHER";
    public static final String STOP = "com.requiem.pet.STOP_SCREEN";
    public static volatile boolean active;
    public static volatile String status = "未共享画面";
    private static Frame latestFrame;
    private static long session;
    private static final ScreenChangePolicy changes = new ScreenChangePolicy();
    private static volatile ScreenService current;
    public interface FrameListener { void complete(Frame frame); }
    public static void freshFrame(FrameListener listener) {
        ScreenService service = current;
        if (service == null || !active) { listener.complete(null); return; }
        service.main.post(()->{
            service.quickExpiry.cancel();service.main.removeCallbacks(service.closeQuickCapture);
            unlocked=service.deviceUnlocked();
            if(service!=current||!active||!unlocked||OutsideCameraActivity.isActive()||service.ai.cloudAuthUi()){listener.complete(null);return;}
            long hiddenAt=PetService.hasCaptureOverlay()||VoiceCaptureActivity.hasCaptureWindow()?System.nanoTime():0;
            Runnable restore;
            Runnable restorePet;
            try{restorePet=PetService.hideForCapture();}catch(RuntimeException failure){listener.complete(null);return;}
            try{Runnable restoreVoice=VoiceCaptureActivity.hideForScreenCapture();restore=()->{try{restoreVoice.run();}finally{restorePet.run();}};}
            catch(RuntimeException failure){restorePet.run();listener.complete(null);return;}
            // Let the compositor remove our surfaces and let the keyboard dismissal settle.
            service.main.postDelayed(()->service.requestFrame(frame->{
                try{restore.run();}finally{listener.complete(frame);}
            },hiddenAt),500);
        });
    }
    static synchronized long currentSession() { return session; }
    public static final class Frame {
        final String image;
        final ScreenChangePolicy.Signature signature;
        final long session;
        final boolean blank;
        final ForegroundContext.Info app;
        Frame(String image, ScreenChangePolicy.Signature signature, long session,ForegroundContext.Info app) {
            this.app=app;this.image = image; this.signature = signature; this.session = session; this.blank = ScreenChangePolicy.blank(signature);
        }
    }
    public static synchronized Frame sharedFrame(boolean onlyChanged) {
        if (OutsideCameraActivity.isActive() || !active || !unlocked || latestFrame == null) return null;
        return onlyChanged && (latestFrame.blank || !changes.needsAnalysis(latestFrame.signature)) ? null : latestFrame;
    }
    public static String frame() { Frame frame = sharedFrame(false); return frame == null ? null : frame.image; }
    public static synchronized void observed(Frame frame) {
        if (active && unlocked && frame != null && frame.session == session) changes.observed(frame.signature);
    }
    static void outsideChanged(){clearFrames();if(active)status=OutsideCameraActivity.isActive()?"看看外面显示中，暂停读取手机屏幕":"已授权，等待新画面";}
    private boolean deviceUnlocked(){return ((PowerManager)getSystemService(POWER_SERVICE)).isInteractive()&&!((KeyguardManager)getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked();}
    static String uiStatus(){return active&&OutsideCameraActivity.isActive()?"看看外面显示中，暂停读取手机屏幕":status;}
    private static synchronized void clearFrames() { latestFrame = null; changes.reset(); session++; }
    public static org.json.JSONObject diagnostics() {
        ScreenService service = current;
        Frame captured;synchronized(ScreenService.class){captured=latestFrame;}
        return JsonData.object("width", service == null ? 0 : service.captureWidth, "height", service == null ? 0 : service.captureHeight,
            "resizeCount", service == null ? 0 : service.resizeCount,"sampledFrames",service==null?0:service.sampledFrames,"stableFrameSkips",service==null?0:service.stableFrameSkips,"encodedFrames",service==null?0:service.encodedFrames, "nearBlack", screenBlank(),"app",captured==null?ForegroundContext.unknown("unavailable").json():captured.app.json());
    }
    public static synchronized boolean screenBlank() { return latestFrame != null && latestFrame.blank; }
    public static boolean frameReady() { return frame() != null; }
    private MediaProjection projection;
    private VirtualDisplay display;
    private volatile ImageReader reader;
    private volatile int captureWidth, captureHeight, resizeCount;
    private int captureDensity;
    private HandlerThread thread;
    private Handler capture;
    private Image latestRaw;
    private long rawSession;
    private ScreenChangePolicy.Signature lastSignature;
    private byte[] lastGameTrGrid;
    private long lastForegroundIdentity=-1;
    private volatile long sampledFrames,stableFrameSkips,encodedFrames;
    private final CaptureCadence cadence = new CaptureCadence();
    private boolean processingScheduled;
    private final Runnable processPending = () -> {
        processingScheduled = false;
        try { processRaw(false); }
        catch (RuntimeException ignored) { if (this.running && active && unlocked) status = "画面读取暂不可用"; }
    };
    private final Handler main = new Handler(Looper.getMainLooper());
    private AiController ai;
    private static volatile boolean unlocked = true;
    private volatile boolean running;
    private boolean foregroundStarted;
    private boolean togetherOwned;
    private static final java.util.concurrent.atomic.AtomicLong quickOwners=new java.util.concurrent.atomic.AtomicLong();
    private final long quickOwner=quickOwners.incrementAndGet();
    private final QuickCaptureExpiry quickExpiry=new QuickCaptureExpiry();
    private final Runnable closeQuickCapture=()->{if(current==this&&running&&active&&quickExpiry.stop(quickOwner,SystemClock.uptimeMillis(),ai.togetherActive())){status="单次取图完成，屏幕共享已停止";stopSelf();}};
    static void endAfterQuickCapture(){ScreenService service=current;if(service==null)return;service.main.post(()->{
        if(current!=service||!service.running||!active)return;
        service.main.removeCallbacks(service.closeQuickCapture);
        if(service.ai.togetherActive()||service.ai.gameTrActive()){service.quickExpiry.cancel();return;}
        service.quickExpiry.arm(service.quickOwner,SystemClock.uptimeMillis());
        service.main.postDelayed(service.closeQuickCapture,QuickCaptureExpiry.DELAY_MS);modeChanged();
    });}
    static void endTogetherCapture(){
        ScreenService service=current;
        if(service!=null&&service.togetherOwned){
            service.togetherOwned=false;
            // Keep the live projection, display and foreground service. Android consent tokens
            // cannot be saved and reused to recreate a stopped projection.
            if(service.running&&active){clearFrames();status="一起看已停止，屏幕共享保留";if(service.capture!=null)service.capture.post(service::releaseRaw);modeChanged();}
        }
    }
    private BroadcastReceiver receiver;
    @Override public void onCreate() {
        super.onCreate(); current = this; ai = AiController.get(this);
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        manager.createNotificationChannel(new NotificationChannel("screen", "画面共享状态", NotificationManager.IMPORTANCE_LOW));
    }
    private volatile boolean gameVisible=true;
    private volatile boolean gameOwned;
    static boolean gameContentVisible() {
        ScreenService service=current;
        return service==null || !service.gameOwned || service.gameVisible;
    }
    private int startingGame;
    static void endGameShare(Context context) {
        ScreenService service=current;
        if(service!=null) service.main.post(()->{
            if(current==service && service.gameOwned && !service.ai.gameTrActive() && !service.ai.togetherActive())
                endAfterAutomaticWatch(context);
        });
    }
    static void flushGameTrFrame() { processGameFrame(true); }
    static void processLatestGameFrame() { processGameFrame(false); }
    private static void processGameFrame(boolean reset) {
        ScreenService service = current;
        if (service == null || !active || !unlocked) return;
        Handler cap = service.capture;
        if (cap == null) return;
        cap.post(() -> {
            if(current!=service || !service.ai.gameTrActive()) return;
            cap.removeCallbacks(service.processPending);
            service.processingScheduled=false;
            if(reset) service.lastGameTrGrid = null;
            service.processPending.run();
        });
    }
    static void modeChanged(){ScreenService service=current;if(service!=null)service.main.post(()->{if(current==service&&service.running&&active)try{if(service.ai.togetherActive()||service.ai.gameTrActive()){service.quickExpiry.cancel();service.main.removeCallbacks(service.closeQuickCapture);}service.getSystemService(NotificationManager.class).notify(9,service.captureNotification());}catch(RuntimeException ignored){}});}
    static void endAfterAutomaticWatch(Context context){active=false;clearFrames();status="自动一起看已结束，屏幕共享已停止";ScreenService service=current;if(service!=null)service.stopSelf();else context.stopService(new Intent(context,ScreenService.class));}
    private Notification captureNotification(){
        boolean gamePaused=ai.gameQuietActive()&&ai.gameQuietBlocksWatch();
        PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, ScreenService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(this, 2, new Intent(this, MainActivity.class).putExtra("openChat", true), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stopTogether=PendingIntent.getService(this,3,new Intent(this,ScreenService.class).setAction(STOP_TOGETHER),PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(this, "screen").setSmallIcon(R.drawable.ic_pet)
            .setContentTitle(ai.gameTrActive()?"桌宠 · GAME TR 运行中":gamePaused?"桌宠 · 游戏免打扰，共享保留":ai.togetherActive()?"桌宠 · 一起看运行中":quickExpiry.armed()?"桌宠 · 单次取图完成":"桌宠 · 一起看未运行，屏幕共享保留").setContentText(ai.gameTrActive()?"正在识别游戏字幕，停止共享将结束翻译":gamePaused?"自动画面处理已暂停，手动附图仍可使用":ai.togetherActive()?"正在按设置评价共享画面，可随时停止":quickExpiry.armed()?"约3秒后结束共享，当前截图继续用于本次点评":"仅保留屏幕共享会话；停止共享后，下次需要重新授权")
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open);
        if(ai.togetherActive())builder.addAction(new Notification.Action.Builder(null,"停止一起看",stopTogether).build());
        return builder.addAction(new Notification.Action.Builder(null,"停止共享",stop).build()).build();
    }
    private void ensureForegroundBeforeStop() {
        if (foregroundStarted) return;
        try {
            Notification notification = captureNotification();
            if (Build.VERSION.SDK_INT >= 29) startForeground(9, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            else startForeground(9, notification);
            foregroundStarted = true;
        } catch (RuntimeException ignored) {}
    }
    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if(intent!=null&&STOP_TOGETHER.equals(intent.getAction())){ai.stopTogether();return START_NOT_STICKY;}
        if (intent == null || STOP.equals(intent.getAction())) { ensureForegroundBeforeStop(); stopSelf(); return START_NOT_STICKY; }
        int token=intent.getIntExtra("gameTrToken",0);
        if(projection!=null && token!=0){ai.beginSharedGame(token,intent.getStringExtra("gameTrPackage"));return START_NOT_STICKY;}
        startingGame=token;
        if(token!=0 && !ai.pendingGameShare(token)){ensureForegroundBeforeStop();stopSelf();return START_NOT_STICKY;}
        if (projection != null) {if(intent.getBooleanExtra("together",false))ai.startTogether();return START_NOT_STICKY;}
        Intent result = Build.VERSION.SDK_INT >= 33 ? intent.getParcelableExtra("permission", Intent.class) : intent.getParcelableExtra("permission");
        if (result == null) { ensureForegroundBeforeStop(); stopSelf(); return START_NOT_STICKY; }
        Notification notification=captureNotification();
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(9, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            else startForeground(9, notification);
            foregroundStarted = true;
        } catch (RuntimeException failure) {
            status = "画面共享启动失败，请重新授权";
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            thread = new HandlerThread("screen-capture"); thread.start(); capture = new Handler(thread.getLooper());
            projection = ((MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE)).getMediaProjection(Activity.RESULT_OK, result);
            if (projection == null) throw new IllegalStateException("No projection");
            projection.registerCallback(new MediaProjection.Callback() {
                @Override public void onStop() {
                    if (!running) return;
                    active = false; clearFrames(); status = "系统已停止共享，请重新授权"; stopSelf();
                }
                @Override public void onCapturedContentVisibilityChanged(boolean visible) {
                    if(!running || !gameOwned) return;
                    gameVisible=visible;
                    if(!visible) {
                        clearFrames();
                        capture.post(ScreenService.this::releaseRaw);
                    } else flushGameTrFrame();
                }
                @Override public void onCapturedContentResize(int width, int height) { queueResize(width, height); }
            }, main);
            DisplayMetrics metrics = displayMetrics();
            CaptureSize size = CaptureSize.of(metrics.widthPixels, metrics.heightPixels);
            int width = size.width, height = size.height;
            captureWidth = width; captureHeight = height; captureDensity = metrics.densityDpi;
            reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3);
            reader.setOnImageAvailableListener(this::imageAvailable, capture);
            display = projection.createVirtualDisplay("Requiem user-shared screen", width, height, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, capture);
            clearFrames(); running = true; active = true;ai.gameQuietWake();
            unlocked = !((KeyguardManager) getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked();
            status = "已授权，等待画面";
            receiver = new BroadcastReceiver() {
                @Override public void onReceive(Context context, Intent event) {
                    unlocked = Intent.ACTION_USER_PRESENT.equals(event.getAction());
                    if (!unlocked) { clearFrames(); capture.post(ScreenService.this::releaseRaw); status = "锁屏时暂停画面读取"; }
                    else status = "已授权，等待画面";
                }
            };
            IntentFilter filter = new IntentFilter(); filter.addAction(Intent.ACTION_SCREEN_OFF); filter.addAction(Intent.ACTION_USER_PRESENT);
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(receiver, filter);
            togetherOwned=intent.getBooleanExtra("together",false);
            if(togetherOwned){
                String error=ai.startTogether();if(!error.isEmpty()){android.widget.Toast.makeText(this,error,android.widget.Toast.LENGTH_LONG).show();stopSelf();}
            }
            if(token!=0) {
                gameOwned=true;
                startingGame=0;
                if(!ai.beginSharedGame(token,intent.getStringExtra("gameTrPackage"))){stopSelf();return START_NOT_STICKY;}
            }
            main.post(pulse);
        } catch (RuntimeException failure) { status = "画面共享启动失败，请重新授权"; stopSelf(); }
        return START_NOT_STICKY;
    }
    private DisplayMetrics displayMetrics() {
        DisplayMetrics metrics = new DisplayMetrics();
        ((android.view.WindowManager)getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(metrics);
        return metrics;
    }
    private void queueResize(int width, int height) {
        if (width <= 0 || height <= 0 || capture == null) return;
        capture.post(() -> resizeCapture(width, height));
    }
    private void resizeCapture(int width, int height) {
        if (!running || !active || display == null || reader == null) return;
        CaptureSize size = CaptureSize.of(width, height);
        if (size.same(captureWidth, captureHeight)) return;
        ImageReader replacement = null;
        ImageReader previous = reader;
        int oldWidth = captureWidth, oldHeight = captureHeight;
        try {
            replacement = ImageReader.newInstance(size.width, size.height, PixelFormat.RGBA_8888, 3);
            lastGameTrGrid = null;
        releaseRaw(); clearFrames();
            // Resize the existing display only once per actual size change; never restart projection or toggle its surface on a timer.
            display.resize(size.width, size.height, captureDensity);
            display.setSurface(replacement.getSurface());
            reader = replacement; captureWidth = size.width; captureHeight = size.height; resizeCount++;
            replacement.setOnImageAvailableListener(this::imageAvailable, capture);
            try { previous.setOnImageAvailableListener(null, null); previous.close(); } catch (RuntimeException ignored) { }
            if (running && active) status = "屏幕方向已更新，等待新画面";
        } catch (RuntimeException failure) {
            if (reader != replacement && replacement != null) replacement.close();
            try { display.resize(oldWidth, oldHeight, captureDensity); display.setSurface(previous.getSurface()); } catch (RuntimeException ignored) { }
            if (running && active) status = "方向更新暂不可用，请停止读取后重新授权";
        }
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration configuration) {
        super.onConfigurationChanged(configuration);
        // Android 14+ reports the actual shared-content size, including the system selection.
        if (Build.VERSION.SDK_INT < 34) {
            DisplayMetrics metrics = displayMetrics(); queueResize(metrics.widthPixels, metrics.heightPixels);
        }
    }
    private long lastTrCheck;
    private void imageAvailable(ImageReader source) {
        if (source != reader) return;
        try {
            Image image = source.acquireLatestImage();
            if (image == null) return;
            if (!running || !active || !unlocked || !gameVisible || OutsideCameraActivity.isActive()) { image.close(); releaseRaw(); return; }
            if (latestRaw != null) latestRaw.close();
            latestRaw = image; rawSession = currentSession();
            if(ai.gameQuietActive()&&ai.gameQuietBlocksWatch()&&!ai.gameTrActive()){
                if(processingScheduled){capture.removeCallbacks(processPending);processingScheduled=false;}
                cadence.reset();status="游戏免打扰 · 暂停自动画面处理 · 手动提问即时取图";return;
            }
            cadence.together(ai.togetherActive()||ai.gameTrActive());
            cadence.purchase(ai.purchaseCapturePriority());
            long now=SystemClock.uptimeMillis();
            long delay=ai.gameTrActive() && !ai.togetherActive() && !ai.purchaseCapturePriority()
                ? lastTrCheck+ai.gameTrDelay()-now : cadence.delayMs(now);
            if (delay<=0 || !ai.gameTrActive() && cadence.due(now)) {
                capture.removeCallbacks(processPending); processingScheduled = false; processRaw(false);
            } else if (!processingScheduled) {
                processingScheduled = true;
                capture.postDelayed(processPending, delay);
            }
        } catch (RuntimeException ignored) {
            if (running && active && unlocked) status = "画面读取暂不可用";
        }
    }
    private void releaseRaw() {
        capture.removeCallbacks(processPending); processingScheduled = false;
        if (latestRaw != null) { try { latestRaw.close(); } catch (RuntimeException ignored) { } latestRaw = null; }
        lastSignature = null;lastForegroundIdentity=-1; cadence.reset();
    }
    private void requestFrame(FrameListener listener,long hiddenAt) {
        final long requestedSession = currentSession();
        java.util.concurrent.atomic.AtomicBoolean delivered = new java.util.concurrent.atomic.AtomicBoolean();
        Runnable timeout = () -> { if (delivered.compareAndSet(false, true)) listener.complete(null); };
        main.postDelayed(timeout, 5000);
        Runnable read=new Runnable(){public void run(){
            if(delivered.get())return;
            Frame result=null;boolean retry=false;
            try{
                if(running&&active&&unlocked&&requestedSession==currentSession()){
                    Image image=reader.acquireLatestImage();
                    if(image!=null){if(latestRaw!=null)latestRaw.close();latestRaw=image;rawSession=currentSession();}
                    if(latestRaw!=null&&rawSession==requestedSession&&CaptureFramePolicy.fresh(latestRaw.getTimestamp(),hiddenAt)){
                        capture.removeCallbacks(processPending);processingScheduled=false;result=processRaw(true);
                    }else retry=true;
                }
            }catch(RuntimeException ignored){}
            if(retry){capture.postDelayed(this,50);return;}
            Frame captured=result;
            main.post(()->{
                if(delivered.compareAndSet(false,true)){
                    main.removeCallbacks(timeout);
                    listener.complete(active&&unlocked&&requestedSession==currentSession()?captured:null);
                }
            });
        }};
        if(capture==null||!capture.post(read)){main.removeCallbacks(timeout);timeout.run();}
    }
    private Frame processRaw(boolean forced) {
        if(!forced&&ai.gameQuietActive()&&ai.gameQuietBlocksWatch()&&!ai.gameTrActive())return null;
        if(ai.gameTrActive()) lastTrCheck=SystemClock.uptimeMillis();
        if(!forced&&ai.gameTrActive()&&ai.gameTrBusy())return latestFrame;
        if (latestRaw == null || !running || !active || !unlocked || rawSession != currentSession() || ai.cloudAuthUi() || OutsideCameraActivity.isActive()) return null;
        long captureSession = rawSession;
        Bitmap padded = null, frame = null;
        try {
            Image.Plane plane = latestRaw.getPlanes()[0];
            ByteBuffer buffer = plane.getBuffer().duplicate(); buffer.rewind();
            DisplayMetrics metrics=displayMetrics();
            ScreenChangePolicy.Signature signature=FrameSignature.read(buffer,latestRaw.getWidth(),latestRaw.getHeight(),plane.getRowStride(),plane.getPixelStride(),metrics.widthPixels,metrics.heightPixels,PetService.captureMasks());
            sampledFrames++;long identityVersion=PhoneControlService.foregroundIdentityVersion();
            boolean trMode = ai.gameTrActive();
            byte[] fineGrid = trMode ? GameTrPolicy.readFineGrid(buffer, latestRaw.getWidth(), latestRaw.getHeight(), plane.getRowStride(), plane.getPixelStride(), metrics.widthPixels, metrics.heightPixels, PetService.captureMasks()) : null;
            boolean fineChanged = trMode && GameTrPolicy.fineGridChanged(lastGameTrGrid, fineGrid);
            if(!forced&&!fineChanged&&!ScreenChangePolicy.different(lastSignature,signature)&&identityVersion==lastForegroundIdentity){
                synchronized(ScreenService.class){if(latestFrame!=null&&latestFrame.session==captureSession&&running&&active&&unlocked){stableFrameSkips++;if(!latestFrame.blank)status="画面已就绪 · 稳定画面轻量检测";cadence.processed(SystemClock.uptimeMillis(),false);return latestFrame;}}
            }
            // Only changed/explicitly requested frames allocate bitmaps and verify application identity.
            int paddedWidth = latestRaw.getWidth() + (plane.getRowStride() - plane.getPixelStride() * latestRaw.getWidth()) / plane.getPixelStride();
            padded = Bitmap.createBitmap(paddedWidth, latestRaw.getHeight(), Bitmap.Config.ARGB_8888);
            int required = paddedWidth * latestRaw.getHeight() * 4;
            if (buffer.remaining() < required) {
                ByteBuffer expanded = ByteBuffer.allocate(required); expanded.put(buffer); expanded.rewind(); buffer = expanded;
            }
            padded.copyPixelsFromBuffer(buffer);
            frame = Bitmap.createBitmap(padded, 0, 0, latestRaw.getWidth(), latestRaw.getHeight());
            ForegroundContext.Info app=PhoneControlService.foreground(this);
            identityVersion=PhoneControlService.confirmedForegroundVersion(app);
            boolean appChanged;
            synchronized(ScreenService.class){appChanged=latestFrame!=null&&!latestFrame.app.key().equals(app.key());if(appChanged)changes.reset();}
            boolean changed = appChanged||fineChanged||ScreenChangePolicy.different(lastSignature, signature);
            if(!forced&&!changed){
                synchronized(ScreenService.class){if(latestFrame!=null&&latestFrame.session==captureSession){lastForegroundIdentity=identityVersion;cadence.processed(SystemClock.uptimeMillis(),false);return latestFrame;}}
            }
            ByteArrayOutputStream data = new ByteArrayOutputStream(); frame.compress(Bitmap.CompressFormat.JPEG, 70, data);
            synchronized (ScreenService.class) {
                if (!running || !active || !unlocked || captureSession != session) return null;
                latestFrame = new Frame(Base64.encodeToString(data.toByteArray(), Base64.NO_WRAP), signature, captureSession,app);
                lastSignature = signature;lastGameTrGrid = fineGrid;lastForegroundIdentity=identityVersion;encodedFrames++;cadence.processed(SystemClock.uptimeMillis(), forced || changed);
                status = latestFrame.blank ? "共享画面近乎黑屏 · 可用文字闲聊，游戏画面可能不可录制" : cadence.intervalMs() > 2000 ? "画面已就绪 · 空闲低频读取 · 提问即时取图" : "画面已就绪 · 画面变化后才主动点评";
                if (ai.gameTrActive()) ai.onGameTrFrameReady();
                return latestFrame;
            }
        } finally {
            if (frame != null && frame != padded) frame.recycle();
            if (padded != null) padded.recycle();
        }
    }
    private final Runnable pulse = new Runnable() {
        @Override public void run() {
            if (!active) return;
            if (!PetRepository.get(ScreenService.this).overlayActive) ai.proactive(unlocked);
            main.postDelayed(this, (ai.togetherActive()||ai.gameTrActive())?600:5000);
        }
    };
    private void releaseCaptureResources(){
        releaseRaw();
        android.hardware.display.VirtualDisplay oldDisplay=display;display=null;
        if(oldDisplay!=null)try{oldDisplay.release();}catch(RuntimeException ignored){}
        android.media.ImageReader oldReader=reader;reader=null;
        if(oldReader!=null)try{oldReader.close();}catch(RuntimeException ignored){}
    }
    @Override public void onDestroy() {
        main.removeCallbacks(closeQuickCapture);quickExpiry.cancel();
        if(startingGame!=0) ai.cancelGameShare(startingGame);
        if(running) ai.gameShareEnded();
        running = false; active = false; if(!ai.watchScreenshot())ai.stopTogether();clearFrames();
        if (current == this) current = null;
        if (capture != null) capture.post(this::releaseCaptureResources);
        if (status.startsWith("画面已") || status.startsWith("已授权") || status.startsWith("锁屏") || status.contains("共享保留")) status = "未共享画面";
        // Keep pending capture completion/timeout callbacks so stopping sharing cannot strand a send.
        main.removeCallbacks(pulse);
        if (receiver != null) unregisterReceiver(receiver);
        if (capture == null) releaseCaptureResources();
        if (projection != null) {android.media.projection.MediaProjection old=projection;projection=null;try{old.stop();}catch(RuntimeException ignored){}}
        if (thread != null) thread.quitSafely();
        foregroundStarted = false; stopForeground(STOP_FOREGROUND_REMOVE); super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}

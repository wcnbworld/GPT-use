package com.requiem.pet;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.os.*;
import android.provider.Settings;
import android.view.*;

/** User-started overlay; restores an enabled session after process reclamation. Never starts at boot. */
public final class PetService extends Service {
    private static PetService current;
    private HeadphoneAnnouncements announcements;
    private Runnable stopBubbleAnnouncement;
    private VoiceAssistant bubbleVoice;
    private ChatReplySpeech continuedBubbleSpeech;
    private Runnable pendingBubbleRead;
    static void stopFloatingMessageSpeech(){
        PetService service=current;
        if(service!=null){
            if(service.chatWindow!=null)service.chatWindow.stopMessageSpeech();
            service.stopBubbleSpeech();
        }
    }

    public static final String STOP = "com.requiem.pet.STOP";
    public static final String REFRESH = "com.requiem.pet.REFRESH";
    private static volatile int[] captureMasks = new int[0];
    public static int[] captureMasks() { return captureMasks.clone(); }
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager windows;
    private WindowManager.LayoutParams params;
    private float maximumTouchOpacity=0.8f;
    private float touchOpacity(){return OverlayTouchOpacity.effective(repository.opacity(),Build.VERSION.SDK_INT,maximumTouchOpacity,repository.touchThrough());}
    private static String touchRegionStatus(){PetService service=current;return service==null||service.pet==null?"悬浮未连接":service.pet.touchRegionStatus()+"；"+(service.petWindow==null?"窗口未连接":service.petWindow.boundsStatus());}
    private PetView pet;private PetOverlayWindow petWindow;
    private PetRepository repository;
    private BatteryReminders battery;
    private boolean lastGameQuiet,gameDockRestore,bubbleAutomatic,bubbleGameWatch;
    private int gameOriginalX,gameOriginalY;
    static void batterySettingsChanged(){PetService service=current;if(service!=null)service.handler.post(()->{if(service.battery!=null)service.battery.settingsChanged();});}
    static boolean batteryNotice(String text){return quietBubbleNotice(text);}
    private static boolean quietBubbleNotice(String text){PetService service=current;if(service==null||service.ai.gameTrActive()||Looper.myLooper()!=Looper.getMainLooper()||service.pet==null||!service.pet.isAttachedToWindow()||service.pet.getVisibility()!=View.VISIBLE||service.captureHidden||service.overlayWaiting||service.ai.gameQuietActive()||!service.screenOn||service.repository.quiet()||service.ai.busy()||service.chatWindow.isShowing()||service.bubble!=null||service.getSystemService(KeyguardManager.class).isKeyguardLocked())return false;service.showSpeechBubble(text,"");service.bubbleAutomatic=true;return service.bubbleAdded;}
    private void gameQuietPresentation(){
        boolean active=ai.gameQuietActive();
        if(active!=lastGameQuiet){
            lastGameQuiet=active;
            if(active){stopWander();if(bubbleAutomatic && translationBubbleAt == 0)removeBubble();
                if(ai.gameQuietDock()&&!docked&&!moving&&!gestures.active()&&!chatWindow.isShowing()&&repository.snap()&&!"full".equals(repository.edgeMode())){
                    gameOriginalX=params.x;gameOriginalY=params.y;gameDockRestore=true;docked=true;dockStage="head";dockSide=EdgeDock.side(params.x,params.width,screenSize().x);dockGeometry();params.x=EdgeDock.x(dockSide,params.width,screenSize().x);constrain();update();repository.dockSide(dockSide);repository.dockStage(dockStage);repository.position(params.x,params.y);
                }
            }else if(gameDockRestore){gameDockRestore=false;expandDock();params.x=gameOriginalX;params.y=gameOriginalY;constrain();update();repository.position(params.x,params.y);}
        }
    }
    private boolean moving, screenOn = true, overlayWaiting, togetherMenu;
    private long detachedSince,gestureHiddenUntil;
    private final Runnable restoreGestureVisibility=this::updateCharacterVisibility;
    private boolean captureHidden;
    private int chatTop=-1,chatOriginalY=-1,chatPlacedY=-1;
    private final Runnable retryAttach=()->{if(wanted(this))onStartCommand(new Intent(this,PetService.class).setAction(REFRESH),0,0);};
    static boolean wanted(Context c){return c.getSharedPreferences("overlay_lifecycle",0).getBoolean("enabled",false);}
    static void disable(Context c){c.getSharedPreferences("overlay_lifecycle",0).edit().putBoolean("enabled",false).apply();}
    static void resumeWanted(Context c){if(OverlayRecovery.resume(wanted(c),current!=null,Settings.canDrawOverlays(c)))try{c.startForegroundService(new Intent(c,PetService.class).setAction(REFRESH));}catch(RuntimeException failure){c.getSharedPreferences("overlay_lifecycle",0).edit().putString("lastWindowError",failure.getClass().getSimpleName()).apply();}}
    private void enabled(boolean value){getSharedPreferences("overlay_lifecycle",0).edit().putBoolean("enabled",value).apply();}
    private void windowFailure(RuntimeException error){getSharedPreferences("overlay_lifecycle",0).edit().putString("lastWindowError",error.getClass().getSimpleName()).putString("lastWindowTrace",CrashRecord.describe(error).toString()).putLong("lastWindowErrorAt",System.currentTimeMillis()).apply();}
    static org.json.JSONObject lifecycle(Context c){return JsonData.object("overlayTrace",OverlayTrace.snapshot(),"touchRegion",touchRegionStatus(),"frameLoading",current==null||current.pet==null?new org.json.JSONObject():current.pet.frameLoadDiagnostics(),"windowOpacity",current==null||current.params==null?0:current.params.alpha,"requested",wanted(c),"running",current!=null,"waiting",current!=null&&current.overlayWaiting,"recoveryCount",c.getSharedPreferences("overlay_lifecycle",0).getInt("recoveryCount",0),"lastRecoveryAt",c.getSharedPreferences("overlay_lifecycle",0).getLong("lastRecoveryAt",0),"lastWindowErrorAt",c.getSharedPreferences("overlay_lifecycle",0).getLong("lastWindowErrorAt",0),"lastWindowTrace",c.getSharedPreferences("overlay_lifecycle",0).getString("lastWindowTrace",""),"lastServiceStopAt",c.getSharedPreferences("overlay_lifecycle",0).getLong("lastServiceStopAt",0),"lastTaskRemovedAt",c.getSharedPreferences("overlay_lifecycle",0).getLong("lastTaskRemovedAt",0),"lastWindowError",c.getSharedPreferences("overlay_lifecycle",0).getString("lastWindowError",""));}
    private int cameraBodyAngle;
    private int lastVisualScale=100,lastViewportScale=100;private String lastDisplayPack="";
    private final Runnable resizeAction=this::applySettings;
    static void invalidatePet(){PetService service=current;if(service!=null&&service.pet!=null)service.pet.postInvalidateOnAnimation();}
    static void settingsChanged(){PetService service=current;if(service!=null)service.handler.post(()->{if(current==service){service.applySettings();if(service.pet!=null)service.pet.postInvalidateOnAnimation();}});}
    static void actionSizeChanged(PetView view){PetService service=current;if(service!=null&&service.pet==view){service.handler.removeCallbacks(service.resizeAction);service.handler.post(service.resizeAction);}}
    static void replyActionChanged(){
        MainActivity.replyActionChanged();
        PetService service=current;
        if(service!=null)service.handler.post(()->{
            if(current!=service||service.pet==null)return;
            service.syncReplyDock();
            service.pet.invalidate();
        });
    }
    static void actionEdited(String pack,String action){PetService service=current;if(service!=null)service.handler.post(()->{if(service.pet!=null&&pack.equals(service.repository.appearance())&&action.equals(service.repository.action()))service.pet.invalidate();});}
    private int lastSize, screenWidth, screenHeight, previousWidth, previousHeight, dockSide;
    private int peekY=-1,peekScreenHeight,peekHeight;
    private boolean docked, lastSnap;
    private String lastEdgeMode = "", lastAppearance = "", lastOverlayMode = "";
    private boolean chibiJumping;
    private long chibiJumpStartMs, chibiJumpDurationMs;
    private int chibiJumpFromX, chibiJumpFromY, chibiJumpToX, chibiJumpToY, chibiJumpDirX, chibiJumpDirY;
    private float lastDragDx;
    private float lastTapNormY = 0.5f;
    static void triggerChibiMotion(String motionId) {
        PetService service = current;
        if (service != null && motionId != null) {
            service.handler.post(() -> {
                if (current == service && service.pet != null) {
                    if (service.docked) service.expandDock();
                    service.pet.chibiRenderer().playMotion(motionId, service.repository.expressionOverlay());
                    service.pet.invalidate();
                }
            });
        }
    }
    private final Runnable chibiJumpStep = new Runnable() {
        @Override public void run() {
            if (!chibiJumping || pet == null || params == null) { chibiJumping = false; return; }
            if (ai.gameQuietActive() || docked || moving || gestures.active() || !screenOn || chatWindow.isShowing()
                    || !repository.wander() || repository.reduceMotion() || !repository.chibiLive2dOverlay()) {
                stopWander();
                return;
            }
            long now = SystemClock.uptimeMillis();
            float p = (now - chibiJumpStartMs) / (float) Math.max(1L, chibiJumpDurationMs);
            if (p >= 1f) {
                params.x = chibiJumpToX;
                params.y = chibiJumpToY;
                constrain(); update();
                repository.position(params.x, params.y);
                chibiJumping = false;
                pet.invalidate();
                return;
            }
            // True ballistic window trajectory so horizontal, UP, and DOWN all feel like real jumps!
            if (chibiJumpDirX != 0) {
                float u = Math.max(0f, Math.min(1f, (p - 0.20f) / 0.58f));
                float arcY = -(float) Math.sin(u * Math.PI) * dp(26);
                params.x = Math.round(chibiJumpFromX + (chibiJumpToX - chibiJumpFromX) * u);
                params.y = Math.round(chibiJumpFromY + arcY);
            } else if (chibiJumpDirY < 0) {
                // UP jump: crouch dip -> fast ballistic launch with -18dp overshoot -> settle onto target Y
                float yPos;
                if (p < 0.24f) {
                    yPos = chibiJumpFromY + (p / 0.24f) * dp(8);
                } else if (p < 0.74f) {
                    float u = (p - 0.24f) / 0.50f;
                    float rise = 1f - (float) Math.pow(1f - u, 2.4);
                    float overshoot = -(float) Math.sin(u * Math.PI) * dp(18);
                    yPos = chibiJumpFromY + (chibiJumpToY - chibiJumpFromY) * rise + overshoot;
                } else {
                    yPos = chibiJumpToY;
                }
                params.x = chibiJumpFromX;
                params.y = Math.round(yPos);
            } else {
                // DOWN jump: hop UP first off a ledge -> gravity-accelerated drop -> squash touchdown
                float yPos;
                if (p < 0.22f) {
                    float u = p / 0.22f;
                    yPos = chibiJumpFromY - (float) Math.sin(u * Math.PI * 0.5) * dp(22);
                } else if (p < 0.70f) {
                    float u = (p - 0.22f) / 0.48f;
                    float peakY = chibiJumpFromY - dp(22);
                    float drop = (float) Math.pow(u, 2.1);
                    yPos = peakY + (chibiJumpToY - peakY) * drop;
                } else {
                    yPos = chibiJumpToY;
                }
                params.x = chibiJumpFromX;
                params.y = Math.round(yPos);
            }
            constrain(); update();
            handler.postDelayed(this, 16L);
        }
    };
    private NotificationManager notifications;
    private PendingIntent openNotification, stopNotification;
    private String notificationText = "";
    private long notificationAt;
    private long nextWander, nextIdleAction;
    private String dockStage="head",walkAction="",walkPack="";
    private long walkSequence,walkWaitUntil;
    private int walkRemaining;
    private final WalkMotion walkMotion=new WalkMotion();
    private int walkPixelsPerSecond;
    private void stopWander(){
        handler.removeCallbacks(walkStep);
        handler.removeCallbacks(chibiJumpStep);
        if(chibiJumping&&params!=null)repository.position(params.x,params.y);
        chibiJumping=false;
        if(walkRemaining!=0&&params!=null)repository.position(params.x,params.y);
        walkRemaining=0;walkMotion.reset();
        if(repository.actionSequence()==walkSequence&&walkAction.equals(repository.action()))repository.stopAction();
        walkAction="";
    }
    private final Runnable walkStep=new Runnable(){public void run(){
        if(pet==null||walkRemaining==0)return;
        if(ai.gameQuietActive()||docked||moving||gestures.active()||!screenOn||chatWindow.isShowing()||!repository.wander()||repository.reduceMotion()||!walkPack.equals(repository.appearance())||walkSequence!=repository.actionSequence()||!walkAction.equals(repository.action())){stopWander();return;}
        if(!pet.authoredReady(walkPack,walkAction,walkSequence)){
            if(pet.resolvedFallback(walkPack,walkAction)||SystemClock.uptimeMillis()>=walkWaitUntil){stopWander();return;}
            handler.postDelayed(this,50);return;
        }
        int step=walkMotion.advance(SystemClock.uptimeMillis(),walkRemaining,walkPixelsPerSecond);
        if(step==0){handler.postDelayed(this,WalkMotion.TICK_MS);return;}
        int beforeX=params.x,beforeY=params.y;
        params.x+=PetRotation.walkX(step,cameraBodyAngle);params.y+=PetRotation.walkY(step,cameraBodyAngle);
        constrain();update();
        int progressed=(params.x-beforeX)*PetRotation.walkX(1,cameraBodyAngle)+(params.y-beforeY)*PetRotation.walkY(1,cameraBodyAngle);
        walkRemaining-=progressed;
        if(progressed==0||walkRemaining==0){repository.position(params.x,params.y);stopWander();pet.invalidate();return;}
        handler.postDelayed(this,WalkMotion.TICK_MS);
    }};
    private BroadcastReceiver screenReceiver;
    private AiController ai;
    private ScrollableBubble bubble;
    private android.widget.FrameLayout bubbleWindow;
    private int bubbleMeasuredAngle=-1;
    private WindowManager.LayoutParams bubbleParams;
    private SpeechBubbleDrawable bubbleBackground;
    private String desktopBubbleHome="";
    private long bubbleRevision,desktopProbe;
    private boolean mailBubblePending;

    static void desktopWallpaperHidden(){
        PetService service=current;
        if(service!=null&&!service.desktopBubbleHome.isEmpty())service.dismissDesktopBubble();
    }

    static void desktopForegroundChanged(String packageName){
        PetService service=current;
        if(service==null||service.desktopBubbleHome.isEmpty())return;
        if(!packageName.isEmpty()&&!packageName.equals(service.getPackageName())&&!packageName.equals(service.desktopBubbleHome)){
            service.dismissDesktopBubble();
            return;
        }
        service.handler.removeCallbacks(service.verifyDesktopBubble);
        service.handler.postDelayed(service.verifyDesktopBubble,120);
    }

    private void dismissDesktopBubble(){
        if(stopBubbleAnnouncement!=null)stopBubbleAnnouncement.run();
        removeBubble();
    }

    private final Runnable verifyDesktopBubble=()->checkDesktopBubble();
    private void checkDesktopBubble(){
        if(desktopBubbleHome.isEmpty())return;
        if(!desktopCandidate()){dismissDesktopBubble();return;}
        long ticket=++desktopProbe,revision=bubbleRevision;
        handler.postDelayed(()->{
            if(ticket==desktopProbe&&revision==bubbleRevision)dismissDesktopBubble();
        },700);
        PhoneControlService.confirmDesktop(this,home->{
            if(ticket!=desktopProbe||revision!=bubbleRevision)return;
            desktopProbe++;
            if(!home.equals(desktopBubbleHome)||!desktopCandidate())dismissDesktopBubble();
        });
    }

    private boolean desktopCandidate(){
        return repository.desktopProactiveBubble()&&cameraBodyAngle==0&&PetWallpaperService.largeCharacterVisible()
            &&!MainActivity.isForeground()&&!VoiceCaptureActivity.isActive()&&PhoneControlService.available();
    }

    private boolean automaticBubbleAllowed(){
        return current==this&&screenOn&&!captureHidden&&!overlayWaiting&&repository.overlayActive&&!repository.quiet()
            &&!chatWindow.isShowing()&&!togetherMenu&&!VoiceCaptureActivity.isActive()
            &&!getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    private void showAutomaticBubble(String text,boolean news,boolean speak,boolean gameAllowed,boolean waitForIdle,
                                     java.util.function.Consumer<Boolean> finished){
        showAutomaticBubble(text, news, speak, gameAllowed, waitForIdle, 0L, finished);
    }

    private static final long TRANSLATION_MS = 4000L;
    private long translationBubbleAt;
    private String translationOwner = "";
    private int translationSession;
    private void showAutomaticBubble(String text, boolean news, boolean speak, boolean gameAllowed,
                                     boolean waitForIdle, long translationAt, java.util.function.Consumer<Boolean> finished) {
        if (translationAt == 0 && ai.gameTrActive()) { finished.accept(false); return; }
        long ticket=++bubbleRevision;
        java.util.function.Consumer<String> present=home->{
            if (translationAt == 0 ? ai.gameTrActive() : !ai.currentGameTrReply(translationAt)) {
                finished.accept(false);
                return;
            }
            if(ticket!=bubbleRevision||!automaticBubbleAllowed()||ai.gameQuietActive()&&!gameAllowed
                ||news&&ai.newsPausedForGame()||waitForIdle&&(bubble!=null||ai.busy())){finished.accept(false);return;}
            String desktop=desktopCandidate()?home:"";
            showBubble(text,"",-1,true,desktop);
            if(bubbleAdded){
                if(desktop.isEmpty())PetRepository.replyPresence(this,bubbleWindow,true);
                else PetWallpaperService.desktopReplying(true);
                translationBubbleAt = translationAt;
                if (translationAt != 0) {
                    translationOwner = ai.gameTrReplyPackage();
                    translationSession = ai.gameTrSessionId();
                    handler.removeCallbacks(advanceBubble);
                    View displayed = bubble;
                    displayed.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                        @Override public boolean onPreDraw() {
                            displayed.getViewTreeObserver().removeOnPreDrawListener(this);
                            if (bubble == displayed && translationBubbleAt == translationAt) {
                                handler.removeCallbacks(advanceBubble);
                                handler.postDelayed(advanceBubble, TRANSLATION_MS);
                            }
                            return true;
                        }
                    });
                }
                bubbleAutomatic=true;bubbleIsAutomaticNews=news;bubbleGameWatch=gameAllowed;
                if(speak)stopBubbleAnnouncement=announcements.offer(text);
            }
            finished.accept(bubbleAdded);
        };
        if(!desktopCandidate()){present.accept("");return;}
        boolean[] resolved={false};
        java.util.function.Consumer<String> complete=home->{
            if(resolved[0])return;
            resolved[0]=true;
            present.accept(home);
        };
        handler.postDelayed(()->complete.accept(""),600);
        PhoneControlService.confirmDesktop(this,complete);
    }

    private boolean bubbleAdded;
    private String bubbleSoundOwner="";
    private long bubbleTapSequence=-1;
    private long seenReply, seenGameTr;
    private boolean bubbleIsAutomaticNews;
    private PetGestures gestures;
    private FloatingChatWindow chatWindow;
    private final StreamBubbleState streamBubble=new StreamBubbleState();
    private boolean partialBubble;
    static void screenAskPermissionResult(String token,boolean allowed){PetService service=current;if(service!=null)service.handler.post(()->{if(current==service)service.chatWindow.screenAskPermission(token,allowed);});}
    static boolean replyAvailable(){PetService service=current;return service!=null&&service.pet!=null&&service.pet.isAttachedToWindow()&&service.pet.getVisibility()==View.VISIBLE&&!service.overlayWaiting&&service.screenOn&&!service.getSystemService(KeyguardManager.class).isKeyguardLocked()&&Settings.canDrawOverlays(service);}
    static void chatPartial(String text,int token){
        PetService service=current;if(service==null||text.isEmpty())return;
        service.handler.post(()->{
            if(current!=service||!service.screenOn||((KeyguardManager)service.getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked())return;
            if(!service.streamBubble.preview(token))return;
            if(service.bubble==null||!service.partialBubble)service.showBubble(text,"",-1,true);
            else{service.bubble.updateText(text);service.bubble.setContentDescription(text+"。上下滑动阅读，轻点关闭。");service.positionBubble();}
            service.partialBubble=true;service.handler.removeCallbacks(service.advanceBubble);
        });
    }
    static void chatFinal(String text,int token,boolean successful){
        PetService service=current;if(service==null||text.isEmpty())return;
        service.deliverReplyBubble(()->{
            if(current!=service||!service.screenOn||((KeyguardManager)service.getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked())return;
            if(!service.streamBubble.complete(token))return;
            service.seenReply=service.ai.latestAt();service.showReplyBubble(text,successful,successful);
        });
    }

    private MailReminders mailReminders;
    private MailIdleWatcher mailIdle;
    private boolean checkingMail;

    static void refreshMailWatcher() {
        PetService service = current;
        if (service != null && service.handler != null) {
            service.handler.post(() -> {
                if (service.mailIdle != null) service.mailIdle.sync();
                service.deliverPendingMail();
            });
        }
    }

    private void deliverPendingMail() {
        if (mailReminders == null || !repository.overlayActive) return;
        for (MailReminders.Provider provider : MailReminders.Provider.values()) {
            MailReminders.Account account = mailReminders.account(provider);
            if (!account.enabled()) continue;
            if (account.pending() > 0 && !mailBubblePending && !ai.gameTrActive() && !ai.gameQuietActive()) {
                final String mailText = mailReminders.formatNotice(provider, account);
                final String mailTitle = provider.label + "新邮件";
                if (bubble == null && automaticBubbleAllowed() && !ai.busy()) {
                    mailBubblePending = true;
                    showAutomaticBubble(mailText, false, false, false, true, shown -> {
                        mailBubblePending = false;
                        boolean notified = ai.postProactiveNotification("mail", mailTitle, mailText, false);
                        if (shown || notified) mailReminders.delivered(provider, account);
                    });
                } else if (ai.settings.proactiveNotifyAllowed("mail")) {
                    if (ai.postProactiveNotification("mail", mailTitle, mailText, false)) mailReminders.delivered(provider, account);
                }
            }
        }
    }

    private final Runnable mailTick = new Runnable() {
        @Override public void run() {
            handler.postDelayed(this,30_000);
            if (mailReminders == null || !repository.overlayActive) return;
            if (mailIdle != null) mailIdle.sync();
            deliverPendingMail();
            if (checkingMail || mailReminders.realtime()) return;
            boolean checkDue = false;
            for (MailReminders.Provider provider : MailReminders.Provider.values()) {
                MailReminders.Account account = mailReminders.account(provider);
                if (!account.enabled()) continue;
                checkDue |= mailReminders.due(provider);
            }
            if (!checkDue) return;
            checkingMail = true;
            MailReminders.IO.execute(() -> {
                try {
                    for (MailReminders.Provider provider : MailReminders.Provider.values()) mailReminders.check(provider,false);
                } finally {
                    handler.post(() -> { checkingMail = false; deliverPendingMail(); });
                }
            });
        }
    };

    @Override public void onCreate() {
        super.onCreate(); current=this;repository = PetRepository.get(this); ai = AiController.get(this); seenReply = ai.latestAt();
        mailReminders = new MailReminders(this);
        mailIdle = new MailIdleWatcher(mailReminders, () -> handler.post(this::deliverPendingMail));
        mailIdle.sync();
        handler.post(mailTick);
        if(Build.VERSION.SDK_INT>=31)try{maximumTouchOpacity=getSystemService(android.hardware.input.InputManager.class).getMaximumObscuringOpacityForTouch();}catch(RuntimeException unavailable){maximumTouchOpacity=0.8f;}
        if(repository.focusRunning())repository.focus("cancel",0);
        screenOn=((PowerManager)getSystemService(POWER_SERVICE)).isInteractive();
        announcements=new HeadphoneAnnouncements(this,()->screenOn&&!overlayWaiting&&repository.overlayActive&&!captureHidden&&!repository.quiet()&&!ai.gameQuietActive()
            &&!getSystemService(KeyguardManager.class).isKeyguardLocked()&&!VoiceCaptureActivity.isActive());
        windows = (WindowManager) getSystemService(WINDOW_SERVICE);
        chatWindow = new FloatingChatWindow(this, windows, ai);
        notifications = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        notifications.createNotificationChannel(new NotificationChannel("companion", "桌宠运行状态", NotificationManager.IMPORTANCE_LOW));
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent content = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, PetService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        openNotification = content; stopNotification = stop;
        Notification notification = companionNotification("单击互动 · 双击聊天 · 四击切换形象 · 长按直接说话");
        if (Build.VERSION.SDK_INT >= 34) startForeground(7, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(7, notification);
        screenReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                screenOn = Intent.ACTION_SCREEN_ON.equals(intent.getAction());
                if (!screenOn && pet != null) pet.setVisibility(View.GONE);
                else updateCharacterVisibility();
                if (!screenOn) { PhotoResultsWindow.closeAll(); removeBubble(); chatWindow.close(); if (gestures != null) gestures.cancel(); }
            }
        };
        IntentFilter filter = new IntentFilter(); filter.addAction(Intent.ACTION_SCREEN_OFF); filter.addAction(Intent.ACTION_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(screenReceiver, filter);
        battery=new BatteryReminders(this);battery.start();
    }
    private long shortcutDeadline;
    private final Runnable openShortcutChat=new Runnable(){@Override public void run(){
        if(shortcutDeadline==0)return;
        if(!Settings.canDrawOverlays(PetService.this)||getSystemService(KeyguardManager.class).isKeyguardLocked()){shortcutDeadline=0;return;}
        if(pet==null||!pet.isAttachedToWindow()||overlayWaiting){if(android.os.SystemClock.uptimeMillis()<shortcutDeadline)handler.postDelayed(this,100);else{shortcutDeadline=0;android.widget.Toast.makeText(PetService.this,"悬浮聊天尚未就绪，请检查悬浮窗设置",android.widget.Toast.LENGTH_LONG).show();}return;}
        shortcutDeadline=0;stopWander();if(gestures!=null)gestures.cancel();PhoneControlService.captureTarget();expandDock();ai.interacted();removeBubble();chatWindow.show();
    }};
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) { enabled(false); stopSelf(); return START_NOT_STICKY; }
        if((intent==null||REFRESH.equals(intent.getAction()))&&!wanted(this)){stopSelf();return START_NOT_STICKY;}
        if(intent!=null&&ChatShortcutActivity.ACTION.equals(intent.getAction())){shortcutDeadline=android.os.SystemClock.uptimeMillis()+5000;handler.removeCallbacks(openShortcutChat);handler.postDelayed(openShortcutChat,200);}
        enabled(true);handler.removeCallbacks(retryAttach);
        if(!Settings.canDrawOverlays(this)){suspendOverlay();handler.removeCallbacks(pulse);handler.postDelayed(pulse,1000);return START_STICKY;}
        restoreOverlay();
        if (pet == null) {
            pet = new PetView(this, new FrameStore(this));
            params = new WindowManager.LayoutParams(dp(repository.size()), dp(repository.bodyHeight()),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
            bodySize(dp(repository.size()),dp(repository.bodyHeight()));pet.cameraAngle(cameraBodyAngle);
            physicalLayout(params);
            params.x = repository.x(); params.y = repository.y();
            int savedSide = repository.dockSide();
            int screen = screenSize().x;
            boolean oldAtEdge = savedSide == -2 && (params.x <= 0 || params.x >= screen - params.width);
            docked = repository.snap() && !"full".equals(repository.edgeMode()) && (savedSide >= 0 || oldAtEdge);
            dockSide = savedSide >= 0 ? savedSide : EdgeDock.side(params.x, params.width, screen);
            dockStage=repository.dockStage();
            if (docked) dockGeometry();
            constrain();
            pet.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> updateCaptureMasks());
            params.alpha=touchOpacity();pet.setAlpha(1f);
            setupTouch();
            try { petWindow=new PetOverlayWindow(windows,pet,params,this::windowFailure,this::updateCaptureMasks,()->!moving&&(gestures==null||!gestures.active()),maximumTouchOpacity);petWindow.sync();pet.post(this::updateCaptureMasks); }
            catch (RuntimeException error) { windowFailure(error);if(petWindow!=null)petWindow.dispose();petWindow=null;pet=null;repository.overlayActive=false;handler.postDelayed(retryAttach,3000);return START_STICKY; }
            // Avoid counting time spent while the app and overlay were not running.
            repository.tick();
            updateCharacterVisibility();
            repository.overlayActive = true;
            ai.gameQuietWake();
            handler.removeCallbacks(pulse);handler.post(pulse);
        }
        applySettings();
        return START_STICKY;
    }
    private boolean holdVoice(){return getSharedPreferences("voice",MODE_PRIVATE).getBoolean("floatingHold",true);}
    private void setupTouch() {
        pet.setOnClickListener(view -> {
            ai.interacted();
            boolean wasDocked = docked;
            if(docked)advanceDock();
            if (repository.chibiLive2dOverlay() && !wasDocked && pet != null) {
                pet.chibiRenderer().onSingleTap(lastTapNormY, repository.expressionOverlay());
                pet.invalidate();
            }
            long before=repository.actionSequence();repository.tapAction();ai.flavorInteraction();
            long sequence=repository.actionSequence();
            if (!repository.quiet()) showBubble(repository.touchReply(),"",sequence!=before?sequence:-1);
        });
        ViewConfiguration config = ViewConfiguration.get(this);
        final int[] origin = new int[2];
        gestures = new PetGestures(Math.max(dp(10),config.getScaledTouchSlop()), config.getScaledDoubleTapSlop(),
            Math.min(200,ViewConfiguration.getDoubleTapTimeout()), Math.max(600,ViewConfiguration.getLongPressTimeout()),
            new PetGestures.Scheduler() {
                @Override public void postDelayed(Runnable task, long delay) { handler.postDelayed(task, delay); }
                @Override public void remove(Runnable task) { handler.removeCallbacks(task); }
            }, new PetGestures.Listener() {
                @Override public void onTapCount(int count) {
                    settleDockGesture();
                    if(count==1){onTap();return;}
                    if(count==3){showTogetherControls();return;}
                    if(count==4){onQuadTap();return;}
                    ai.interacted();
                    if(repository.trigger("click"+count,0)){pet.invalidate();return;}
                    if(count==2)onDoubleTap();
                }
                @Override public void onCancel(){settleDockGesture();}
                @Override public void onHoldDuration(long duration) {
                    settleDockGesture();
                    repository.cancelPointerAction();ai.interacted();
                    if(holdVoice()){onLongPress();return;}
                    if(repository.trigger("hold",duration)){pet.invalidate();return;}
                    onLongPress();
                }
                @Override public void onTap() { if (pet != null) {pet.performClick();pet.invalidate();} }
                @Override public void onQuadTap() {
                    ai.interacted(); expandDock(); removeBubble(); chatWindow.close();
                    OutsideCameraActivity.launch(PetService.this);
                }
                @Override public void onDoubleTap() { PhoneControlService.captureTarget();expandDock(); ai.interacted(); removeBubble(); chatWindow.show(); }
                @Override public void onLongPress() {
                    PhoneControlService.captureTarget();
                    expandDock(); ai.interacted();
                    removeBubble(); chatWindow.close();
                    if(holdVoice()){
                        if(VoiceCaptureActivity.isActive())return;
                        if(ai.busy()){android.widget.Toast.makeText(PetService.this,"桌宠正在回复，请稍后再说话",android.widget.Toast.LENGTH_SHORT).show();return;}
                        try{startActivity(new Intent(PetService.this,VoiceCaptureActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
                        catch(RuntimeException failure){android.widget.Toast.makeText(PetService.this,"收音窗口未能打开，请检查悬浮窗和系统后台限制",android.widget.Toast.LENGTH_SHORT).show();}
                        return;
                    }
                    startActivity(new Intent(PetService.this, MainActivity.class).putExtra("openChat", true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                }
                @Override public void onDrag(float dx, float dy) {
                    boolean starting=!moving;
                    moving = true; pet.dragging = true;
                    if(starting){settleDockGesture();repository.cancelActionForDrag();lastDragDx=0f;}
                    if (repository.chibiLive2dOverlay() && pet != null) {
                        pet.chibiRenderer().onDragMove(dx - lastDragDx);
                        lastDragDx = dx;
                    }
                    if (docked) {
                        OverlayTrace.record("dragUndock","side",dockSide,"x",params.x,"y",params.y,"dx",dx,"dy",dy);
                        expandDock(false);
                        origin[0]=params.x;origin[1]=params.y;
                    }
                    params.x = origin[0] + (int) dx; params.y = origin[1] + (int) dy; constrain(); update();
                }
                @Override public void onDragEnd() {
                    ai.interacted();
                    int width=screenSize().x;
                    android.graphics.Rect content=pet.freeArtworkBounds(params.width,params.height);
                    int near=repository.snap()?EdgeDock.snapContentSide(params.x,content.left,content.right,width,dp(EdgeDock.DRAG_SNAP_DISTANCE_DP)):-1;
                    if(near>=0){
                        dockStage="head";dockSide=near;
                        docked = !"full".equals(repository.edgeMode());
                        if (docked) dockGeometry();
                        params.x = docked?EdgeDock.x(dockSide,params.width,width):EdgeDock.contentX(dockSide,content.left,content.right,width);
                    }else{docked=false;pet.dockMode("full",dockSide);}
                    constrain();
                    repository.dockSide(docked ? dockSide : -1);repository.dockStage(docked?dockStage:"full");
                    if (repository.chibiLive2dOverlay() && pet != null) pet.chibiRenderer().onDragReleased();
                    repository.position(params.x, params.y); moving = false; pet.dragging = false; repository.clearPassive();
                    handler.post(PetService.this::update);
                }
                @Override public void onDragCancel() {
                    repository.position(params.x, params.y); moving = false;
                    if (pet != null) pet.dragging = false; repository.clearPassive();
                    handler.post(PetService.this::update);
                }
            });
        final boolean[] accepted={false};
        pet.setOnTouchListener((view, event) -> {
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
                accepted[0]=(docked&&gestures.continuesTap(event.getRawX(),event.getRawY(),event.getEventTime()))
                    ||pet.containsPet(event.getX(),event.getY());
                if(accepted[0])gameDockRestore=false;
            }
            // Cross-app pass-through is controlled by the window region, not a false View return.
            // Keep a missed pixel from falling through to this clickable View's default handler.
            if(!accepted[0])return true;
            if (event.getPointerCount() > 1) { gestures.cancel(); accepted[0]=false; return true; }
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        lastTapNormY = pet.getHeight() > 0 ? Math.max(0f, Math.min(1f, event.getY() / pet.getHeight())) : 0.5f;
                        if(repository.eyeTracking()){PetLiveEffects.setActivePointerScreenPoint(event.getRawX(),event.getRawY());PetLiveEffects.setGlobalGazeScreenPoint(event.getRawX(),event.getRawY(),SystemClock.uptimeMillis());}
                        stopWander();
                        origin[0] = params.x; origin[1] = params.y;
                        gestures.configure(repository.maxTaps(),holdVoice()?new long[]{600}:repository.holdThresholds());
                        gestures.down(event.getRawX(), event.getRawY(), event.getEventTime());
                        if(docked)pet.beginDockTap();
                        break;
                    case MotionEvent.ACTION_MOVE:
                        if(repository.eyeTracking())PetLiveEffects.setActivePointerScreenPoint(event.getRawX(),event.getRawY());
                        for(int i=0;i<event.getHistorySize();i++)gestures.moveHistorical(event.getHistoricalX(i)+event.getRawX()-event.getX(),event.getHistoricalY(i)+event.getRawY()-event.getY());
                        gestures.move(event.getRawX(), event.getRawY()); break;
                    case MotionEvent.ACTION_UP:
                        PetLiveEffects.clearActivePointer();
                        for(int i=0;i<event.getHistorySize();i++)gestures.moveHistorical(event.getHistoricalX(i)+event.getRawX()-event.getX(),event.getHistoricalY(i)+event.getRawY()-event.getY());
                        gestures.up(event.getRawX(), event.getRawY(), event.getEventTime());
                        if(!gestures.active())settleDockGesture();
                        accepted[0]=false;break;
                    case MotionEvent.ACTION_CANCEL:
                        gestures.cancel(); accepted[0]=false; break;
                }
            return true;
        });
    }
    private void updateCharacterVisibility(){
        if(pet==null||captureHidden)return;
        boolean visible=OverlayRecovery.showCharacter(screenOn,overlayWaiting,gestureHiddenUntil,SystemClock.uptimeMillis());
        int visibility=visible?View.VISIBLE:View.GONE;
        if(pet.getVisibility()!=visibility){
            pet.setVisibility(visibility);
            updateCaptureMasks();
        }
    }
    private void suspendOverlay(){
        if(!overlayWaiting){PhotoResultsWindow.closeAll();overlayWaiting=true;stopWander();if(gestures!=null)gestures.cancel();removeBubble();if(chatWindow!=null)chatWindow.close();if(pet!=null)pet.setVisibility(View.GONE);repository.overlayActive=false;getSharedPreferences("overlay_lifecycle",0).edit().putLong("permissionWaitAt",System.currentTimeMillis()).apply();}
        updateCaptureMasks();updateNotification();
    }
    private void restoreOverlay(){
        if(!overlayWaiting)return;overlayWaiting=false;
        if(pet!=null){updateCharacterVisibility();repository.overlayActive=pet.isAttachedToWindow();pet.invalidate();}
        android.content.SharedPreferences prefs=getSharedPreferences("overlay_lifecycle",0);prefs.edit().putInt("recoveryCount",prefs.getInt("recoveryCount",0)+1).putLong("lastRecoveryAt",System.currentTimeMillis()).apply();notificationAt=0;
    }
    private boolean recoverWindow(){
        if(pet.isAttachedToWindow()){repository.overlayActive=true;detachedSince=0;return false;}
        repository.overlayActive=false;
        long now=SystemClock.uptimeMillis();if(detachedSince==0)detachedSince=now;
        if(!OverlayRecovery.replaceDetached(true,false,detachedSince,now))return false;
        // A system-hidden but attached window is never recreated to override its protection.
        stopWander();if(gestures!=null)gestures.cancel();removeBubble();chatWindow.close();repository.position(params.x,params.y);
        if(petWindow!=null)petWindow.dispose();petWindow=null;
        pet=null;repository.overlayActive=false;detachedSince=0;lastSize=0;lastAppearance="";lastOverlayMode="";
        getSharedPreferences("overlay_lifecycle",0).edit().putLong("lastRecoveryAt",System.currentTimeMillis()).apply();
        onStartCommand(new Intent(this,PetService.class).setAction(REFRESH),0,0);return true;
    }
    private final Runnable pulse = new Runnable() {
        @Override public void run() {
            OverlayRecovery.State state=OverlayRecovery.state(wanted(PetService.this),Settings.canDrawOverlays(PetService.this));
            if(state==OverlayRecovery.State.OFF){stopSelf();return;}
            if(state==OverlayRecovery.State.WAITING){suspendOverlay();handler.postDelayed(this,1000);return;}
            if(captureHidden){handler.postDelayed(this,100);return;}
            restoreOverlay();
            if(pet==null){onStartCommand(new Intent(PetService.this,PetService.class).setAction(REFRESH),0,0);return;}
            updateCharacterVisibility();
            if(petWindow!=null&&petWindow.needsLayoutRetry())update();
            if(recoverWindow())return;
            repository.tick(); applySettings();
            android.graphics.Point viewport = screenSize();
            if (viewport.x != screenWidth || viewport.y != screenHeight) { stopWander();constrain(); update(); repository.position(params.x, params.y); }
            updateCaptureMasks();
            boolean unlocked = screenOn && !((KeyguardManager) getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked();
            if(unlocked&&!docked&&!moving&&pet.getVisibility()==View.VISIBLE){
                android.graphics.Rect painted=pet.freePaintedBounds(params.width,params.height);
                if(painted!=null){int recovered=EdgeDock.recoverContentX(params.x,painted.left,painted.right,viewport.x,dp(16));
                    if(recovered!=params.x){params.x=recovered;update();pet.postInvalidateOnAnimation();repository.position(params.x,params.y);}
                }
            }
            gameQuietPresentation();
            ai.chatOpen(togetherMenu||chatWindow.isShowing()||VoiceCaptureActivity.isActive());
            if (chatWindow.isShowing()||VoiceCaptureActivity.isActive()) ai.userActive(); else ai.proactive(unlocked);
            updateNotification();
            long idleNow=SystemClock.uptimeMillis();
            if(!ai.gameQuietActive()&&unlocked && !docked && !moving && !gestures.active() && !chatWindow.isShowing() && !repository.focusRunning() && "idle".equals(repository.action()) && idleNow>=nextIdleAction) {
                nextIdleAction=idleNow+15000;repository.trigger("idle",0);
            }
            if (unlocked) presentGameTrReply();
            if (!togetherMenu && ai.latestAt() > seenReply) {
                seenReply = ai.latestAt();
                final long replyStamp = seenReply;
                boolean newsReply=ai.automaticNewsReply(seenReply);
                boolean automatic=ai.automaticReply(seenReply);
                if (unlocked && !repository.quiet() && !chatWindow.isShowing()
                    && (!automatic||ai.automaticReplyAllowed(seenReply)) && (!newsReply||!ai.newsPausedForGame())) {
                    final String reply=ai.latestReply();
                    final boolean fNews=newsReply, fAuto=automatic;
                    Runnable presentReply = () -> {
                        if (current != PetService.this || seenReply != replyStamp || repository.quiet() || chatWindow.isShowing()) return;
                        if(fAuto||fNews){
                            boolean gameAllowed=fAuto&&ai.gameQuietActive()&&ai.automaticReplyAllowed(replyStamp);
                            showAutomaticBubble(reply,fNews,fNews,gameAllowed,false,shown->{});
                        }else showReplyBubble(reply,true,!MainActivity.isForeground()&&!VoiceCaptureActivity.isActive());
                    };
                    long sinceNotice = SystemClock.uptimeMillis() - ai.lastProactiveNotifyAt;
                    if (ai.lastProactiveNotifyAt > 0L && sinceNotice >= 0L && sinceNotice < 3000L) {
                        handler.postDelayed(presentReply, 5200L);
                    } else {
                        presentReply.run();
                    }
                }
            }
            if (bubbleAutomatic && (translationBubbleAt == 0 ? ai.gameTrActive()
                    : !ai.gameTrBubbleAllowed(translationOwner, translationSession))) removeBubble();
            if(!desktopBubbleHome.isEmpty())checkDesktopBubble();
            if (repository.quiet() || !unlocked || bubbleIsAutomaticNews&&ai.newsPausedForGame()||ai.gameQuietActive()&&bubbleAutomatic&&!bubbleGameWatch) removeBubble();
            if (!unlocked) { PhotoResultsWindow.closeAll(); chatWindow.close(); gestures.cancel(); }
            long now = SystemClock.uptimeMillis();
            if (!ai.gameQuietActive()&&screenOn && !docked && !moving && !gestures.active() && !chatWindow.isShowing() && repository.wander() && !repository.reduceMotion() && now >= nextWander && "idle".equals(repository.action())) {
                if (repository.chibiLive2dOverlay() && pet != null && !chibiJumping && !pet.chibiRenderer().isBusyWithMotion()) {
                    nextWander = now + 12_000L + (long) (Math.random() * 13_000.0);
                    startChibi2dJump(now);
                } else if (!repository.chibiLive2dOverlay()) {
                    nextWander = now + 12_000;
                    android.graphics.Point screen=screenSize();
                    int max=PetRotation.walkRange(screen.x,screen.y,params.width,params.height,cameraBodyAngle);
                    int position=PetRotation.walkPosition(params.x,params.y,max,cameraBodyAngle);
                    int extent=PetRotation.swaps(cameraBodyAngle)?params.height:params.width;
                    DirectionalWalk.Selection choice=repository.wanderSelection(position>WalkPath.margin(max,extent),position<max-WalkPath.margin(max,extent),Math.random()>.5?0:1);
                    if(choice!=null){
                        walkPack=repository.appearance();walkAction=choice.rule.optString("id");repository.playAction(walkAction);walkSequence=repository.actionSequence();
                        walkRemaining=WalkPath.displacement(position,max,extent,choice.direction,Math.random());walkWaitUntil=now+60000;walkMotion.reset();walkPixelsPerSecond=dp(3)*repository.actionFps(walkAction);pet.invalidate();handler.post(walkStep);
                    }
                }
            }
            if(battery!=null)battery.pulse(unlocked&&!ai.gameTrActive()&&!ai.gameQuietActive()&&!repository.quiet()&&(ai.settings.proactiveNotifyAllowed("battery")||(!ai.busy()&&!chatWindow.isShowing()&&bubble==null&&!VoiceCaptureActivity.isActive())));
            handler.postDelayed(this, screenOn ? 1000 : 15_000);
        }
    };
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private Notification companionNotification(String text) {
        return new Notification.Builder(this, "companion").setSmallIcon(R.drawable.ic_pet)
            .setContentTitle(repository.petName()+"正在陪伴你").setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
            .setOnlyAlertOnce(true).setOngoing(true).setContentIntent(openNotification)
            .addAction(new Notification.Action.Builder(null, "收起桌宠", stopNotification).build()).build();
    }
    private void updateNotification() {
        long now = SystemClock.uptimeMillis();
        if (now - notificationAt < 10000 || now - ai.lastProactiveNotifyAt < 8000) return;
        notificationAt = now;
        org.json.JSONObject status = ai.proactiveStatus();
        String text = overlayWaiting?"悬浮暂不可用，等待系统恢复；可点收起桌宠停止等待":"主动聊天：" + status.optString("message");
        if (!overlayWaiting&&!status.optString("lastResult").isEmpty()) text += "。" + status.optString("lastResult");
        if(ai.gameTrActive())text="GAME TR 英文翻译模式运行中；没英文自动静默"; else if(ai.togetherActive())text="一起看（"+(ai.watchScreenshot()?"定时截屏":"屏幕共享")+"）正在运行；三连击角色可停止";
        String fingerprint=repository.petName()+"|"+text;
        if (!fingerprint.equals(notificationText)) { notificationText = fingerprint; notifications.notify(7, companionNotification(text)); }
    }
    private String visibleDockStage(){
        String stage="head".equals(repository.edgeMode())?dockStage:repository.edgeMode();
        boolean replying=repository.replying()&&desktopBubbleHome.isEmpty();
        boolean hasEdgeArtwork=replying&&"head".equals(stage)&&pet.hasDockArtwork(dockSide);
        return EdgeDock.displayedStage(stage,replying,hasEdgeArtwork);
    }
    private final Runnable reconcileDockGesture=()->{
        if(pet==null||!docked||gestures!=null&&gestures.active())return;
        syncReplyDock();
        if(petWindow!=null&&petWindow.needsLayoutRetry())update();
    };
    private void settleDockGesture(){
        if(pet==null)return;
        pet.endDockTap();
        if(docked){
            handler.removeCallbacks(reconcileDockGesture);
            handler.post(reconcileDockGesture);
        }
    }
    private void syncReplyDock(){
        if(pet==null||!docked||gestures!=null&&gestures.active())return;
        String before=pet.dockWindowMode();
        String after=visibleDockStage();
        if(!before.equals(after)){
            int previousY=params.y,oldWidth=params.width,oldHeight=params.height;
            int displayHeight=screenSize().y;
            if("head".equals(before)&&"half".equals(after)){
                peekY=params.y;peekScreenHeight=displayHeight;peekHeight=params.height;
            }
            dockGeometry();
            constrain();
            if("head".equals(after)&&peekY>=0){
                params.y=peekScreenHeight==displayHeight?EdgeDock.y(peekY,params.height,displayHeight):
                    EdgeDock.reflow(peekY,peekScreenHeight,peekHeight,displayHeight,params.height);
                peekY=-1;
            }
            revealDockFrom(before,previousY,oldWidth,oldHeight);
            update();
        }
    }
    private void revealDockFrom(String previousMode,int previousY,int oldWidth,int oldHeight){
        OverlayTrace.record("dockStage","from",previousMode,"to",pet.dockWindowMode(),"side",dockSide,
            "x",params.x,"y",params.y,"width",params.width,"height",params.height,
            "oldWidth",oldWidth,"oldHeight",oldHeight);
        if(cameraBodyAngle==0&&"head".equals(previousMode)&&"half".equals(pet.dockWindowMode()))
            pet.startDockReveal(previousY-params.y,oldWidth,oldHeight);
    }
    private void dockGeometry() {
        String mode=visibleDockStage();
        if (repository.chibiLive2dOverlay() && ("head".equals(mode) || "half".equals(mode))) {
            int s = repository.size();
            float wFactor = "half".equals(mode) ? 0.54f : 0.34f;
            float hFactor = "half".equals(mode) ? 0.86f : 0.84f;
            bodySize(dp(s * wFactor), dp(s * hFactor));
        } else {
            bodySize(dp(EdgeDock.visibleWidth(repository.size(),mode,false)),dp("half".equals(mode)?repository.bodyHeight():EdgeDock.height(repository.size(),mode)));
        }
        pet.dockMode(mode,dockSide);
    }
    private void advanceDock(){
        if("head".equals(repository.edgeMode())&&"half".equals(EdgeDock.nextStage(dockStage))){
            String previousMode=pet.dockWindowMode();
            int previousY=params.y,oldWidth=params.width,oldHeight=params.height;
            dockStage="half";peekY=-1;dockGeometry();constrain();
            revealDockFrom(previousMode,previousY,oldWidth,oldHeight);
            update();
            repository.dockStage(dockStage);repository.position(params.x,params.y);
        }else {
            int popSide = dockSide;
            expandDock();
            if (repository.chibiLive2dOverlay() && pet != null) {
                // Keep window flush at screen edge so pop-out starts with ZERO gap and lands centered inside screen!
                pet.chibiRenderer().startPopOutFromEdge(popSide);
                pet.invalidate();
            }
        }
    }
    private void startChibi2dJump(long now) {
        if (pet == null || params == null) return;
        android.graphics.Point screen = screenSize();
        int minX = dp(12), maxX = Math.max(minX, screen.x - params.width - dp(12));
        int minY = dp(48), maxY = Math.max(minY, screen.y - params.height - dp(64));
        int roomL = Math.max(0, params.x - minX);
        int roomR = Math.max(0, maxX - params.x);
        int roomU = Math.max(0, params.y - minY);
        int roomD = Math.max(0, maxY - params.y);
        int minStep = dp(34);
        String facing = pet.chibiRenderer().currentFacing();
        double wL = roomL >= minStep ? (ChibiHeadLive2dRenderer.FACING_LEFT.equals(facing) ? 33.0 : 27.5) : 0.0;
        double wR = roomR >= minStep ? (ChibiHeadLive2dRenderer.FACING_RIGHT.equals(facing) ? 33.0 : 27.5) : 0.0;
        double wU = roomU >= minStep ? 22.5 : 0.0;
        double wD = roomD >= minStep ? 22.5 : 0.0;
        double total = wL + wR + wU + wD;
        if (total <= 0.0) return;
        double roll = Math.random() * total;
        int dx = 0, dy = 0, dirX = 0, dirY = 0;
        if (roll < wL) {
            dirX = -1;
            dx = -Math.min(roomL, dp(34) + (int) (Math.random() * dp(38)));
        } else if (roll < wL + wR) {
            dirX = 1;
            dx = Math.min(roomR, dp(34) + (int) (Math.random() * dp(38)));
        } else if (roll < wL + wR + wU) {
            dirY = -1;
            dy = -Math.min(roomU, dp(46) + (int) (Math.random() * dp(46)));
        } else {
            dirY = 1;
            dy = Math.min(roomD, dp(46) + (int) (Math.random() * dp(46)));
        }
        chibiJumpDirX = dirX;
        chibiJumpDirY = dirY;
        chibiJumpFromX = params.x;
        chibiJumpFromY = params.y;
        chibiJumpToX = Math.max(minX, Math.min(maxX, params.x + dx));
        chibiJumpToY = Math.max(minY, Math.min(maxY, params.y + dy));
        chibiJumpStartMs = now;
        chibiJumpDurationMs = pet.chibiRenderer().startWanderJump(dirX, dirY);
        chibiJumping = true;
        pet.invalidate();
        handler.post(chibiJumpStep);
    }
    private void expandDock(){expandDock(true);}
    private void expandDock(boolean publishWindow) {
        if (!docked) return;
        int beforeHeight = params.height;
        docked = false;dockStage="head";peekY=-1;repository.dockStage("full"); bodySize(dp(repository.size()),dp(repository.bodyHeight()));
        params.x = EdgeDock.x(dockSide, params.width, screenSize().x);
        params.y -= Math.max(0, (params.height - beforeHeight) / 2);
        pet.dockMode("full", dockSide); constrain();
        repository.dockSide(-1);
        if(publishWindow){update();repository.position(params.x,params.y);}
    }
    private void applySettings() {
        if (pet == null) return;
        int size = repository.size(); String mode = repository.edgeMode(); boolean snap = repository.snap();int visualScale=docked?100:pet.displayScale();String displayPack=pet.displayPack();int viewportScale=docked?100:pet.displayViewportScale();
        String overlayMode = repository.overlayMode();
        if (!displayPack.equals(lastDisplayPack)||visualScale!=lastVisualScale||viewportScale!=lastViewportScale || size != lastSize || !mode.equals(lastEdgeMode) || snap != lastSnap || !repository.appearance().equals(lastAppearance) || !overlayMode.equals(lastOverlayMode)) {
            lastOverlayMode = overlayMode;
            boolean scaleChanged=visualScale!=lastVisualScale||viewportScale!=lastViewportScale||!displayPack.equals(lastDisplayPack);lastViewportScale=viewportScale;lastVisualScale=visualScale;lastDisplayPack=displayPack;
            int oldWidth=params.width,oldHeight=params.height;
            lastSize = size; lastAppearance = repository.appearance(); lastEdgeMode = mode; lastSnap = snap;
            if (docked && (!snap || "full".equals(mode))) expandDock();
            if (docked) dockGeometry();
            else { bodySize(ActionScale.viewport(dp(size),viewportScale),ActionScale.viewport(dp(pet.displayBodyHeight()),viewportScale)); pet.dockMode("full", dockSide);if(scaleChanged){params.x=ActionScale.centeredOrigin(params.x,oldWidth,params.width);params.y=ActionScale.centeredOrigin(params.y,oldHeight,params.height);} }
            constrain(); update();
        }
        float opacity=touchOpacity();
        if(params.alpha!=opacity){params.alpha=opacity;update();}
        if(pet.getAlpha()!=1f)pet.setAlpha(1f);
    }
    @SuppressWarnings("deprecation")
    private android.graphics.Point screenSize(){
        android.graphics.Point size=new android.graphics.Point();windows.getDefaultDisplay().getRealSize(size);return size;
    }
    private void physicalLayout(WindowManager.LayoutParams layout){
        layout.gravity=Gravity.TOP|Gravity.LEFT;
        OverlayTrace.record("windowMovePolicy","result",WindowMovePolicy.apply(layout));
        layout.flags|=WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        if(Build.VERSION.SDK_INT>=28)layout.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        if(Build.VERSION.SDK_INT>=30){layout.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;layout.setFitInsetsTypes(0);layout.setFitInsetsSides(0);}
    }
    private void constrain() {
        android.graphics.Point size = screenSize();
        if (screenWidth > 0 && (screenWidth != size.x || screenHeight != size.y)) {
            params.x = EdgeDock.reflow(params.x, screenWidth, previousWidth, size.x, params.width);
            params.y = EdgeDock.reflow(params.y, screenHeight, previousHeight, size.y, params.height);
        }
        if (docked) params.x = EdgeDock.x(dockSide, params.width, size.x);
        if(docked)params.x=EdgeDock.y(params.x,params.width,size.x);
        else{android.graphics.Rect content=pet.freeArtworkBounds(params.width,params.height);params.x=EdgeDock.clampContentX(params.x,content.left,content.right,size.x);}
        params.y = EdgeDock.y(params.y, params.height, size.y);
        pet.screenEdge(docked&&cameraBodyAngle==0&&repository.snap()&&(params.x==0||params.x+params.width==size.x),params.x==0?0:params.x+params.width==size.x?1:dockSide);
        screenWidth = size.x; screenHeight = size.y; previousWidth = params.width; previousHeight = params.height;
    }
    private void update() {
        if(pet!=null&&petWindow!=null)try{petWindow.sync();}catch(RuntimeException error){windowFailure(error);}
        try{positionBubble();}catch(RuntimeException error){windowFailure(error);removeBubble();}
        updateCaptureMasks();
    }
    private final Runnable advanceBubble = new Runnable() {
        @Override public void run(){
            if(bubbleVoice!=null&&bubbleVoice.isSpeaking())handler.postDelayed(this,1000);
            else {
                boolean translation = translationBubbleAt != 0;
                removeBubble();
                if (translation) presentGameTrReply();
            }
        }
    };
    private void layoutBubbleText(String text) {
        bubble.setText(text);
        bubble.limitHeight(Math.min(screenSize().y-dp(40),dp(155)));
        bubble.setContentDescription(repository.petName()+"说："+text+"。上下滑动阅读，轻点关闭。"+(bubbleSoundOwner.isEmpty()?"":"关闭时停止铃声和震动。"));
    }
    static void keepAboveChat(int top){
        PetService service=current;
        if(service==null||service.pet==null||service.params==null||service.captureHidden)return;
        service.chatTop=top;
        int y=Math.max(0,top-service.params.height-service.dp(8));
        if(service.params.y>y){
            if(service.chatOriginalY<0)service.chatOriginalY=service.params.y;
            service.params.y=y;service.chatPlacedY=y;service.update();
        }
        if(service.bubble!=null)try{service.positionBubble();}catch(RuntimeException failure){service.removeBubble();}
    }
    static void chatClosed(){
        PetService service=current;if(service==null)return;
        service.chatTop=-1;
        if(service.params!=null&&service.chatOriginalY>=0&&service.params.y==service.chatPlacedY){
            service.params.y=service.chatOriginalY;service.constrain();service.update();
        }
        service.chatOriginalY=-1;service.chatPlacedY=-1;
        if(service.bubble!=null)try{service.positionBubble();}catch(RuntimeException failure){service.removeBubble();}
    }
    static void chatReply(String text){
        PetService service=current;
        if(service==null)return;
        service.deliverReplyBubble(()->{
            if(current!=service||!service.screenOn||((KeyguardManager)service.getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked())return;
            service.seenReply=service.ai.latestAt();service.showReplyBubble(text,true,true);
        });
    }

    private void deliverReplyBubble(Runnable deliver){
        // Completion normally runs on the main looper. Claim it before the periodic poll can replay it.
        if(Looper.myLooper()==Looper.getMainLooper())deliver.run();
        else handler.post(deliver);
    }

    static boolean readVoiceCaptureReply(String reply){
        PetService service=current;
        if(service==null||!replyAvailable()||!service.bubbleSpeechAllowed())return false;
        service.seenReply=service.ai.latestAt();
        service.showReplyBubble(reply,true,true);
        return service.bubbleAdded;
    }

    static boolean continueChatSpeech(String text,VoiceAssistant voice,ChatReplySpeech stream){
        PetService service=current;
        if(service==null||!replyAvailable()||service.captureHidden||service.repository.quiet())return false;
        service.showReplyBubble(text,true,voice==null);
        if(!service.bubbleAdded)return false;
        if(voice!=null){
            service.bubbleVoice=voice;
            service.continuedBubbleSpeech=stream;
            if(stream!=null)stream.continueInBubble(()->service.continuedBubbleSpeech==stream&&service.bubbleVoice==voice);
        }
        return true;
    }

    static void completeContinuedChatSpeech(ChatReplySpeech stream,String text){
        PetService service=current;
        if(service==null)return;
        service.seenReply=service.ai.latestAt();
        if(service.continuedBubbleSpeech!=stream||service.bubble==null)return;
        service.layoutBubbleText(text);
        service.positionBubble();
        service.handler.removeCallbacks(service.advanceBubble);
        service.handler.postDelayed(service.advanceBubble,service.ai.settings.bubbleSeconds()*1000L);
    }

    private boolean bubbleSpeechAllowed(){
        return !captureHidden&&!overlayWaiting&&!repository.quiet()&&!chatWindow.isShowing()
            &&VoiceAssistant.floatingAutomatic(this)&&VoiceAssistant.unlockedInteractive(this);
    }

    private void showReplyBubble(String text,boolean successful,boolean read){
        if(successful && repository.chibiLive2dOverlay() && pet != null){pet.chibiRenderer().onAiReply(text, repository.expressionOverlay()); pet.invalidate();}
        if(successful)showSpeechBubble(text,"");
        else showBubble(text,"",-1,true);
        if(read&&bubbleAdded&&bubbleSpeechAllowed())
            readBubbleWhenVisible(bubbleWindow,text,SystemClock.uptimeMillis()+2000);
    }

    private void readBubbleWhenVisible(View origin,String reply,long deadline){
        pendingBubbleRead=null;
        if(origin!=bubbleWindow||!bubbleAdded||!bubbleSpeechAllowed())return;
        if(origin.isAttachedToWindow()&&origin.getVisibility()==View.VISIBLE&&origin.getWindowVisibility()==View.VISIBLE){
            bubbleVoice=new VoiceAssistant(this,new VoiceAssistant.Listener(){
                @Override public void changed(){}
                @Override public void recognized(String text){}
            },true);
            bubbleVoice.speak(reply);
        }else if(SystemClock.uptimeMillis()<deadline){
            pendingBubbleRead=()->readBubbleWhenVisible(origin,reply,deadline);
            handler.postDelayed(pendingBubbleRead,100);
        }
    }

    private void stopBubbleSpeech(){
        if(pendingBubbleRead!=null){handler.removeCallbacks(pendingBubbleRead);pendingBubbleRead=null;}
        if(bubbleVoice!=null){bubbleVoice.destroy();bubbleVoice=null;}
    }
    static void notificationNotice(String text){
        PetService service=current;
        if(service!=null)service.handler.post(()->{
            if(current==service)service.showAutomaticBubble(text,false,true,false,false,shown->{});
        });
    }
    static void timerNotice(String text) {
        PetService service=current;
        if(service!=null && service.screenOn)service.handler.post(()->{if(current==service)service.showBubble(text);});
    }
    static void showGameTrBubble() {
        PetService service = current;
        if (service != null) service.handler.post(service::presentGameTrReply);
    }

    // Both the immediate callback and periodic refresh consume the same latest-only slot.
    private void presentGameTrReply() {
        long stamp = ai.latestGameTrAt();
        if (current != this || stamp <= seenGameTr || !ai.currentGameTrReply(stamp)
                || translationBubbleAt != 0 || !automaticBubbleAllowed()) return;
        String text = ai.latestGameTrReply();
        if (text == null || text.trim().isEmpty()) return;
        seenGameTr = stamp;
        showAutomaticBubble(text, false, false, true, false, stamp, shown -> {});
    }

    static void alarmNotice(String text,String soundOwner) {
        PetService service=current;
        if(service!=null&&service.screenOn)service.handler.post(()->{if(current==service)service.showSpeechBubble(text,soundOwner);});
    }
    private void showTogetherControls(){
        ai.interacted();chatWindow.close();
        boolean active=ai.togetherActive();
        showBubble(active?"一起看已开启，画面有新内容时我会评价。":"一起看：陪你逛商品、选外卖。开启后会按画面变化发送截图到你配置的 AI 接口，评价使用静音气泡。","",-1,true);
        if(bubble==null)return;
        togetherMenu=true;
        bubble.limitHeight(Math.min(screenSize().y-dp(40),dp(250)));
        bubble.addAction(active?"停止一起看":"开始一起看",()->{
            removeBubble();
            if(active){ai.stopTogether();showBubble("一起看已停止","",-1,true);return;}
            try{startActivity(new Intent(this,TogetherWatchActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
            catch(RuntimeException failure){showBubble("一起看入口未能打开，请在软件内开启","",-1,true);}
        });
        boolean trActive=ai.gameTrActive();
        bubble.addAction(trActive?"停止 GAME TR":"开启 GAME TR",()->{
            removeBubble();
            if(trActive){ai.stopGameTr();showBubble("GAME TR 已停止","",-1,true);return;}
            String err=ai.startGameTr();
            showBubble(err.isEmpty()?(ai.gameTrActive()?"GAME TR 已开启，检测到英文自动翻译":"请在系统窗口选择共享的游戏画面"):err,"",-1,true);
        });
        if(trActive){
            bubble.addAction("立即翻译当前画面",()->{
                removeBubble();
                String err=ai.gameTrForceNow();
                if(!err.isEmpty())showBubble(err,"",-1,true);
            });
        }
        bubble.setContentDescription("一起看菜单，点击按钮"+(active?"停止":"开启")+"；点击说明关闭菜单。");
        positionBubble();
    }
    private void showBubble(String text) {showBubble(text,"");}
    private void showBubble(String text,String soundOwner) {showBubble(text,soundOwner,-1);}
    private void showBubble(String text,String soundOwner,long tapSequence) {showBubble(text,soundOwner,tapSequence,false);}
    private void showSpeechBubble(String text,String soundOwner){
        showBubble(text,soundOwner,-1,true);
        if(bubbleAdded)PetRepository.replyPresence(this,bubbleWindow,true);
    }
    private void showBubble(String text,String soundOwner,long tapSequence,boolean keepDockStage) {
        showBubble(text,soundOwner,tapSequence,keepDockStage,"");
    }
    private void showBubble(String text,String soundOwner,long tapSequence,boolean keepDockStage,String desktopHome) {
        partialBubble=false;
        // Replacing or closing a bubble keeps the current reveal stage.
        removeBubble();
        bubbleSoundOwner=soundOwner;
        bubbleTapSequence=tapSequence;
        if (current != this || params == null || text.isEmpty() || !Settings.canDrawOverlays(this)) { return; }
        desktopBubbleHome=desktopHome;
        if(docked&&desktopHome.isEmpty()){
            String current="head".equals(repository.edgeMode())?dockStage:repository.edgeMode();
            String needed=EdgeDock.bubbleStage(current,keepDockStage);
            if(!needed.equals(current)){if("half".equals(needed))advanceDock();else expandDock();}
        }
        bubble = new ScrollableBubble(this);
        bubbleWindow=new android.widget.FrameLayout(this);
        bubbleWindow.addView(bubble,new android.widget.FrameLayout.LayoutParams(dp(250),android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        bubbleMeasuredAngle=-1;
        bubble.interaction = touching -> {handler.removeCallbacks(advanceBubble);if(!touching)handler.postDelayed(advanceBubble,translationBubbleAt != 0 ? TRANSLATION_MS : ai.settings.bubbleSeconds()*1000L);};
        layoutBubbleText(text);
        if(desktopHome.isEmpty()){
            bubbleBackground = new SpeechBubbleDrawable(getResources().getDisplayMetrics().density);
            bubble.setBackground(bubbleBackground);
        }else{
            android.graphics.drawable.GradientDrawable rounded=new android.graphics.drawable.GradientDrawable();
            rounded.setColor(PetTheme.PANEL);
            rounded.setStroke(dp(1),PetTheme.LINE);
            rounded.setCornerRadius(dp(12));
            bubble.setBackground(rounded);
            bubble.useFixedViewport();
        }
        bubble.setPadding(dp(12), dp(10), dp(12), dp(18));
        bubble.setOnClickListener(view -> {
            if(view!=bubble)return;
            if(partialBubble)streamBubble.dismiss();
            String owner=bubbleSoundOwner;
            if(owner.startsWith("reminder:"))ReminderStore.stopRinging(this,owner.substring("reminder:".length()));
            else if(owner.equals("timer"))PetTimer.silence(this);
            if(stopBubbleAnnouncement!=null)stopBubbleAnnouncement.run();
            long sequence=bubbleTapSequence;
            removeBubble();
            if(repository.finishBubbleTap(sequence)&&pet!=null)pet.invalidate();
        });
        bubbleParams = new WindowManager.LayoutParams(dp(250), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT);
        physicalLayout(bubbleParams);
        ScrollableBubble shownBubble = bubble;
        shownBubble.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (bubble == view && (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop)) positionBubble();
        });
        try {
            // addView attaches asynchronously: set the initial coordinates before adding the window.
            positionBubble();
            windows.addView(bubbleWindow, bubbleParams); bubbleAdded = true;
            if(desktopHome.isEmpty()&&text.equals(ai.latestReply())){
                org.json.JSONArray offers=ai.phoneSuggestionsFor(text);
                if(offers!=null)for(int i=0;i<Math.min(2,offers.length());i++){org.json.JSONObject offer=offers.optJSONObject(i);if(offer==null)continue;String token=offer.optString("id");
                    shownBubble.addAction(offer.optString("label"),()->ai.acceptPhoneSuggestion(this,token,(reply,error)->showBubble(error.isEmpty()?reply:error)));
                }
            }
            shownBubble.post(() -> { if (bubble == shownBubble) positionBubble(); });
            handler.postDelayed(advanceBubble, ai.settings.bubbleSeconds() * 1000L);
        }
        catch (RuntimeException ignored) { removeBubble(); }
    }
    private void positionBubble(){try{positionBubbleInternal();}catch(RuntimeException failure){windowFailure(failure);removeBubble();}}
    private void positionBubbleInternal() {
        if (bubble == null || bubbleParams == null || params == null) return;
        android.graphics.Point size = screenSize();
        if(!desktopBubbleHome.isEmpty()){
            positionDesktopBubble(size.x,size.y);
            updateCaptureMasks();
            return;
        }
        if(chatTop>0)size.y=Math.min(size.y,chatTop);
        boolean swap=PetRotation.swaps(cameraBodyAngle);
        int availableWidth=swap?size.y:size.x,availableHeight=swap?size.x:size.y;
        int width=Math.max(1,Math.min(dp(250),availableWidth));
        if(bubble.getMeasuredWidth()!=width||bubble.isLayoutRequested()||bubbleMeasuredAngle!=cameraBodyAngle){
            bubble.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(Math.max(1,availableHeight),View.MeasureSpec.AT_MOST));
            bubbleMeasuredAngle=cameraBodyAngle;
        }
        int height=Math.max(1,bubble.getMeasuredHeight());
        int anchorY = params.y, anchorH = params.height, bubbleGap = dp(8);
        if (repository.chibiLive2dOverlay() && cameraBodyAngle == 0) {
            int trim = Math.round(params.height * 0.16f);
            anchorY = params.y + trim;
            anchorH = Math.max(dp(24), params.height - trim * 2);
            bubbleGap = dp(2);
        }
        BubbleRotation.Placement position=BubbleRotation.place(size.x,size.y,params.x,anchorY,params.width,anchorH,width,height,cameraBodyAngle,bubbleGap,dp(20));
        bubbleParams.width=swap?height:width;bubbleParams.height=swap?width:height;bubbleParams.x=position.x;bubbleParams.y=position.y;
        int topPadding=dp(position.pointsUp?18:10),bottomPadding=dp(position.pointsUp?10:18);
        if(bubble.getPaddingTop()!=topPadding||bubble.getPaddingBottom()!=bottomPadding)bubble.setPadding(dp(12),topPadding,dp(12),bottomPadding);
        bubbleBackground.setPointer(position.pointsUp,position.pointer);
        android.widget.FrameLayout.LayoutParams content=(android.widget.FrameLayout.LayoutParams)bubble.getLayoutParams();
        if(content.width!=width||content.height!=height){content.width=width;content.height=height;bubble.setLayoutParams(content);}
        bubble.setPivotX(0);bubble.setPivotY(0);bubble.setRotation(cameraBodyAngle);
        bubble.setTranslationX(cameraBodyAngle==90?height:cameraBodyAngle==180?width:0);
        bubble.setTranslationY(cameraBodyAngle==180?height:cameraBodyAngle==270?width:0);
        if(bubbleAdded&&bubbleWindow.isAttachedToWindow())windows.updateViewLayout(bubbleWindow,bubbleParams);
        updateCaptureMasks();
    }
    private void positionDesktopBubble(int width,int height){
        int left=0,right=0,bottom=0;
        if(Build.VERSION.SDK_INT>=30){
            android.graphics.Insets safe=windows.getCurrentWindowMetrics().getWindowInsets()
                .getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            left=safe.left;right=safe.right;bottom=safe.bottom;
        }
        DesktopBubbleLayout.Frame frame=DesktopBubbleLayout.frame(width,height,left,right,bottom);
        boolean changed=bubbleParams.width!=frame.width()||bubbleParams.height!=frame.height()
            ||bubbleParams.x!=frame.x()||bubbleParams.y!=frame.y();
        bubbleParams.width=frame.width();bubbleParams.height=frame.height();
        bubbleParams.x=frame.x();bubbleParams.y=frame.y();
        android.widget.FrameLayout.LayoutParams params=(android.widget.FrameLayout.LayoutParams)bubble.getLayoutParams();
        if(params.width!=frame.width()||params.height!=frame.height()){
            params.width=frame.width();params.height=frame.height();bubble.setLayoutParams(params);
            bubble.limitHeight(frame.height());
            bubble.setPadding(dp(12),dp(10),dp(12),dp(10));
        }
        if(changed&&bubbleAdded&&bubbleWindow.isAttachedToWindow())windows.updateViewLayout(bubbleWindow,bubbleParams);
    }
    private void updateCaptureMasks() {
        java.util.ArrayList<Integer> bounds = new java.util.ArrayList<>();
        for (View view : new View[] { petWindow==null?null:petWindow.captureView(), bubbleWindow }) {
            if (view == null || !view.isAttachedToWindow() || view.getVisibility() != View.VISIBLE) continue;
            int[] location = new int[2]; view.getLocationOnScreen(location);
            int padding = dp(12);
            bounds.add(location[0] - padding); bounds.add(location[1] - padding);
            bounds.add(location[0] + view.getWidth() + padding); bounds.add(location[1] + view.getHeight() + padding);
        }
        int[] result = new int[bounds.size()];
        for (int i = 0; i < result.length; i++) result[i] = bounds.get(i);
        captureMasks = result;
    }
    private void removeBubble() {
        bubbleRevision++;
        if(!desktopBubbleHome.isEmpty())PetWallpaperService.desktopReplying(false);
        desktopBubbleHome="";
        handler.removeCallbacks(verifyDesktopBubble);
        if(bubbleWindow!=null)PetRepository.replyPresence(this,bubbleWindow,false);
        stopBubbleSpeech();
        continuedBubbleSpeech=null;
        stopBubbleAnnouncement=null;
        translationBubbleAt=0;
        translationOwner="";
        bubbleAutomatic=false;bubbleGameWatch=false;
        bubbleIsAutomaticNews=false;
        togetherMenu=false;
        handler.removeCallbacks(advanceBubble);
        if (bubble != null && bubbleAdded) {
            try { windows.removeView(bubbleWindow); }
            catch (RuntimeException ignored) { /* Window already removed by the system. */ }
        }
        bubbleTapSequence=-1;bubbleSoundOwner="";bubbleAdded = false; bubble = null; bubbleWindow=null; bubbleMeasuredAngle=-1; bubbleParams = null; bubbleBackground = null;

        updateCaptureMasks();
    }
    @Override public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        reflowAfterRotation();
    }
    static void cameraBodyRotation(int angle){
        PetService service=current;
        if(service!=null)service.handler.post(()->{if(current==service)service.rotateBody(angle);});
    }
    private void bodySize(int width,int height){
        params.width=PetRotation.swaps(cameraBodyAngle)?height:width;
        params.height=PetRotation.swaps(cameraBodyAngle)?width:height;
    }
    private void rotateBody(int angle){
        if(cameraBodyAngle==angle)return;
        if(pet==null||params==null){cameraBodyAngle=angle;return;}
        stopWander();if(gestures!=null)gestures.cancel();
        int oldWidth=params.width,oldHeight=params.height;
        int width=PetRotation.swaps(cameraBodyAngle)?oldHeight:oldWidth,height=PetRotation.swaps(cameraBodyAngle)?oldWidth:oldHeight;
        cameraBodyAngle=angle;pet.cameraAngle(angle);bodySize(width,height);
        params.x+=(oldWidth-params.width)/2;params.y+=(oldHeight-params.height)/2;
        constrain();update();repository.position(params.x,params.y);
    }
    private void reflowAfterRotation(){
        stopWander();
        if (bubble != null) {
            bubble.limitHeight(Math.min(screenSize().y-dp(40),dp(155)));
            if (translationBubbleAt == 0) {
                handler.removeCallbacks(advanceBubble);
                handler.postDelayed(advanceBubble, ai.settings.bubbleSeconds() * 1000L);
            }
        }
        if (pet != null) {
            if (gestures != null) gestures.cancel();
            constrain(); update(); repository.position(params.x, params.y);
        }
    }
    static boolean wakeVisible(){PetService service=current;return service!=null&&service.screenOn&&!service.overlayWaiting&&service.pet!=null&&service.pet.isAttachedToWindow()&&service.pet.getVisibility()==View.VISIBLE;}
    static boolean hasCaptureOverlay(){
        PetService service=current;
        return service!=null&&((service.pet!=null&&service.pet.getVisibility()==View.VISIBLE)
            ||(service.bubble!=null&&service.bubble.getVisibility()==View.VISIBLE)||service.chatWindow.isShowing());
    }
    static Runnable hideForCapture(){return hideForCapture(true);}
    static Runnable hideForCapture(boolean hideCharacter){
        PetService service=current;if(service==null)return ()->{};
        service.captureHidden=true;service.stopWander();
        View petView=service.pet,bubbleView=service.bubbleWindow;
        int bubbleVisibility=bubbleView==null?View.GONE:bubbleView.getVisibility();
        Runnable restoreChat=null,restorePhotos;
        try{
            if(hideCharacter&&petView!=null)petView.setVisibility(View.INVISIBLE);
            if(bubbleView!=null)bubbleView.setVisibility(View.INVISIBLE);
            restoreChat=service.chatWindow.hideForCapture();
            restorePhotos=PhotoResultsWindow.hideForCapture();
        }catch(RuntimeException failure){
            if(restoreChat!=null)try{restoreChat.run();}catch(RuntimeException ignored){}
            service.captureHidden=false;
            service.updateCharacterVisibility();
            if(bubbleView!=null)bubbleView.setVisibility(bubbleVisibility);
            throw failure;
        }
        final Runnable chatRestore=restoreChat,photosRestore=restorePhotos;
        service.updateCaptureMasks();
        return ()->{
            service.captureHidden=false;
            if(current!=service)return;
            boolean permission=Settings.canDrawOverlays(service);
            if(permission)service.updateCharacterVisibility();
            boolean allowed=service.screenOn&&permission
                &&!((KeyguardManager)service.getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked();
            if(allowed){
                chatRestore.run();photosRestore.run();
                if(service.bubbleWindow==bubbleView&&bubbleView!=null){
                    bubbleView.setVisibility(bubbleVisibility);
                }
            }else{
                service.chatWindow.close();PhotoResultsWindow.closeAll();
            }
            service.updateCaptureMasks();
        };
    }
    static void makeRoomForGesture(){
        PetService service=current;if(service==null||service.pet==null)return;
        service.stopWander();if(service.gestures!=null)service.gestures.cancel();service.removeBubble();
        service.gestureHiddenUntil=SystemClock.uptimeMillis()+800;
        if(service.pet.getVisibility()!=View.GONE){service.pet.setVisibility(View.GONE);service.updateCaptureMasks();}
        service.handler.removeCallbacks(service.restoreGestureVisibility);
        service.handler.postAtTime(service.restoreGestureVisibility,service.gestureHiddenUntil);
    }
    @Override public void onTaskRemoved(Intent root){getSharedPreferences("overlay_lifecycle",0).edit().putLong("lastTaskRemovedAt",System.currentTimeMillis()).apply();super.onTaskRemoved(root);}
    @Override public void onTrimMemory(int level){super.onTrimMemory(level);OfflineChatSpeech.trimMemory(level);if(pet!=null&&(level==android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW||level==android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL||level>=android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND))pet.clearWarmCache();}
    @Override public void onDestroy() {
        if(announcements!=null)announcements.stop();
        WakeWordService.pause(this);DepartureService.pause(this);
        if(battery!=null)battery.close();
        if(mailIdle!=null)mailIdle.stopAll();
        getSharedPreferences("overlay_lifecycle",0).edit().putLong("lastServiceStopAt",System.currentTimeMillis()).apply();
        if(current==this)current=null;
        ai.chatOpen(false);
        if (gestures != null) gestures.cancel();
        if (chatWindow != null) chatWindow.close();
        PhotoResultsWindow.closeAll();
        handler.removeCallbacksAndMessages(null);
        ai.stopTogether();removeBubble();
        if (screenReceiver != null) unregisterReceiver(screenReceiver);
        if(petWindow!=null)petWindow.dispose();petWindow=null;
        pet = null; params = null; captureMasks = new int[0]; repository.overlayActive = false; repository.save();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}

package com.requiem.pet;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.webkit.*;
import android.widget.Toast;
import android.widget.FrameLayout;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.graphics.Insets;
import android.media.projection.MediaProjectionManager;
import org.json.JSONObject;
import org.json.JSONArray;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Offline control center. Only the packaged app origin can reach the native bridge. */
public final class MainActivity extends Activity {
    private static volatile MainActivity resumed;
    static boolean isForeground(){return resumed!=null;}
    static void replyActionChanged(){
        MainActivity activity=resumed;
        WebView currentWeb=activity!=null?activity.web:null;
        if(currentWeb!=null)currentWeb.post(()->{if(resumed==activity)activity.push();});
    }
    private static final String ORIGIN = "appassets.androidplatform.net";
    private volatile WebView web;
    private PetRepository repository;
    private FrameStore frames;
    private AiController ai;
    private volatile VoiceAssistant voice;
    private volatile WakeGreeting greetingPreview;
    private volatile CloudController cloud;
    private String pendingNoteExport="",pendingWakeWord="";
    private final ExecutorService wakePreparation=Executors.newSingleThreadExecutor();
    private int wakePrepareTicket;
    private volatile String wakeConfigureStatus="";
    private volatile JSONObject assistantRoleStatus=JsonData.object("verified",false,"selected",false,"status","正在检测系统默认助理…");
    private String pendingDeparture="";
    private volatile String departureStatus="";
    private String pendingChatLocation;
    private boolean pendingChatLocationScreen;
    private android.app.AlertDialog clipDialog;
    private android.app.AlertDialog operationDialog;
    private String pendingAction = "idle", pendingPack = "q";
    private boolean startAfterPermission, pendingSprite;
    private android.app.AlertDialog spriteDialog, confirmationDialog;
    private JsResult confirmationResult;
    private volatile String calendarTestResult="尚未测试读取";
    private volatile boolean calendarTesting;
    private int calendarProbeTicket;
    private final ExecutorService capabilityReader=Executors.newSingleThreadExecutor();
    private final AiHttpClient capabilityClient=new AiHttpClient();
    private final JSONObject capabilityTests=new JSONObject();
    private volatile int capabilityTicket;
    private volatile boolean capabilityTesting;
    private final ExecutorService calendarReader=Executors.newSingleThreadExecutor();
    private final ExecutorService importer = Executors.newSingleThreadExecutor();
    private final ExecutorService previewLoader = Executors.newSingleThreadExecutor();

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed(){handleBackNavigation();}
    @SuppressWarnings("deprecation")
    private void handleBackNavigation(){
        if(web==null){super.onBackPressed();return;}
        web.evaluateJavascript("(function(){return typeof window.handleNoteBack==='function'&&window.handleNoteBack();})()",handled->{if(!"true".equals(handled))MainActivity.super.onBackPressed();});
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::handleBackNavigation);
        if(saved!=null){pendingNoteExport=saved.getString("pendingNoteExport","");pendingWakeWord=saved.getString("pendingWakeWord","");pendingDeparture=saved.getString("pendingDeparture","");}
        repository = PetRepository.get(this); frames = new FrameStore(this); ai = AiController.get(this);
        cloud=new CloudController(this,ai,this::push);
        if (saved != null) { pendingAction = saved.getString("pendingAction", "idle"); pendingPack = Appearance.normalize(saved.getString("pendingPack", "q")); pendingSprite=saved.getBoolean("pendingSprite"); startAfterPermission = saved.getBoolean("startAfterPermission"); }
        getWindow().setStatusBarColor(PetTheme.PAPER);
        getWindow().setNavigationBarColor(PetTheme.PAPER);
        getWindow().getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        web = new WebView(this);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(PetTheme.PAPER);
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
            root.requestApplyInsets();
        }
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true); settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false); settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.addJavascriptInterface(new Bridge(), "Native");
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onJsConfirm(WebView view,String url,String message,JsResult result) {
                Uri origin=Uri.parse(url);
                if(isFinishing()||isDestroyed()||!"https".equals(origin.getScheme())||!ORIGIN.equals(origin.getHost())){result.cancel();return true;}
                if(confirmationResult!=null){confirmationResult.cancel();confirmationResult=null;}
                if(confirmationDialog!=null)confirmationDialog.dismiss();
                confirmationResult=result;
                android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(MainActivity.this)
                    .setTitle("桌宠软件").setMessage(message)
                    .setPositiveButton("确定",(d,w)->resolveConfirmation(result,true))
                    .setNegativeButton("取消",(d,w)->resolveConfirmation(result,false))
                    .setOnCancelListener(d->resolveConfirmation(result,false)).create();
                confirmationDialog=dialog;
                dialog.setOnDismissListener(d->{if(confirmationDialog==dialog)confirmationDialog=null;});
                dialog.show();return true;
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                push();
                openWidgetPage(getIntent());
                if (getIntent().getBooleanExtra("openChat", false)) view.evaluateJavascript("tab('chat')", null);
                if((getIntent().getBooleanExtra("openCompanion",false)||getIntent().getBooleanExtra("openClock",false)))view.evaluateJavascript("tab(\"clock\")",null);
                if(getIntent().getBooleanExtra("openNotes",false))view.evaluateJavascript("tab(\"notes\")",null);
                if(getIntent().getBooleanExtra("openOperations",false))view.evaluateJavascript("window.showPhoneOperations && window.showPhoneOperations()",null);
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !("https".equals(request.getUrl().getScheme()) && ORIGIN.equals(request.getUrl().getHost()));
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl(); String path = uri.getPath();
                if (!"https".equals(uri.getScheme()) || !ORIGIN.equals(uri.getHost()) || path == null ||
                    !path.startsWith("/assets/") || path.contains(".."))
                    return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                try {
                    String file = path.substring(8);
                    String type = file.endsWith(".js") ? "text/javascript" : file.endsWith(".css") ? "text/css" : file.endsWith(".png") ? "image/png" : "text/html";
                    return new WebResourceResponse(type, "utf-8", getAssets().open(file));
                } catch (IOException error) { return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0])); }
            }
        });
        voice=new VoiceAssistant(this,new VoiceAssistant.Listener(){
            @Override public void changed(){push();}
            @Override public void recognized(String text){if(web!=null)web.evaluateJavascript("window.voiceResult && window.voiceResult("+JSONObject.quote(text)+")",null);}
        },true);
        web.loadUrl("https://" + ORIGIN + "/assets/index.html");
    }
    private void openWidgetPage(Intent intent){if(web!=null&&intent.getBooleanExtra("openTodos",false)){String id=intent.getStringExtra("taskId");if(id==null||!id.matches("[a-zA-Z0-9_-]{1,80}"))id="";web.evaluateJavascript("window.openTodos && window.openTodos("+JSONObject.quote(id)+")",null);return;}if(web!=null&&intent.hasExtra("widgetPage"))web.evaluateJavascript("typeof tab === 'function' && tab("+JSONObject.quote(WidgetModel.page(intent.getStringExtra("widgetPage")))+")",null);}
    private void resolveConfirmation(JsResult result,boolean accepted) {
        if(confirmationResult!=result)return;
        confirmationResult=null;if(accepted)result.confirm();else result.cancel();
    }
    private interface SnapshotPart { Object read() throws Exception; }
    private void snapshotPart(JSONObject value,String key,SnapshotPart part){
        try{value.put(key,part.read());}catch(Exception unavailable){/* One unavailable module must not erase unrelated saved settings. */}
    }
    private HeadphoneAnnouncements headphonePreview;
    private void previewHeadphones(String text){
        if(resumed!=this)return;
        if(headphonePreview==null)headphonePreview=new HeadphoneAnnouncements(this,
            ()->resumed==this&&!repository.quiet()&&!ai.gameQuietActive()&&!VoiceCaptureActivity.isActive());
        headphonePreview.offer(text);
        push();
    }
    private JSONObject snapshot() {
        JSONObject value=repository.snapshot(Settings.canDrawOverlays(this));
        snapshotPart(value,"floatingChatReadStatus",VoiceAssistant::chatReadStatus);
        snapshotPart(value,"floatingChatRead",()->VoiceAssistant.floatingAutomatic(this));
        snapshotPart(value,"floatingChatReadVoice",()->VoiceAssistant.floatingReadVoice(this));
        snapshotPart(value,"doubaoVoice",()->new DoubaoVoiceSettings(this).snapshot());
        snapshotPart(value,"kokoroSmooth",()->VoiceAssistant.kokoroSmooth(this));
        snapshotPart(value,"kokoroVoicePack",()->KokoroVoicePack.snapshot(this));
        snapshotPart(value,"headphoneAnnouncements",()->JsonData.object("enabled",HeadphoneAnnouncements.enabled(this),
            "headphonesOnly",HeadphoneAnnouncements.headphonesOnly(this),"playOverMedia",HeadphoneAnnouncements.playOverMedia(this),
            "supported",HeadphoneAnnouncements.supported(),"status",HeadphoneAnnouncements.status(),"permission",checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED));
        snapshotPart(value,"gameQuiet",()->ai.gameQuietSettingsSnapshot());
        snapshotPart(value,"notificationForwarding",()->NotificationForwarder.snapshot(this));
        snapshotPart(value,"wake",()->WakeWordService.snapshot(this).put("previewing",greetingPreview!=null).put("configureStatus",wakeConfigureStatus));
        snapshotPart(value,"life",()->JsonData.object("continuity",ai.continuityEnabled(),"departure",DepartureService.snapshot(this).put("configureStatus",departureStatus)));
        snapshotPart(value,"systemAssistant",()->assistantRoleStatus);
        snapshotPart(value,"widgetSupport",()->WidgetSupport.snapshot(this));
        snapshotPart(value,"tasks",()->ReminderStore.snapshot(this));
        snapshotPart(value,"overlayLifecycle",()->PetService.lifecycle(this));
        snapshotPart(value,"countdown",()->PetTimer.snapshot(this));
        snapshotPart(value,"batteryReminders",()->BatteryReminders.snapshot(this));
        snapshotPart(value,"phoneControl",()->PhoneOperations.snapshot(this));
        snapshotPart(value,"calendarAccess",()->CalendarSchedule.settings(this).put("testResult",calendarTestResult).put("testing",calendarTesting));
        snapshotPart(value,"voice",()->{VoiceAssistant currentVoice=voice;return currentVoice==null?new JSONObject():currentVoice.snapshot();});
        snapshotPart(value,"customActions",()->frames.counts(repository.appearance()));
        snapshotPart(value,"customActionsByPack",()->new JSONObject().put("q",frames.counts("q")).put("normal",frames.counts("normal")));
        snapshotPart(value,"actionCatalog",()->repository.catalog().snapshot());
        snapshotPart(value,"frameRevision",()->frames.revision());
        snapshotPart(value,"ai",()->ai.snapshot());
        snapshotPart(value,"cloud",()->{CloudController currentCloud=cloud;return currentCloud==null?new JSONObject():currentCloud.snapshot();});
        snapshotPart(value,"capabilities",()->{JSONObject testsCopy;synchronized(capabilityTests){testsCopy=new JSONObject(capabilityTests.toString());}return CapabilityCheck.rows(value,testsCopy);});
        snapshotPart(value,"capabilityTesting",()->capabilityTesting);
        return value;
    }
    private void push() {
        if (web != null) web.evaluateJavascript("window.applyNative && window.applyNative(" + snapshot() + ")", null);
    }
    private void report(String message) {
        if (web != null) web.evaluateJavascript("window.showToast && window.showToast(" + JSONObject.quote(message) + ")", null);
    }
    private void capabilityTest(String kind){
        if(capabilityTesting){report("检测正在进行，可取消后重试");return;}
        if(ai.busy()){report("请先完成或停止当前回复");return;}
        if(!java.util.Arrays.asList("device","screen","daily","watch").contains(kind))return;
        capabilityTesting=true;final int ticket=++capabilityTicket;
        synchronized(capabilityTests){try{capabilityTests.put(kind,"检测中…");}catch(Exception ignored){}}push();
        if(kind.equals("screen")){
            if(!ScreenService.active){finishCapability(ticket,kind,"尚未开启画面读取，请先在桌宠页开启");return;}
            ScreenService.freshFrame(frame->finishCapability(ticket,kind,frame!=null&&!frame.blank?"已成功读取本机画面；本次未上传模型":"本次未取得可用画面，请检查共享是否被系统停止"));return;
        }
        if(capabilityReader.isShutdown()){capabilityTesting=false;return;}
        try{capabilityReader.execute(()->{
            if(ticket!=capabilityTicket)return;
            String result;
            try{
                if(kind.equals("device")){
                    JSONObject data=DeviceInfo.read(MainActivity.this,true);int count=0;
                    for(String field:new String[]{"app_version","local_time","battery_percent","model","network_active","ram_total_bytes"})if(data.has(field))count++;
                    result="本机信息读取完成："+count+"/6 项可读；未调用模型";
                }else{
                    AiSettings selected=kind.equals("watch")?ai.watchSettings:ai.settings;
                    if(!selected.ready())throw new IllegalArgumentException("尚未配置此接口和 API Key");
                    JSONObject request=AiProtocol.request(selected.model(),"只做接口连通测试，不调用工具。",new org.json.JSONArray(),"只回复：连接正常",null,false);
                    request.put(request.has("max_completion_tokens")?"max_completion_tokens":"max_tokens",128);
                    if(kind.equals("watch"))AiThinking.apply(request,selected.endpoint(),selected.thinking());
                    long started=SystemClock.elapsedRealtime();final boolean[] received={false};
                    if(ai.streaming())capabilityClient.sendStreaming(selected.endpoint(),selected.key(),request,false,text->{if(!text.isEmpty())received[0]=true;});
                    else capabilityClient.send(selected.endpoint(),selected.key(),request);
                    result="文本连接成功，耗时 "+String.format(java.util.Locale.ROOT,"%.1f",(SystemClock.elapsedRealtime()-started)/1000.0)+" 秒；"+(received[0]?"已收到流式文字":"接口返回完整正文")+"。未验证图片或搜索权限";
                }
            }catch(Exception failure){String reason=failure.getMessage();result=reason!=null&&reason.matches("(?s).*[\\u4e00-\\u9fff].*")?reason:"网络连接失败，请检查接口地址和网络";}
            final String message=result;runOnUiThread(()->finishCapability(ticket,kind,message));
        });}catch(RejectedExecutionException ignored){capabilityTesting=false;}
    }
    private void finishCapability(int ticket,String kind,String message){
        if(isDestroyed()||ticket!=capabilityTicket)return;
        capabilityTesting=false;synchronized(capabilityTests){try{capabilityTests.put(kind,"最近检测："+message);}catch(Exception ignored){}}push();
    }
    private void resetCapabilityTests(){
        capabilityTicket++;capabilityClient.cancel();capabilityTesting=false;
        synchronized(capabilityTests){for(String kind:new String[]{"daily","watch","device","screen"})capabilityTests.remove(kind);}
    }
    private void restoreSavedServices(){
        new Handler(Looper.getMainLooper()).postDelayed(()->{
            if(resumed!=MainActivity.this||isFinishing()||isDestroyed())return;
            WakeWordService.resumeSaved(this);DepartureService.resumeSaved(this);NotificationForwarder.resumeSaved(this);push();
        },400);
    }
    private void launchPet() {
        if (!Settings.canDrawOverlays(this)) {
            startAfterPermission = true;
            try { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))); }
            catch (RuntimeException error) { startAfterPermission = false; report("请在系统设置中允许本应用显示悬浮窗"); }
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 12);
        try { startForegroundService(new Intent(this, PetService.class));restoreSavedServices(); }
        catch (RuntimeException error) { report("桌宠启动失败，请检查系统悬浮窗和后台限制"); }
    }
    private void shareScreen() {
        if (ScreenService.active) { report("画面共享已开启"); return; }
        if (!ai.settings.vision()&&!ai.watchSettings.vision()) { report("请在 AI 设置选择支持图片的模型并开启图片支持"); return; }
        try {
            MediaProjectionManager manager = (MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
            Intent permission = Build.VERSION.SDK_INT >= 34 ? manager.createScreenCaptureIntent(android.media.projection.MediaProjectionConfig.createConfigForDefaultDisplay()) : manager.createScreenCaptureIntent();
            startActivityForResult(permission, 30);
        }
        catch (RuntimeException failure) { report("当前系统无法启动画面共享"); }
    }
    @Override protected void onResume() {
        super.onResume();resumed=this;assistantRoleStatus=SystemAssistant.snapshot(this);
        if(web!=null){web.onResume();web.evaluateJavascript("window.setPetPageActive && window.setPetPageActive(true)",null);}
        PetService.resumeWanted(this);
        restoreSavedServices();
        PetWidgetProvider.refresh(this);
        if(repository.focusRunning())repository.focus("cancel",0);
        try{ReminderStore.restore(this);}catch(IllegalArgumentException failure){report(failure.getMessage());}
        if(voice!=null)voice.refreshOutput();
        if (startAfterPermission) {
            startAfterPermission = false;
            if (Settings.canDrawOverlays(this)) launchPet();
            else report("尚未获得悬浮窗权限，仍可在面板中互动");
        }
        push();
    }
    private void closeGreetingPreview(){WakeGreeting old=greetingPreview;greetingPreview=null;if(old!=null)old.close();}
    private void testWakeGreeting(){
        if(greetingPreview!=null){closeGreetingPreview();push();return;}
        if(resumed!=this){report("请回到软件设置再试听");return;}
        if(voice!=null&&(voice.snapshot().optBoolean("listening")||voice.snapshot().optBoolean("speaking"))){report("请先停止当前语音会话再试听");return;}
        greetingPreview=new WakeGreeting(this,()->{greetingPreview=null;push();},text->push());
        greetingPreview.start();push();
    }
    @Override protected void onPause() { if(headphonePreview!=null)headphonePreview.stop();closeGreetingPreview(); if(resumed==this)resumed=null;ai.inputActive("main",false);if(voice!=null)voice.stop();repository.save();if(web!=null){web.evaluateJavascript("window.setPetPageActive && window.setPetPageActive(false)",null);web.onPause();} super.onPause(); }
    private void requestPhoneOperation(String raw){
        if(operationDialog!=null){report("请先确认或取消当前操作");return;}
        if(PhoneControlService.busy()){report("上一个手机操作尚未结束，请稍后重试");return;}
        final PhoneOperations.Plan plan;
        try{plan=PhoneOperations.prepare(this,raw);}catch(IllegalArgumentException failure){report(failure.getMessage());return;}
        if(voice!=null)voice.stop();
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this)
            .setTitle("确认手机操作").setMessage(plan.description)
            .setNegativeButton("取消",(d,w)->{})
            .setPositiveButton("执行一次",(d,w)->{
                String error=PhoneOperations.execute(this,plan,false);
                if(!error.isEmpty())report(error);else if(!plan.receipt.isEmpty())report(plan.receipt);
            }).create();
        operationDialog=dialog;dialog.setOnDismissListener(d->{if(operationDialog==dialog)operationDialog=null;});dialog.show();
    }
    private void configureWake(boolean enabled,String rawWord){
        if(isFinishing()||isDestroyed())return;
        if(!enabled){pendingWakeWord="";wakePrepareTicket++;WakeWordService.stop(this);try{getSharedPreferences("voice",0).edit().putString("wakeWord",WakeWords.validate(rawWord)).apply();}catch(IllegalArgumentException ignored){}wakeConfigureStatus="已关闭语音唤醒，麦克风已释放";push();return;}
        final String word;
        try{word=WakeWords.validate(rawWord);}catch(IllegalArgumentException invalid){wakeConfigureStatus=invalid.getMessage();push();return;}
        final int ticket=++wakePrepareTicket;
        if(Build.VERSION.SDK_INT<29){wakeConfigureStatus="本地语音唤醒需要Android 10及以上，长按语音仍可使用";push();return;}
        if(!repository.overlayActive||!Settings.canDrawOverlays(this)){wakeConfigureStatus="请先开启悬浮桌宠，再保存并开启语音唤醒";push();return;}
        if(!android.speech.SpeechRecognizer.isRecognitionAvailable(this)){wakeConfigureStatus="未找到手机语音识别服务，请先确认长按语音可用";push();return;}
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){pendingWakeWord=word;wakeConfigureStatus="请允许麦克风以开启本地唤醒";push();requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},75);return;}
        wakeConfigureStatus="正在检查唤醒词…";push();
        if(wakePreparation.isShutdown())return;
        try{wakePreparation.execute(()->{
            String error="";try{WakeModel.compile(this,word);}catch(Exception failure){error=failure instanceof IllegalArgumentException?failure.getMessage():"唤醒词转换失败，请检查唤醒词的读音";}
            final String failure=error;
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed()||ticket!=wakePrepareTicket)return;
                if(!failure.isEmpty()){wakeConfigureStatus=failure;push();return;}
                if(resumed!=MainActivity.this){wakeConfigureStatus="请回到软件设置，再点击保存并开启";push();return;}
                getSharedPreferences("voice",0).edit().putString("wakeWord",word).putBoolean("wakeEnabled",true).apply();
                try{startForegroundService(new Intent(this,WakeWordService.class));wakeConfigureStatus="已保存：说“"+word+"”进入语音识别";}
                catch(RuntimeException blocked){wakeConfigureStatus="系统未允许后台麦克风服务，请保持软件前台再开启";}
                push();
            });
        });}catch(RejectedExecutionException ignored){}
    }
    private void configureDeparture(String action,int meters){configureDeparture(action,meters,"");}
    private void configureDeparture(String action,int meters,String requestedName){
        if(isFinishing()||isDestroyed())return;
        DepartureService.clearResult();
        if(action.equals("off")){pendingDeparture="";DepartureService.stop(this);if(DepartureRange.valid(meters))DepartureService.prefs(this).edit().putInt("radius",meters).putInt("rangeVersion",1).apply();departureStatus="出门提醒已关闭";push();return;}
        if(action.equals("clear")){pendingDeparture="";try{PlaceStore.clear(this);DepartureService.stop(this);departureStatus="已删除本机全部常驻地点";}catch(IllegalArgumentException failed){departureStatus=failed.getMessage();}push();return;}
        if(!action.equals("home")&&!action.equals("on")){departureStatus="位置设置无效";push();return;}
        if(!DepartureRange.valid(meters)){departureStatus="离开范围需为100–2000米";push();return;}
        final String placeName;final long placeRevision;
        try{PlaceBook book=PlaceStore.load(this);placeRevision=book.revision();placeName=action.equals("home")?book.prepareName(requestedName):"";if(action.equals("on")&&book.size()==0){departureStatus="请先添加一个常驻地点";push();return;}}
        catch(IllegalArgumentException invalid){departureStatus=invalid.getMessage();push();return;}
        if(!repository.overlayActive){departureStatus="请先开启悬浮桌宠";push();return;}
        if(!DepartureService.permitted(this)){pendingDeparture=JsonData.object("action",action,"meters",meters,"name",placeName).toString();requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION},76);return;}
        if(!getSystemService(android.location.LocationManager.class).isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)&&!getSystemService(android.location.LocationManager.class).isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)){departureStatus="请先在系统设置开启位置服务";push();return;}
        DepartureService.prefs(this).edit().putInt("radius",meters).putInt("rangeVersion",1).putBoolean("enabled",!action.equals("home")||DepartureService.prefs(this).getBoolean("enabled",false)).apply();
        String captureToken=action.equals("home")?java.util.UUID.randomUUID().toString():"";
        if(action.equals("home")){if(!DepartureService.prefs(this).edit().putString("captureToken",captureToken).commit()){departureStatus="定位请求保存失败，请重试";push();return;}}else DepartureService.prefs(this).edit().remove("captureToken").apply();
        try{startForegroundService(new Intent(this,DepartureService.class).setAction(action).putExtra("placeName",placeName).putExtra("placeRevision",placeRevision).putExtra("captureToken",captureToken));departureStatus=action.equals("home")?"已请求新增地点，定位结果见下方":"已请求开启位置检测，请等待常驻地点内的有效定位";}
        catch(RuntimeException denied){DepartureService.prefs(this).edit().remove("captureToken").apply();departureStatus="系统未允许启动定位，请保持软件前台再试";}
        push();
    }
    private void startVoice(){
        if(ai.busy()){report("请等桌宠回复完成后再说话");return;}
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},51);return;}
        if(voice!=null)voice.startInput();
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
        if(request==77){
            String prompt=pendingChatLocation;
            pendingChatLocation=null;
            if(prompt!=null&&!isDestroyed())new Bridge().sendChat(prompt,pendingChatLocationScreen,false);
            return;
        }
        if(request==82){
            boolean granted=results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED;
            if(!granted)report("需要附近设备权限识别蓝牙耳机");
            push();return;
        }
        if(request==76){String action=pendingDeparture;pendingDeparture="";if(!action.isEmpty()&&DepartureService.permitted(this)){try{JSONObject choice=new JSONObject(action);new Handler(Looper.getMainLooper()).postDelayed(()->{if(resumed==MainActivity.this)configureDeparture(choice.optString("action"),choice.optInt("meters",DepartureRange.DEFAULT),choice.optString("name"));},250);}catch(Exception invalid){departureStatus="请重新保存位置设置";push();}}else{departureStatus="需要精确位置权限才能可靠判断离开，未开启提醒；其他功能仍可使用";push();}return;}
        if(request==75){String word=pendingWakeWord;pendingWakeWord="";if(word.isEmpty())return;if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)new Handler(Looper.getMainLooper()).postDelayed(()->configureWake(true,word),250);else{wakeConfigureStatus="未允许麦克风，未启用唤醒";push();}return;}
        if(request==74){CalendarSchedule.enable(this,results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED);push();report(CalendarSchedule.enabled(this)?"已启用只读手机日历，聊天可使用日程标题与时间":"未启用日历读取；日期、农历和节日查询仍可使用");}
        if(request==12)push();
        if(request==51){if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)startVoice();else report("语音输入需要麦克风权限；文字聊天仍可使用");}
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent); setIntent(intent);openWidgetPage(intent);
        if(web!=null&&(intent.getBooleanExtra("openCompanion",false)||intent.getBooleanExtra("openClock",false)))web.evaluateJavascript("tab(\"clock\")",null);
        if(web!=null&&intent.getBooleanExtra("openNotes",false))web.evaluateJavascript("tab(\"notes\")",null);
        if(web!=null&&intent.getBooleanExtra("openOperations",false))web.evaluateJavascript("window.showPhoneOperations && window.showPhoneOperations()",null);
        if (web != null && intent.getBooleanExtra("openChat", false))
            web.evaluateJavascript("typeof tab === 'function' && tab('chat')", null);
    }
    @Override protected void onSaveInstanceState(Bundle saved) {
        saved.putString("pendingNoteExport",pendingNoteExport);saved.putString("pendingWakeWord",pendingWakeWord);saved.putString("pendingDeparture",pendingDeparture);
        saved.putBoolean("pendingSprite",pendingSprite); saved.putString("pendingPack", pendingPack); saved.putString("pendingAction", pendingAction); saved.putBoolean("startAfterPermission", startAfterPermission); super.onSaveInstanceState(saved);
    }
    @Override public boolean dispatchTouchEvent(MotionEvent ev){
        if(ev!=null&&(repository==null||repository.eyeTracking())){
            int action=ev.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_MOVE){PetLiveEffects.setActivePointerScreenPoint(ev.getRawX(),ev.getRawY());PetLiveEffects.setGlobalGazeScreenPoint(ev.getRawX(),ev.getRawY(),android.os.SystemClock.uptimeMillis());}
            else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){PetLiveEffects.clearActivePointer();PetLiveEffects.setGlobalGazeScreenPoint(ev.getRawX(),ev.getRawY(),android.os.SystemClock.uptimeMillis());}
        }
        return super.dispatchTouchEvent(ev);
    }
    @Override protected void onDestroy() {
        closeGreetingPreview();wakePrepareTicket++;wakePreparation.shutdownNow();
        if(operationDialog!=null){operationDialog.dismiss();operationDialog=null;}
        if(voice!=null){voice.destroy();voice=null;}
        if(cloud!=null){cloud.destroy();cloud=null;}
        capabilityTicket++;capabilityClient.cancel();capabilityReader.shutdownNow();importer.shutdown();previewLoader.shutdownNow();calendarReader.shutdownNow();
        if(confirmationResult!=null){confirmationResult.cancel();confirmationResult=null;}
        if(confirmationDialog!=null){confirmationDialog.dismiss();confirmationDialog=null;}
        if (web != null) { web.removeJavascriptInterface("Native"); web.destroy(); web = null; }
        if(spriteDialog!=null)spriteDialog.dismiss();if(clipDialog!=null){clipDialog.dismiss();clipDialog=null;} super.onDestroy();
    }
    @Override public void onTrimMemory(int level){
        super.onTrimMemory(level);
        OfflineChatSpeech.trimMemory(level);
    }
    private static final int KOKORO_IMPORT_REQUEST = 86;

    private static void refreshVoicePack() {
        MainActivity active = resumed;
        if (active != null) active.push();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if(request==KOKORO_IMPORT_REQUEST){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null)
                KokoroVoicePack.importZip(this,data.getData(),MainActivity::refreshVoicePack);
            return;
        }
        if(request==85){assistantRoleStatus=SystemAssistant.snapshot(this);push();return;}
        if(cloud!=null&&cloud.activityResult(request,result,data))return;
        if(request==44){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null&&!capabilityReader.isShutdown()){Uri source=data.getData();try{capabilityReader.execute(()->{try(InputStream input=getContentResolver().openInputStream(source)){if(input==null)throw new IOException();ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] block=new byte[4096];int count;while((count=input.read(block))!=-1){if(bytes.size()+count>100000)throw new IllegalArgumentException("Markdown 文件过大，最多20000字");bytes.write(block,0,count);}String text=java.nio.charset.StandardCharsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(bytes.toByteArray())).toString().replaceFirst("^\\uFEFF", "");ReminderStore.saveNote(MainActivity.this,"",text,"","");runOnUiThread(()->{push();report("Markdown 已导入笔记库");});}catch(Exception failure){runOnUiThread(()->report(failure instanceof IllegalArgumentException?failure.getMessage():"笔记导入失败，请使用 UTF-8 文本；原笔记保留"));}});}catch(RejectedExecutionException ignored){}}return;
        }
        if(request==43){
            String content=pendingNoteExport;pendingNoteExport="";
            if(result==RESULT_OK&&data!=null&&data.getData()!=null&&!capabilityReader.isShutdown()){Uri destination=data.getData();try{capabilityReader.execute(()->{try(OutputStream output=getContentResolver().openOutputStream(destination)){if(output==null)throw new IOException();output.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));runOnUiThread(()->report("Markdown 笔记已导出"));}catch(Exception failure){runOnUiThread(()->report("笔记导出失败，本机笔记保留"));}});}catch(RejectedExecutionException ignored){}}return;
        }
        if(request==54){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null&&!capabilityReader.isShutdown()){Uri src=data.getData();try{capabilityReader.execute(()->{try(InputStream input=getContentResolver().openInputStream(src)){if(input==null)throw new IOException("文件不可读");JSONObject r=ai.importStory(input);final int total=r.optInt("total",0);runOnUiThread(()->report("已导入覆盖角色故事（共 "+total+" 章）"));}catch(Exception failed){String msg=failed.getMessage();runOnUiThread(()->report(msg==null||msg.isEmpty()?"导入失败，原故事保留":msg));}});}catch(RejectedExecutionException ignored){}}return;
        }
        if(request==49){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null&&!capabilityReader.isShutdown()){Uri target=data.getData();try{capabilityReader.execute(()->{try(OutputStream output=getContentResolver().openOutputStream(target)){if(output==null)throw new IOException();ai.exportStory(output);runOnUiThread(()->report("角色故事已导出"));}catch(Exception failed){runOnUiThread(()->report("故事导出失败，原章节保留"));}});}catch(RejectedExecutionException ignored){}}return;
        }
        if(request==47){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null)try(OutputStream output=getContentResolver().openOutputStream(data.getData())){
                if(output==null)throw new IOException("文件不可写");
                output.write(ai.automationSnapshot().toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                report("自动记忆与追踪记录已导出");
            }catch(Exception error){report("导出失败，原记录保留");}
            return;
        }
        if(request==51){
            if(result==RESULT_OK&&data!=null&&data.getData()!=null){
                Uri uri=data.getData();
                if(!importer.isShutdown())try{importer.execute(()->{
                    try{PetWallpaperService.importBackground(this,uri);runOnUiThread(()->{report("壁纸背景已保存");push();});}
                    catch(Exception|OutOfMemoryError failure){runOnUiThread(()->report("背景图片保存失败，原背景保留"));}
                });}catch(RejectedExecutionException ignored){}
            }
            return;
        }
        if (request == 40) {
            if (result == RESULT_OK && data != null && data.getData() != null) {
                try {
                    JSONObject diagnostic = new JSONObject().put("appVersion", WidgetSupport.version(this)).put("widgetSupport",WidgetSupport.snapshot(this)).put("processExit",ProcessDiagnostics.snapshot(this))
                        .put("androidSdk", Build.VERSION.SDK_INT).put("androidVersion", Build.VERSION.RELEASE)
                        .put("manufacturer", Build.MANUFACTURER).put("deviceModel", Build.MODEL)
                        .put("overlayPermission", Settings.canDrawOverlays(this)).put("overlayActive", repository.overlayActive).put("appearance", repository.appearance()).put("edgeMode", repository.edgeMode()).put("dockSide", repository.dockSide())
                        .put("screenActive", ScreenService.active).put("screenReady", ScreenService.frameReady()).put("screenStatus", ScreenService.status).put("screenCapture", ScreenService.diagnostics())
                        .put("wallpaperPerformance",PetWallpaperService.performance()).put("overlayLifecycle",PetService.lifecycle(this)).put("phoneControl",PhoneControlService.diagnostics(this))
                        .put("aiConfigured", ai.settings.ready()).put("aiModel", ai.settings.model()).put("aiBusy", ai.busy())
                        .put("aiError", ai.snapshot().optString("error")).put("aiReplyNotice", ai.snapshot().optString("notice")).put("proactiveStatus", ai.proactiveStatus());
                    try (OutputStream output = getContentResolver().openOutputStream(data.getData())) {
                        if (output == null) throw new IOException("No output");
                        output.write(diagnostic.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    }
                    report("诊断报告已保存，不含密钥、截图或对话内容");
                } catch (Exception failure) { report("诊断报告保存失败，请重试"); }
            }
            return;
        }
        if (request == 30) {
            if (result == RESULT_OK && data != null) {
                try { startForegroundService(new Intent(this, ScreenService.class).putExtra("permission", data)); }
                catch (RuntimeException error) { report("画面共享启动失败，请重新授权"); }
            } else report("未开启画面共享，文字聊天仍可使用");
            push(); return;
        }
        if (request != 20 || result != RESULT_OK || data == null) return;
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) uris.add(data.getClipData().getItemAt(i).getUri());
        } else if (data.getData() != null) uris.add(data.getData());
        String action = pendingAction, pack = pendingPack; boolean sprite=pendingSprite;
        report("正在读取动作图片…");
        if(importer.isShutdown())return;
        try{importer.execute(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            try {
                if(uris.size()==1) {
                    FrameStore.Candidate candidate=frames.prepare(uris.get(0));
                    if(!candidate.gif&&(sprite || (long)candidate.guess[0]*candidate.guess[1]>1)) {
                        runOnUiThread(()->{if(isDestroyed()){candidate.discard();return;}
                            spriteDialog=SpriteImportDialog.show(this,frames,candidate,(columns,rows,count,first)->{
                                if(importer.isShutdown()){candidate.discard();return;}
                                try{importer.execute(()->{
                                    try{frames.commitCandidate(pack,action,candidate,columns,rows,count,first);importResult(Appearance.name(pack)+"已导入 "+count+" 帧");}
                                    catch(Exception e){importResult(e.getMessage());}
                                });}catch(RejectedExecutionException ignored){candidate.discard();}
                            });
                        }); return;
                    }
                    frames.commitCandidate(pack,action,candidate,1,1,1,0);
                    if(candidate.gif){importResult("GIF已导入 "+frames.frameCount(pack,action)+" 帧，保留原动画速度");return;}
                } else frames.importImages(pack,action,uris);
                importResult(Appearance.name(pack)+"已导入 "+uris.size()+" 帧动作图片");
            } catch(Exception e){importResult(e.getMessage()==null?"图片导入失败，原有素材未改变":e.getMessage());}
        });}catch(RejectedExecutionException ignored){}
    }
    private void importResult(String message) {runOnUiThread(()->{if(!isDestroyed()){push();report(message==null?"导入失败":message);}});}
    private void selectImages(String pack,String action,boolean sprite) {
        if(!repository.catalog().contains(pack,action))return;
        runOnUiThread(()->{pendingPack=pack;pendingAction=action;pendingSprite=sprite;
            Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE,!sprite).putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/gif","image/png","image/webp","image/jpeg"});
            try{startActivityForResult(picker,20);}catch(RuntimeException e){report("当前系统没有可用的图片选择器");}
        });
    }
    private final class Bridge {
        @JavascriptInterface public void calendarEnable(boolean enabled){runOnUiThread(()->{
            if(!enabled){calendarProbeTicket++;calendarTesting=false;calendarTestResult="已停用，测试结果已清除";CalendarSchedule.enable(MainActivity.this,false);push();report("已停用个人日历读取");return;}
            if(!CalendarSchedule.permitted(MainActivity.this)){requestPermissions(new String[]{Manifest.permission.READ_CALENDAR},74);return;}
            CalendarSchedule.enable(MainActivity.this,true);push();report("已启用只读手机日历");
        });}
        @JavascriptInterface public void calendarTest(){runOnUiThread(()->{
            if(calendarTesting)return;
            if(calendarReader.isShutdown())return;
            calendarTesting=true;calendarTestResult="正在从手机日历读取，不调用模型…";int ticket=++calendarProbeTicket;push();
            try{calendarReader.execute(()->{
                JSONObject data=CalendarSchedule.read(MainActivity.this,java.time.ZonedDateTime.now(),null);
                String status=data.optString("status");org.json.JSONArray rows=data.optJSONArray("events");
                String result=status.equals("ready")?"本机读取成功：今天起7天内"+(rows==null?0:rows.length())+"条日程"+(data.optBoolean("truncated")?"（仅前20条）":"")+"。普通手动聊天通过同一读取模块提供日程。":CalendarSchedule.answer(data);
                runOnUiThread(()->{if(isDestroyed()||ticket!=calendarProbeTicket)return;calendarTesting=false;calendarTestResult=CalendarSchedule.enabled(MainActivity.this)&&CalendarSchedule.permitted(MainActivity.this)?result:CalendarSchedule.answer(JsonData.object("status","disabled_or_revoked"));push();});
            });}catch(RejectedExecutionException ignored){calendarTesting=false;}
        });}
        @JavascriptInterface public String snapshot() { return MainActivity.this.snapshot().toString(); }
        @JavascriptInterface public String thumbnail(String pack, String action) { return repository.catalog().contains(pack,action) ? frames.thumbnail(pack, action) : ""; }
        @JavascriptInterface public void interact(String action) { runOnUiThread(() -> { ai.interacted(); repository.interact(action);if("touch".equals(action))ai.flavorInteraction(); push(); }); }
        @JavascriptInterface public void overlay(boolean show) {
            runOnUiThread(() -> { if (show) launchPet(); else {PetService.disable(MainActivity.this);stopService(new Intent(MainActivity.this, PetService.class));} push(); });
        }
        @JavascriptInterface public String newsGameConfigure(String payload){try{ai.configureGameNews(new JSONObject(payload));runOnUiThread(MainActivity.this::push);return "";}catch(Exception invalid){return "游戏设置保存失败："+(invalid.getMessage()==null?"数据无效":invalid.getMessage());}}
        @JavascriptInterface public String gameQuietConfigure(String payload){try{ai.configureGameQuiet(new JSONObject(payload));runOnUiThread(MainActivity.this::push);return "";}catch(Exception invalid){return invalid.getMessage()==null?"游戏免打扰保存失败":invalid.getMessage();}}
        @JavascriptInterface public String batteryConfigure(String payload){try{BatteryReminders.configure(MainActivity.this,new JSONObject(payload));PetService.batterySettingsChanged();runOnUiThread(MainActivity.this::push);return "";}catch(Exception invalid){return invalid.getMessage()==null?"充电提醒保存失败":invalid.getMessage();}}
        @JavascriptInterface public void backgroundSettings(String kind){runOnUiThread(()->{
            try{
                if(kind.equals("battery")){startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));return;}
                if(kind.equals("autostart")&&Build.MANUFACTURER.equalsIgnoreCase("Xiaomi")){try{startActivity(new Intent().setComponent(new android.content.ComponentName("com.miui.securitycenter","com.miui.permcenter.autostart.AutoStartManagementActivity")));return;}catch(RuntimeException unsupported){}}
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));
            }catch(RuntimeException unavailable){report("请到系统设置的应用管理，将桌宠软件设为允许自启动、后台运行不受限制");}
        });}
        @JavascriptInterface public String newsConfigure(boolean enabled,String source,int seconds){try{ai.configureNews(enabled,source,seconds);runOnUiThread(MainActivity.this::push);return "";}catch(IllegalArgumentException failure){return failure.getMessage();}}
        @JavascriptInterface public void announcementOption(String option,boolean value){runOnUiThread(()->{
            if(!HeadphoneAnnouncements.supported())return;
            if(!HeadphoneAnnouncements.configure(MainActivity.this,option,value))report("语音播报设置保存失败");
            push();
        });}
        @JavascriptInterface public void announcementBluetoothPermission(){runOnUiThread(()->{
            if(HeadphoneAnnouncements.supported()&&HeadphoneAnnouncements.headphonesOnly(MainActivity.this)
                &&checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},82);
        });}
        @JavascriptInterface public void floatingChatRead(boolean enabled){runOnUiThread(()->{
            if(!VoiceAssistant.configureFloatingAutomatic(MainActivity.this,enabled))report("悬浮聊天朗读设置保存失败");
            else if(!enabled)PetService.stopFloatingMessageSpeech();
            push();
        });}
        @JavascriptInterface public void floatingChatReadVoice(String selectedVoice){runOnUiThread(()->{
            if(!VoiceAssistant.configureFloatingReadVoice(MainActivity.this,selectedVoice)){
                report("聊天朗读音色保存失败");
            }else{
                PetService.stopFloatingMessageSpeech();
                if(voice!=null)voice.stopSpeech();
            }
            push();
        });}
        @JavascriptInterface public String saveDoubaoVoice(String speaker,String key,String version,String cloneId,int speed,int pitch,int volume){
            try{
                new DoubaoVoiceSettings(MainActivity.this).save(speaker,key,version,cloneId,speed,pitch,volume);
                runOnUiThread(MainActivity.this::push);
                return "";
            }catch(IllegalArgumentException invalid){return invalid.getMessage();}
            catch(Exception failure){return "豆包语音设置保存失败";}
        }
        @JavascriptInterface public String clearDoubaoVoice(){
            if(!new DoubaoVoiceSettings(MainActivity.this).clear())return "豆包语音密钥移除失败";
            runOnUiThread(()->{
                PetService.stopFloatingMessageSpeech();
                if(voice!=null)voice.stopSpeech();
                push();
            });
            return "";
        }
        @JavascriptInterface public void kokoroSmooth(boolean enabled){runOnUiThread(()->{
            if(!VoiceAssistant.configureKokoroSmooth(MainActivity.this,enabled))report("朗读设置保存失败");
            push();
        });}
        @JavascriptInterface public void downloadKokoroVoice(){runOnUiThread(()->{
            if(resumed==MainActivity.this)KokoroVoicePack.download(MainActivity.this,MainActivity::refreshVoicePack);
        });}
        @JavascriptInterface public void importKokoroVoice(){runOnUiThread(()->{
            if(resumed!=MainActivity.this||KokoroVoicePack.busy()||KokoroVoicePack.installed(MainActivity.this))return;
            try{
                Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,
                        new String[]{"application/zip","application/x-zip-compressed","application/octet-stream"});
                startActivityForResult(picker,KOKORO_IMPORT_REQUEST);
            }catch(RuntimeException unavailable){report("无法打开文件选择器");}
        });}
        @JavascriptInterface public void removeKokoroVoice(){runOnUiThread(()->{
            if(resumed!=MainActivity.this||KokoroVoicePack.busy()||!KokoroVoicePack.removable(MainActivity.this))return;
            if(KokoroVoicePack.VOICE.equals(VoiceAssistant.floatingReadVoice(MainActivity.this))){
                if(!VoiceAssistant.configureFloatingReadVoice(MainActivity.this,"system")){
                    report("无法切换到系统音色，请重试");
                    return;
                }
                PetService.stopFloatingMessageSpeech();
                if(voice!=null)voice.stopSpeech();
            }
            KokoroVoicePack.remove(MainActivity.this,MainActivity::refreshVoicePack);
        });}
        @JavascriptInterface public void floatingChatReadPreview(){runOnUiThread(()->{
            if(resumed==MainActivity.this&&voice!=null)voice.speak("你好，这是一条聊天朗读测试。");
        });}
        @JavascriptInterface public void headphonePreview(){runOnUiThread(()->previewHeadphones("这是一条语音播报测试。"));}
        @JavascriptInterface public void newsPreview(){runOnUiThread(()->{ai.previewNews((reply,error)->{if(error.isEmpty())previewHeadphones(reply);push();report(error.isEmpty()?(ai.settings.proactiveNotify()?"新闻已生成并推送到顶部横幅":"新闻已生成并试推横幅（自动推送请开启设置顶部开关）"):error);});push();});}
        @JavascriptInterface public void quickNote(String text){runOnUiThread(()->{
            if(text==null||text.trim().isEmpty()||text.trim().length()>4000){report("请输入1到4000字的笔记内容");return;}
            ai.completeLocalTask(new TaskCommand(text.trim(),0,"note",""),(reply,error)->{
                push();report(error.isEmpty()?reply:error);
                if(error.isEmpty()){PetService.timerNotice(reply);if(web!=null)web.evaluateJavascript("window.quickNoteSaved && window.quickNoteSaved("+JSONObject.quote(text)+")",null);}
            });
        });}
        @JavascriptInterface public void taskAdd(String text,String when,String kind,String tags){runOnUiThread(()->{
            try{long due=0;if(when!=null&&!when.isEmpty()){java.time.LocalDateTime date=java.time.LocalDateTime.parse(when);java.time.ZoneId zone=java.time.ZoneId.systemDefault();if(zone.getRules().getValidOffsets(date).size()!=1)throw new IllegalArgumentException("该时间处于夏令时切换，请重新选择");due=date.atZone(zone).toInstant().toEpochMilli();if(due<=System.currentTimeMillis())throw new IllegalArgumentException("请选择未来的提醒时间");}
                if(due>0&&android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},12);
                report(ReminderStore.add(MainActivity.this,new TaskCommand(text,due,kind,tags)));if(web!=null)web.evaluateJavascript("window.taskAdded && window.taskAdded()",null);push();
            }catch(java.time.DateTimeException failure){report("提醒时间格式无效");}catch(IllegalArgumentException failure){report(failure.getMessage());}
        });}
        @JavascriptInterface public void noteImport(){runOnUiThread(()->{try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"text/markdown","text/plain","text/x-markdown","application/octet-stream"}),44);}catch(RuntimeException failure){report("无法打开文件选择器");}});}
        @JavascriptInterface public void noteOpenLink(String url){runOnUiThread(()->{try{if(url==null||url.length()>2048)throw new IllegalArgumentException();Uri uri=Uri.parse(url);if(!("https".equals(uri.getScheme())||"http".equals(uri.getScheme()))||uri.getHost()==null)throw new IllegalArgumentException();startActivity(new Intent(Intent.ACTION_VIEW,uri).addCategory(Intent.CATEGORY_BROWSABLE));}catch(RuntimeException failure){report("无法打开此链接");}});}
        @JavascriptInterface public void noteExport(String title,String text){runOnUiThread(()->{
            if(text==null||text.length()>NoteProtocol.MAX_TEXT){report("导出内容过长");return;}
            String safeTitle=(title==null?"":title).replaceAll("[\\\\/:*?\"<>|]","_");
            pendingNoteExport=text;try{Intent file=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/markdown").putExtra(Intent.EXTRA_TITLE,safeTitle.substring(0,Math.min(safeTitle.length(),60))+".md");startActivityForResult(file,43);}catch(RuntimeException failure){pendingNoteExport="";report("无法打开文件保存页面");}
        });}
        @JavascriptInterface public String noteSave(String id,String text,String tags,String folder){
            try{JSONObject row=ReminderStore.saveNote(MainActivity.this,id,text,tags,folder);runOnUiThread(MainActivity.this::push);return JsonData.object("id",row.optString("id"),"updated",row.optLong("updated")).toString();}
            catch(IllegalArgumentException failure){return JsonData.object("error",failure.getMessage()).toString();}
        }
        @JavascriptInterface public String noteRestoreBeforeSync(){try{ReminderStore.restoreNotesBeforeSync(MainActivity.this);runOnUiThread(MainActivity.this::push);return "";}catch(Exception failure){return failure instanceof IllegalArgumentException?failure.getMessage():"恢复本机副本失败";}}
        @JavascriptInterface public String noteDraftRead(String id){return getSharedPreferences("note_drafts",0).getString(id,"");}
        @JavascriptInterface public boolean noteDraftWrite(String id,String raw){
            if(id==null||id.length()>80||raw==null||raw.length()>150000)return false;
            android.content.SharedPreferences.Editor editor=getSharedPreferences("note_drafts",0).edit();
            if(raw.isEmpty())editor.remove(id);else editor.putString(id,raw);return editor.commit();
        }
        @JavascriptInterface public void todoSave(String id,String text,String tags,String when,String mode){runOnUiThread(()->{
            try{long due=0;if(when!=null&&!when.trim().isEmpty()){java.time.LocalDateTime date=java.time.LocalDateTime.parse(when);java.time.ZoneId zone=java.time.ZoneId.systemDefault();if(zone.getRules().getValidOffsets(date).size()!=1)throw new IllegalArgumentException("该时间处于夏令时切换，请重新选择");due=date.atZone(zone).toInstant().toEpochMilli();}
                ReminderStore.saveTodo(MainActivity.this,id,text,tags,due,mode);
                if(due>0&&Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},12);
                if(web!=null)web.evaluateJavascript("window.todoSaved && window.todoSaved("+JSONObject.quote(text)+")",null);push();report(due>0?"待办已保存，到期将按所选方式通知；请确认通知权限已开启":"待办已保存");
            }catch(java.time.DateTimeException invalid){report("提醒时间格式无效，请重新选择");}catch(IllegalArgumentException invalid){report(invalid.getMessage());}
        });}
        @JavascriptInterface public void todoSnooze(String id){runOnUiThread(()->{try{ReminderStore.snoozeTodo(MainActivity.this,id);push();report("已延后10分钟提醒");}catch(IllegalArgumentException invalid){report(invalid.getMessage());}});}
        @JavascriptInterface public void taskUpdate(String id,String text,String tags){runOnUiThread(()->{try{ReminderStore.edit(MainActivity.this,id,text,tags);report("内容和标签已保存");if(web!=null)web.evaluateJavascript("window.taskAdded && window.taskAdded()",null);push();}catch(IllegalArgumentException failure){report(failure.getMessage());}});}
        @JavascriptInterface public void alarmAdd(String clock,String text){runOnUiThread(()->{
            try{java.time.ZoneId zone=java.time.ZoneId.systemDefault();java.time.LocalDateTime now=java.time.LocalDateTime.now(zone);java.time.LocalDateTime date=java.time.LocalDateTime.of(now.toLocalDate(),java.time.LocalTime.parse(clock));if(!date.isAfter(now))date=date.plusDays(1);if(zone.getRules().getValidOffsets(date).size()!=1)throw new IllegalArgumentException("该时间处于夏令时切换，请选择其他时间");
                report(ReminderStore.add(MainActivity.this,new TaskCommand(text==null||text.trim().isEmpty()?"闹钟":text,date.atZone(zone).toInstant().toEpochMilli(),"alarm","")));if(web!=null)web.evaluateJavascript("window.alarmAdded && window.alarmAdded()",null);push();
            }catch(java.time.DateTimeException failure){report("请选择有效的闹钟时间");}catch(IllegalArgumentException failure){report(failure.getMessage());}
        });}
        @JavascriptInterface public void taskChange(String id,String operation){runOnUiThread(()->{try{ReminderStore.change(MainActivity.this,id,operation);if(operation.equals("delete"))getSharedPreferences("note_drafts",0).edit().remove(id).commit();push();}catch(IllegalArgumentException failure){report(failure.getMessage());}});}
        @JavascriptInterface public void taskPermissions(){runOnUiThread(()->{
            if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},12);return;}
            try{if(android.os.Build.VERSION.SDK_INT>=31&&!ReminderStore.exact(MainActivity.this))startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())));else startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}
            catch(RuntimeException failure){report("请在系统设置中允许桌宠通知与闹钟提醒");}
        });}
        @JavascriptInterface public void timerStart(int seconds,boolean system){runOnUiThread(()->{
            try{report(SystemTimer.apply(MainActivity.this,TimerCommand.parse("计时"+seconds+"秒"),system));push();}
            catch(IllegalArgumentException failure){report(failure.getMessage());}
        });}
        @JavascriptInterface public void timerCancel(){runOnUiThread(()->{report(SystemTimer.apply(MainActivity.this,TimerCommand.parse("取消倒计时"),true));push();});}
        @JavascriptInterface public void timerSilence(){runOnUiThread(()->{PetTimer.silence(MainActivity.this);try{ReminderStore.silence(MainActivity.this);}catch(IllegalArgumentException failure){report(failure.getMessage());}push();});}
        @JavascriptInterface public void timerClock(){runOnUiThread(()->{String error=SystemTimer.open(MainActivity.this);if(!error.isEmpty())report(error);});}
        @JavascriptInterface public void focus(String command, int minutes) { runOnUiThread(() -> { repository.focus(command, minutes); push(); }); }
        @JavascriptInterface public void setting(String key, String value) {
            runOnUiThread(() -> { try { repository.setting(key, value); push(); } catch (RuntimeException error) { report(error instanceof IllegalArgumentException?error.getMessage():"设置保存失败，请重试"); } });
        }
        @JavascriptInterface public void selectImages(String pack,String action){MainActivity.this.selectImages(pack,action,false);}
        @JavascriptInterface public void selectSprite(String pack,String action){MainActivity.this.selectImages(pack,action,true);}
        @JavascriptInterface public void requestPreviewFrame(String pack,String action,int index,int ticket){
            if(previewLoader.isShutdown())return;
            try{previewLoader.execute(()->{
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                String image=repository.catalog().contains(pack,action)?frames.previewFrame(pack,action,index):"";
                String payload=JSONObject.quote(image);
                runOnUiThread(()->{if(web!=null&&!isDestroyed())web.evaluateJavascript("window.receivePreviewFrame && window.receivePreviewFrame("+ticket+","+payload+")",null);});
            });}catch(java.util.concurrent.RejectedExecutionException ignored){}
        }
        @JavascriptInterface public void requestThumbnail(String pack,String action,long revision,int ticket){
            if(previewLoader.isShutdown())return;
            try{previewLoader.execute(()->{
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                String image=revision==frames.revision()&&repository.catalog().contains(pack,action)?frames.thumbnail(pack,action):"";
                String payload=JSONObject.quote(image);
                runOnUiThread(()->{if(web!=null&&!isDestroyed())web.evaluateJavascript("window.receiveThumbnail && window.receiveThumbnail("+ticket+","+payload+")",null);});
            });}catch(java.util.concurrent.RejectedExecutionException ignored){}
        }
        @JavascriptInterface public String frameTimings(String pack,String action){JSONArray rows=new JSONArray();if(repository.catalog().contains(pack,action))for(int delay:frames.frameDurations(pack,action))rows.put(delay);return rows.toString();}
        @JavascriptInterface public String previewFrame(String pack,String action,int index){return repository.catalog().contains(pack,action)?frames.previewFrame(pack,action,index):"";}
        @JavascriptInterface public void framePresented(String pack,String action,long sequence,boolean authored){runOnUiThread(()->{repository.webFramesShown(pack,action,sequence,authored);push();});}
        @JavascriptInterface public void playAction(String pack,String action){runOnUiThread(()->{if(pack.equals(repository.appearance())&&repository.catalog().contains(pack,action)){ai.interacted();repository.playAction(action);PetService.actionEdited(pack,action);push();}});}
        @JavascriptInterface public void lookOutside(){runOnUiThread(()->OutsideCameraActivity.launch(MainActivity.this));}
        @JavascriptInterface public void gesture(String event,int duration){runOnUiThread(()->{
            ai.interacted();
            if("drag".equals(event))repository.cancelActionForDrag();else if("hold".equals(event))repository.cancelPointerAction();
            if("click4".equals(event)){OutsideCameraActivity.launch(MainActivity.this);push();return;}
            if("click1".equals(event)){repository.tapAction();ai.flavorInteraction();}
            else if(!repository.trigger(event,duration)) {
                if(("click2".equals(event)||"hold".equals(event))&&web!=null)web.evaluateJavascript("tab('chat')",null);
            }
            push();
        });}
        @JavascriptInterface public String actionChange(String payload){
            try{JSONObject command=new JSONObject(payload);repository.catalog().change(command);
                if("delete".equals(command.optString("operation"))){frames.reset(command.getString("pack"),command.getString("id"));if(command.getString("pack").equals(repository.appearance())&&command.getString("id").equals(repository.action()))repository.stopAction();}
                repository.clearPassive();PetWallpaperService.changed();PetService.actionEdited(command.optString("pack"),command.optString("id"));runOnUiThread(MainActivity.this::push);return "";
            }catch(Exception e){return e.getMessage()==null?"动作保存失败":e.getMessage();}
        }
        @JavascriptInterface public void resetImages(String pack, String action) {
            runOnUiThread(() -> { frames.reset(pack, action); push(); report("该动作已恢复样本"); });
        }
        @JavascriptInterface public String searchConfigure(String payload){try{ai.configureSearch(new JSONObject(payload));runOnUiThread(MainActivity.this::push);return "";}catch(Exception failure){return failure.getMessage()==null?"搜索设置保存失败":failure.getMessage();}}
        @JavascriptInterface public String searchClearKey(){try{ai.clearSearchKey();runOnUiThread(MainActivity.this::push);return "";}catch(Exception failure){return "请先结束当前请求再移除搜索Key";}}
        @JavascriptInterface public String personaSnapshot(){
            JSONObject value=ai.personaSnapshot();try{value.put("permissions",PersonaObservations.permissions(MainActivity.this));}catch(org.json.JSONException ignored){}
            return value.toString();
        }
        @JavascriptInterface public void personaUsagePermission(){
            runOnUiThread(()->{
                try{startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));}
                catch(RuntimeException unavailable){try{startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));}catch(RuntimeException blocked){report("请在系统设置中打开使用情况访问权限");}}
            });
        }
        @JavascriptInterface public String personaCommand(String value){
            try{ai.personaCommand(new JSONObject(value));runOnUiThread(MainActivity.this::push);return "";}
            catch(Exception error){return error.getMessage()==null?"人设操作未完成":error.getMessage();}
        }
        @JavascriptInterface public String aiPersonaSave(String persona){
            try{
                if(ai.busy())return "桌宠正在回复，请等回复完成再修改人设";
                ai.settings.savePersona(persona);
                ai.settingsSaved();
                runOnUiThread(MainActivity.this::push);
                return "";
            }catch(IllegalArgumentException error){return error.getMessage();}
            catch(Exception error){return "人设保存失败，请稍后重试";}
        }
        @JavascriptInterface public String apiSchemeChange(String payload){
            try{String result=ai.apiSchemeChange(new JSONObject(payload));runOnUiThread(MainActivity.this::push);return result;}
            catch(Exception failure){return "接口方案操作失败，请重试";}
        }
        @JavascriptInterface public String aiConfigure(String payload) { synchronized(ai){
            try {
                if (ai.busy()) return "桌宠正在回复，请等回复完成再修改配置";
                JSONObject config = new JSONObject(payload);
                int interval = IntervalValue.configSeconds(config, "intervalSeconds", "interval", ai.settings.intervalSeconds());
                int casualInterval = IntervalValue.configSeconds(config, "casualIntervalSeconds", "casualInterval", ai.settings.casualIntervalSeconds());
                ai.settings.save(config.getString("endpoint"), config.getString("model"), ai.settings.persona(),
                    config.optString("key"), config.optBoolean("proactive"), interval, config.optBoolean("casual", ai.settings.casual()), casualInterval, config.optBoolean("imageSupport",AiProtocol.vision(config.getString("model"))));
                boolean wantNotify = config.optBoolean("proactiveNotify", ai.settings.proactiveNotify());
                ai.settings.saveProactiveNotify(wantNotify);
                if (wantNotify && Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 12));
                }
                ai.settingsSaved();
                runOnUiThread(()->{resetCapabilityTests();push();});
                return "";
            } catch (IllegalArgumentException invalid) { return invalid.getMessage(); }
            catch (Exception error) { return "设置保存失败，请确认输入或重新保存密钥"; }
        } }
        @JavascriptInterface public void cloudConfigure(String clientId){runOnUiThread(()->{if(cloud!=null)cloud.configure(clientId);});}
        @JavascriptInterface public void cloudLogin(){runOnUiThread(()->{if(cloud!=null)cloud.login();});}
        @JavascriptInterface public void cloudLogout(){runOnUiThread(()->{if(cloud!=null)cloud.logout();});}
        @JavascriptInterface public void cloudCancel(){runOnUiThread(()->{if(cloud!=null)cloud.cancel();});}
        @JavascriptInterface public String wallpaperLayout(String raw){
            try{JSONObject value=new JSONObject(raw);repository.wallpaperLayout(value.getInt("x"),value.getInt("y"),value.getInt("size"));runOnUiThread(MainActivity.this::push);return "";}
            catch(Exception failure){return "布局保存失败，请重试";}
        }
        @JavascriptInterface public String wallpaperTest(String pack,String action){return PetWallpaperService.testAction(pack,action);}
        @JavascriptInterface public void stopWallpaperTest(){PetWallpaperService.stopTest();}
        @JavascriptInterface public void scenePreview(String pack,String action,int ticket){
            android.util.DisplayMetrics dm=new android.util.DisplayMetrics();getWindowManager().getDefaultDisplay().getRealMetrics(dm);
            if(!previewLoader.isShutdown())try{previewLoader.execute(()->{
                JSONObject value;
                try{if(!pack.equals(repository.appearance()))throw new IllegalArgumentException("形象已切换，请重新打开预览");value=WallpaperPreview.create(MainActivity.this,frames,repository,dm.widthPixels,dm.heightPixels,action);}
                catch(Exception|OutOfMemoryError failure){value=JsonData.object("error",failure.getMessage()==null?"预览读取失败":failure.getMessage());}
                String json=value.toString();runOnUiThread(()->{if(web!=null&&!isDestroyed())web.evaluateJavascript("window.receiveWallpaperPreview&&window.receiveWallpaperPreview("+ticket+","+json+")",null);});
            });}catch(RejectedExecutionException ignored){}
        }
        @JavascriptInterface public void sceneFrame(String pack,String action,int index,long revision,int ticket){
            if(!previewLoader.isShutdown())try{previewLoader.execute(()->{
                String image=revision==frames.revision()&&repository.catalog().contains(pack,action)?frames.previewFrame(pack,action,index):"";
                if(revision!=frames.revision())image="";
                String json=JSONObject.quote(image);runOnUiThread(()->{if(web!=null&&!isDestroyed())web.evaluateJavascript("window.receiveSceneFrame&&window.receiveSceneFrame("+ticket+","+json+")",null);});
            });}catch(RejectedExecutionException ignored){}
        }
        @JavascriptInterface public void wallpaperPreview(int ticket){
            android.util.DisplayMetrics display=new android.util.DisplayMetrics();getWindowManager().getDefaultDisplay().getRealMetrics(display);
            if(!importer.isShutdown())try{importer.execute(()->{
                JSONObject value;
                try{value=WallpaperPreview.create(MainActivity.this,frames,repository,display.widthPixels,display.heightPixels);}
                catch(Exception|OutOfMemoryError failure){value=JsonData.object("error","预览读取失败，请重试或使用系统预览");}
                String json=value.toString();runOnUiThread(()->{if(web!=null)web.evaluateJavascript("window.receiveWallpaperPreview&&window.receiveWallpaperPreview("+ticket+","+json+")",null);});
            });}catch(RejectedExecutionException ignored){}
        }
        @JavascriptInterface public void openWallpaperPicker(){runOnUiThread(()->{
            try{startActivity(new Intent(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,new ComponentName(MainActivity.this,PetWallpaperService.class)));}
            catch(RuntimeException unavailable){report("请在系统壁纸设置选择桌宠软件的互动动态壁纸");}
        });}
        @JavascriptInterface public void pickWallpaperBg(){runOnUiThread(()->{
            try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),51);}
            catch(RuntimeException unavailable){report("系统图片选择器暂不可用");}
        });}
        @JavascriptInterface public void clearWallpaperBg(){runOnUiThread(()->{
            File file=PetWallpaperService.backgroundFile(MainActivity.this);
            if(file.exists()&&!file.delete()){report("背景未能清除，请重试");return;}
            PetWallpaperService.changed();report("已恢复默认背景");push();
        });}
        @JavascriptInterface public void cloudAction(String action,String file){runOnUiThread(()->{if(cloud!=null)cloud.action(action,file);});}
        @JavascriptInterface public void cloudRestore(String previewId,boolean settings){runOnUiThread(()->{if(cloud!=null)cloud.restore(previewId,settings);});}
        @JavascriptInterface public String watchAiConfigure(String payload){ synchronized(ai){
            try{
                if(ai.busy())return "桌宠正在回复，请等回复完成再修改配置";
                JSONObject config=new JSONObject(payload);
                ai.watchSettings.save(config.getString("endpoint"),config.getString("model"),ai.settings.persona(),config.optString("key"),false,
                    ai.settings.intervalSeconds(),ai.settings.casual(),ai.settings.casualIntervalSeconds(),config.optBoolean("imageSupport"),config.optString("thinking","default"));
                if(ai.togetherActive()&&(!ai.watchSettings.ready()||!ai.watchSettings.vision()))ai.stopTogether();
                ai.settingsSaved();runOnUiThread(()->{resetCapabilityTests();push();});return "";
            }catch(IllegalArgumentException invalid){return invalid.getMessage();}catch(Exception failure){return "一起看接口保存失败，请检查输入或重新保存密钥";}
        } }
        @JavascriptInterface public void watchAiClearKey(){runOnUiThread(()->{ai.stopTogether();ai.watchSettings.clearKey();push();report("一起看密钥已移除，日常沟通配置保留");});}
        @JavascriptInterface public void phoneControlSettings(){runOnUiThread(()->{try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}catch(RuntimeException failure){report("请在系统设置搜索无障碍，开启桌宠软件的手机操作服务");}});}
        @JavascriptInterface public void phoneOperation(String command){runOnUiThread(()->requestPhoneOperation(command));}
        @JavascriptInterface public void phoneOperationCancel(){runOnUiThread(()->{if(operationDialog!=null)operationDialog.dismiss();PhoneControlService.cancel();push();report("已取消待执行操作");});}
        @JavascriptInterface public void departureCheck(){runOnUiThread(()->{
            if(!DepartureService.prefs(MainActivity.this).getBoolean("enabled",false)){departureStatus="请先开启出门提醒并保存，再检查位置";push();return;}
            if(DepartureService.snapshot(MainActivity.this).optBoolean("adding")){departureStatus="正在新增地点，请完成或取消后再检查";push();return;}
            if(!repository.overlayActive||!DepartureService.permitted(MainActivity.this)){departureStatus="检查位置需要开启悬浮桌宠并允许精确定位，请保存并应用设置";push();return;}
            try{startForegroundService(new Intent(MainActivity.this,DepartureService.class).setAction("check"));departureStatus="已请求检查当前位置，结果会在定位状态中更新";}catch(RuntimeException denied){departureStatus="未能启动检查，请保持软件在前台并检查位置服务";}push();
        });}
        @JavascriptInterface public void departureAddPlace(String name,int meters){runOnUiThread(()->configureDeparture("home",meters,name));}
        @JavascriptInterface public void departurePlaceChange(String payload){runOnUiThread(()->{
            try{JSONObject value=new JSONObject(payload);String action=value.optString("action"),id=value.optString("id");DepartureService.clearResult();
                if(action.equals("map")){JSONObject row=PlaceStore.load(MainActivity.this).find(id);String lat=Double.toString(row.getDouble("latitude")),lon=Double.toString(row.getDouble("longitude"));startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.openstreetmap.org/?mlat="+lat+"&mlon="+lon+"#map=17/"+lat+"/"+lon)).addCategory(Intent.CATEGORY_BROWSABLE));return;}
                DepartureService.clearResult();
                if(action.equals("cancel")){pendingDeparture="";DepartureService.cancelAdding(MainActivity.this);departureStatus="已取消新增地点";}
                else if(action.equals("rename")){PlaceStore.rename(MainActivity.this,id,value.optString("name"));DepartureService.placesChanged(MainActivity.this);departureStatus="地点名称已保存";}
                else if(action.equals("delete")){int remaining=PlaceStore.delete(MainActivity.this,id);DepartureService.placesChanged(MainActivity.this);departureStatus=remaining>0?"已删除所选地点，仍保留"+remaining+"个地点":"已删除最后一个地点，出门提醒已关闭";}
                else throw new IllegalArgumentException("未知地点操作");
            }catch(Exception failure){departureStatus=failure instanceof IllegalArgumentException?failure.getMessage():"地点操作失败，原有地点保留；地图需浏览器和网络支持";}push();
        });}
        @JavascriptInterface public void departureConfigure(String action,int meters){runOnUiThread(()->configureDeparture(action,meters));}
        @JavascriptInterface public void continuityConfigure(boolean enabled){runOnUiThread(()->{ai.configureContinuity(enabled);push();});}
        @JavascriptInterface public void noteScreenshot(String id){
            if(wakePreparation.isShutdown())return;
            try{wakePreparation.execute(()->{java.io.File file=QuickClips.image(MainActivity.this,id);android.graphics.Bitmap loaded=null;
            try{if(file!=null){android.graphics.BitmapFactory.Options bounds=new android.graphics.BitmapFactory.Options();bounds.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeFile(file.getAbsolutePath(),bounds);if(bounds.outWidth>0&&bounds.outHeight>0&&bounds.outWidth<=4096&&bounds.outHeight<=4096){android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();opts.inSampleSize=Math.max(1,Math.max(bounds.outWidth,bounds.outHeight)/1600);loaded=android.graphics.BitmapFactory.decodeFile(file.getAbsolutePath(),opts);}}}catch(RuntimeException|OutOfMemoryError failure){}final android.graphics.Bitmap bitmap=loaded;runOnUiThread(()->{
                if(isFinishing()||isDestroyed()){if(bitmap!=null)bitmap.recycle();return;}if(bitmap==null){report("本机没有这篇笔记的截图；云端只同步文字");return;}
                android.widget.ImageView image=new android.widget.ImageView(MainActivity.this);image.setImageBitmap(bitmap);image.setAdjustViewBounds(true);image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(MainActivity.this).setTitle("保存时的原始截图 · 仅本机").setView(image).setPositiveButton("关闭",null).create();if(clipDialog!=null)clipDialog.dismiss();clipDialog=dialog;dialog.setOnDismissListener(d->{if(clipDialog==dialog)clipDialog=null;image.setImageDrawable(null);bitmap.recycle();});dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setLayout((int)(getResources().getDisplayMetrics().widthPixels*.94),(int)(getResources().getDisplayMetrics().heightPixels*.85));
            });});}catch(RejectedExecutionException ignored){}
        }
        @JavascriptInterface public void wakeGreetingTest(){runOnUiThread(()->testWakeGreeting());}
        @JavascriptInterface public void wakeSpeechSettings(){runOnUiThread(()->{closeGreetingPreview();try{startActivity(new Intent("com.android.settings.TTS_SETTINGS"));}catch(RuntimeException unavailable){report("未找到系统语音设置，请在手机设置搜索‘文字转语音’或‘TTS’");}push();});}
        @JavascriptInterface public void wakeConfigure(String payload){runOnUiThread(()->{try{JSONObject value=new JSONObject(payload);String input=WakeAudioPolicy.input(value.optString("input",getSharedPreferences("voice",0).getString("wakeInput","auto")));String sensitivity=WakeSensitivity.of(value.optString("sensitivity",getSharedPreferences("voice",0).getString("wakeSensitivity","balanced"))).name;getSharedPreferences("voice",0).edit().putString("wakeInput",input).putString("wakeSensitivity",sensitivity).putBoolean("wakeGreeting",value.optBoolean("greeting",getSharedPreferences("voice",0).getBoolean("wakeGreeting",true))).apply();configureWake(value.optBoolean("enabled"),value.optString("word",WakeWords.DEFAULT));}catch(Exception invalid){wakeConfigureStatus="唤醒设置无效，请重试";push();}});}
        @JavascriptInterface public void aiFlavorConfigure(boolean enabled){runOnUiThread(()->{ai.configureFlavor(enabled);push();});}
        @JavascriptInterface public void aiFlavorRefresh(){runOnUiThread(()->{String msg=ai.refreshFlavors();push();report(msg);});}
        @JavascriptInterface public void assistantRoleOpenDefaults(){runOnUiThread(()->{closeGreetingPreview();try{startActivityForResult(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),85);}catch(RuntimeException unavailable){report("无法打开默认应用设置，请在手机设置搜索默认应用，再选择助理应用");}});}
        @JavascriptInterface public void assistantRoleRefresh(){runOnUiThread(()->{assistantRoleStatus=SystemAssistant.snapshot(MainActivity.this);push();});}
        @JavascriptInterface public void assistantRoleConfigure(){runOnUiThread(()->{
            closeGreetingPreview();
            try{startActivityForResult(SystemAssistant.request(MainActivity.this),85);}
            catch(RuntimeException unavailable){try{startActivityForResult(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),85);report("请在系统默认应用中寻找助理或数字助理，选择桌宠软件");}catch(RuntimeException blocked){report("无法打开默认助理设置，请在手机设置搜索默认应用或助理应用");}}
        });}
        @JavascriptInterface public void chatShortcut(String action){runOnUiThread(()->{
            if("test".equals(action)){try{startActivity(ChatShortcutActivity.launchIntent(MainActivity.this));}catch(RuntimeException blocked){report("系统未允许打开聊天快捷入口");}return;}
            if(!"pin".equals(action))return;
            try{android.content.pm.ShortcutManager shortcuts=getSystemService(android.content.pm.ShortcutManager.class);if(shortcuts==null||!shortcuts.isRequestPinShortcutSupported()){report("当前桌面不支持应用请求添加快捷方式，可尝试长按应用图标");return;}
                android.content.pm.ShortcutInfo shortcut=new android.content.pm.ShortcutInfo.Builder(MainActivity.this,"open_floating_chat").setShortLabel("悬浮聊天").setLongLabel("打开悬浮聊天").setIcon(android.graphics.drawable.Icon.createWithResource(MainActivity.this,R.mipmap.ic_launcher)).setIntent(ChatShortcutActivity.launchIntent(MainActivity.this)).build();
                boolean accepted=shortcuts.requestPinShortcut(shortcut,null);report(accepted?"已请求添加，请在系统提示中确认；不会自动绑定双指手势":"系统未接受添加请求，可尝试长按应用图标");
            }catch(RuntimeException unavailable){report("添加快捷方式失败，请检查桌面权限或长按应用图标");}
        });}
        @JavascriptInterface public void voiceHoldConfigure(boolean enabled){runOnUiThread(()->{getSharedPreferences("voice",MODE_PRIVATE).edit().putBoolean("floatingHold",enabled).apply();push();});}
        @JavascriptInterface public void widgetPin(){runOnUiThread(()->{try{WidgetSupport.invalidate();JSONObject status=WidgetSupport.snapshot(MainActivity.this);if(!status.optBoolean("registered")||!status.optBoolean("pinSupported")){report(status.optString("status"));push();return;}boolean requested=PetWidgetProvider.pin(MainActivity.this);report(requested?"已向系统桌面发送添加请求；如未弹窗，请查看小部件检测信息":"系统桌面未接受添加请求，请查看小部件检测信息");push();}catch(RuntimeException failure){report("系统桌面没有接受添加请求，请点重新检测小部件");}});}
        @JavascriptInterface public void widgetCheck(){runOnUiThread(()->{try{WidgetSupport.recheck(MainActivity.this);push();report("已重新启用小部件组件，正在等待系统刷新列表");new Handler(Looper.getMainLooper()).postDelayed(()->{if(!isDestroyed()){WidgetSupport.invalidate();push();}},1500);}catch(RuntimeException failure){report("无法重新检测，请查看手机系统的小部件设置");}});}
        @JavascriptInterface public void voiceStart(){runOnUiThread(MainActivity.this::startVoice);}
        @JavascriptInterface public void voiceCancel(){runOnUiThread(()->{if(voice!=null)voice.cancel();push();});}
        @JavascriptInterface public void voiceStop(){runOnUiThread(()->{if(voice!=null)voice.stop();push();});}
        @JavascriptInterface public void voiceConfigure(boolean automatic){runOnUiThread(()->{if(voice!=null)voice.configure(automatic);push();});}
        @JavascriptInterface public void voiceRead(){runOnUiThread(()->{String reply=ai.latestReply();if(reply.isEmpty())report("还没有可以朗读的回复");else if(voice!=null)voice.speak(reply);});}
        @JavascriptInterface public void voiceSettings(){runOnUiThread(()->{try{startActivity(new Intent("com.android.settings.TTS_SETTINGS"));}catch(RuntimeException failure){report("请在系统设置搜索文字转语音，安装或启用中文语音包");}});}
        @JavascriptInterface public void togetherWatch(boolean enabled){runOnUiThread(()->{
            if(!enabled){ai.stopTogether();push();return;}
            try{startActivity(new Intent(MainActivity.this,TogetherWatchActivity.class));}catch(RuntimeException failure){report("一起看入口未能打开");}
        });}
        @JavascriptInterface public void purchaseConfigure(boolean enabled){runOnUiThread(()->{ai.configurePurchases(enabled);push();});}
        @JavascriptInterface public String notificationConfigure(String payload){try{NotificationForwarder.configure(MainActivity.this,new JSONObject(payload));runOnUiThread(MainActivity.this::push);return "";}catch(Exception invalid){return invalid.getMessage()==null?"通知设置保存失败":invalid.getMessage();}}
        @JavascriptInterface public void mailReminderOpen(){runOnUiThread(()->startActivity(new Intent(MainActivity.this,MailReminderActivity.class)));}
        @JavascriptInterface public void triggerChibiMotion(String motionId){ PetService.triggerChibiMotion(motionId); }
        @JavascriptInterface public void setProactiveNotify(boolean enabled){
            ai.settings.saveProactiveNotify(enabled);
            if (enabled) {
                ai.ensureProactiveChannel();
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 12));
                }
            }
            runOnUiThread(MainActivity.this::push);
        }
        @JavascriptInterface public void setProactiveNotifyCategory(String category, boolean enabled){
            ai.settings.saveProactiveNotifyCategory(category, enabled);
            runOnUiThread(MainActivity.this::push);
        }
        @JavascriptInterface public void testProactiveNotify(){
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 12);
                    report("请先允许通知权限后再测试横幅");
                    return;
                }
                boolean ok = ai.postProactiveNotification("新闻简讯测试", "这是一条顶部横幅测试；若只在通知栏未弹出横幅，请点「系统悬浮通知设置」开启悬浮通知。", true);
                report(ok ? (ai.settings.proactiveNotify() ? "已发送测试通知，请看屏幕顶部" : "测试横幅已发送（提示：请打开上方总开关，自动新闻/消息才会推送）") : "发送失败：请检查系统是否关闭了本应用通知权限");
            });
        }
        @JavascriptInterface public void openProactiveNotifyChannel(){
            runOnUiThread(() -> {
                ai.ensureProactiveChannel();
                try {
                    Intent i = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
                        .putExtra(Settings.EXTRA_CHANNEL_ID, AiController.PROACTIVE_CHANNEL_ID);
                    startActivity(i);
                } catch (RuntimeException fallback) {
                    try {
                        startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
                    } catch (RuntimeException ignored) {
                        report("请在手机系统设置 → 应用通知中开启「桌宠主动消息（顶部横幅）」的悬浮通知");
                    }
                }
            });
        }
        @JavascriptInterface public void notificationAccess(){runOnUiThread(()->{try{startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}catch(RuntimeException unavailable){report("请在系统设置搜索通知使用权，允许桌宠软件");}});}
        @JavascriptInterface public String outsideConfigure(int seconds){try{ai.configureOutside(seconds);runOnUiThread(MainActivity.this::push);return "";}catch(IllegalArgumentException failure){return failure.getMessage();}}
        @JavascriptInterface public String autoWatchCopyDiagnostics(){try{android.content.ClipboardManager clipboard=getSystemService(android.content.ClipboardManager.class);clipboard.setPrimaryClip(android.content.ClipData.newPlainText("自动一起看诊断",ai.autoWatchDiagnosticText()));return "";}catch(RuntimeException failure){return "复制失败，请直接查看诊断文字";}}
        @JavascriptInterface public String autoWatchConfigure(String payload){try{ai.configureAutoWatch(new JSONObject(payload));runOnUiThread(MainActivity.this::push);return "";}catch(Exception invalid){return invalid.getMessage()==null?"自动一起看设置保存失败":invalid.getMessage();}}
        @JavascriptInterface public String watchCaptureSave(String mode,int seconds){try{ai.configureWatchCapture(mode,seconds);runOnUiThread(MainActivity.this::push);return "";}catch(IllegalArgumentException failure){return failure.getMessage();}}
        @JavascriptInterface public String watchCaptureConfigure(String mode){try{ai.configureWatchCapture(mode);runOnUiThread(MainActivity.this::push);return "";}catch(IllegalArgumentException failure){return failure.getMessage();}}
        @JavascriptInterface public String watchConfigure(int seconds){try{ai.configureWatch(seconds);runOnUiThread(MainActivity.this::push);return "";}catch(IllegalArgumentException failure){return failure.getMessage();}}
        @JavascriptInterface public void phoneSuggestion(String id){runOnUiThread(()->ai.acceptPhoneSuggestion(MainActivity.this,id,(reply,error)->{if(!isDestroyed()){push();if(!error.isEmpty())report(error);}}));}
        private VoiceAssistant visibleChatSpeaker(){
            return voice!=null&&resumed==MainActivity.this
                &&getWindow().getDecorView().getWindowVisibility()==android.view.View.VISIBLE
                &&VoiceAssistant.unlockedInteractive(MainActivity.this)?voice:null;
        }
        @JavascriptInterface public void aiSend(String prompt, boolean useScreen) {
            runOnUiThread(() -> sendChat(prompt,useScreen,true));
        }
        private void sendChat(String prompt,boolean useScreen,boolean askLocationPermission){
                if(askLocationPermission&&resumed==MainActivity.this&&!ChatLocation.permitted(MainActivity.this)
                    &&(ChatLocationQuery.where(prompt)||ChatLocationQuery.nearby(prompt))){
                    pendingChatLocation=prompt;
                    pendingChatLocationScreen=useScreen;
                    requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION},77);
                    return;
                }
                if(voice!=null){
                    voice.stop();
                    if(prompt!=null&&!prompt.trim().isEmpty()&&!ai.busy())voice.prepareAutomaticReply();
                }
                if(TaskCommand.matches(prompt))try{TaskCommand local=TaskCommand.parse(prompt,System.currentTimeMillis(),java.time.ZoneId.systemDefault());if(local.due>0&&Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},12);}catch(IllegalArgumentException ignored){}
                ChatReplySpeech speech=new ChatReplySpeech(()->{
                    VoiceAssistant speaker=visibleChatSpeaker();
                    return speaker!=null&&speaker.automaticReplyEnabled()?speaker:null;
                });
                ai.send(MainActivity.this, prompt, useScreen, speech.listener((reply, error) -> {
                    boolean streamed=speech.finish(reply,error);
                    if (!isDestroyed()) {
                        push();
                        if (web != null) try { web.evaluateJavascript("window.aiResult && window.aiResult(" + new JSONObject().put("prompt", prompt).put("reply", reply).put("error", error) + ")", null); }
                        catch (Exception ignored) { }
                        if (!error.isEmpty()) report(error);
                        else if(!streamed&&!reply.isEmpty()){
                            VoiceAssistant speaker=visibleChatSpeaker();
                            if(speaker!=null)speaker.speakReply(reply);
                        }
                    }
                }));
                push();
        }
        @JavascriptInterface public void chatTyping(boolean active){ai.inputActive("main",active&&resumed==MainActivity.this);}
        @JavascriptInterface public void aiCancel(){runOnUiThread(()->{ai.cancel();push();});}
        @JavascriptInterface public void aiStreaming(boolean enabled){ai.streaming(enabled);runOnUiThread(MainActivity.this::push);}
        @JavascriptInterface public void capabilityTest(String kind){runOnUiThread(()->MainActivity.this.capabilityTest(kind));}
        @JavascriptInterface public void capabilityCancel(){runOnUiThread(()->{capabilityTicket++;capabilityClient.cancel();capabilityTesting=false;synchronized(capabilityTests){capabilityTests.remove("daily");capabilityTests.remove("watch");capabilityTests.remove("device");capabilityTests.remove("screen");}push();report("检测已取消");});}
        @JavascriptInterface public void olderChatHistory(String before,long version,int request){runOnUiThread(()->{
            ai.olderChat(before,version,(page,error)->{
                if(web!=null)web.evaluateJavascript("window.chatOlderResult && window.chatOlderResult("+request+","+version+","+(page==null?"null":page.toString())+","+JSONObject.quote(error)+")",null);
            });
        });}
        @JavascriptInterface public void aiClearMessages(String category){runOnUiThread(()->{try{ai.clearMessages(category);push();report("当前分类记录已清空");}catch(IllegalArgumentException failure){report(failure.getMessage());}});}
        @JavascriptInterface public void aiClearHistory() { runOnUiThread(() -> { ai.clearHistory(); push(); report("对话记录已清空"); }); }
        @JavascriptInterface public String bubbleConfigure(int seconds) {
            try { ai.settings.saveBubble(seconds); runOnUiThread(MainActivity.this::push); return ""; }
            catch (IllegalArgumentException invalid) { return invalid.getMessage(); }
        }
        @JavascriptInterface public void memoryReview(){runOnUiThread(()->{ai.requestMemoryReview();push();});}
        @JavascriptInterface public String memoryDocumentSave(String text,String revision){
            try{
                ai.editMemoryDocument(text,revision);runOnUiThread(MainActivity.this::push);
                return "";
            }catch(IllegalArgumentException invalid){return invalid.getMessage();}
            catch(Exception unavailable){return "记忆文档保存失败，请重试";}
        }
        @JavascriptInterface public String memoryChange(String payload) {
            try {
                if (payload == null || payload.length() > 4000) return "记忆内容过长";
                ai.editMemory(new JSONObject(payload));
                runOnUiThread(MainActivity.this::push);
                return "";
            } catch (IllegalArgumentException invalid) { return invalid.getMessage(); }
            catch (Exception invalid) { return "记忆保存失败，请重试"; }
        }
        @JavascriptInterface public void aiClearKey() { runOnUiThread(() -> { ai.cancel(); ai.settings.clearKey(); push(); report("日常沟通密钥已移除，普通主动对话已关闭；一起看密钥保留"); }); }
        @JavascriptInterface public void screenShare(boolean show) {
            runOnUiThread(() -> { if (show) shareScreen(); else { ai.cancel(); stopService(new Intent(MainActivity.this, ScreenService.class)); } push(); });
        }
        @JavascriptInterface public String storyFullManuscript(){try{return ai.storyFullManuscript().toString();}catch(RuntimeException failed){return JsonData.object("error","角色故事全稿暂不可读，原记录保留").toString();}}
        @JavascriptInterface public String storySnapshot(long before){try{return ai.storySnapshot(before).toString();}catch(RuntimeException failed){return JsonData.object("error","角色故事暂不可读，原记录保留").toString();}}
        @JavascriptInterface public String storyCommand(String value){try{ai.storyCommand(new JSONObject(value));return "";}catch(Exception failed){return failed.getMessage()==null?"故事操作失败，原记录保留":failed.getMessage();}}
        @JavascriptInterface public void storyImport(){runOnUiThread(()->{try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"text/markdown","text/plain","application/json"}),54);}catch(RuntimeException unavailable){report("文件选择页面不可用");}});}
        @JavascriptInterface public void storyExport(){runOnUiThread(()->{try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/markdown").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"角色故事-"+java.time.LocalDate.now()+".md"),49);}catch(RuntimeException unavailable){report("文件保存页面不可用");}});}
        @JavascriptInterface public String fullBackupStatus(){return FullBackup.status(MainActivity.this).toString();}
        @JavascriptInterface public void fullBackupOpen(String mode){if(!mode.equals("export")&&!mode.equals("import"))return;runOnUiThread(()->{if(cloud!=null&&cloud.snapshot().optBoolean("busy")){report("正在同步，请完成后再进行完整备份或导入");return;}startActivity(new Intent(MainActivity.this,FullBackupActivity.class).putExtra("mode",mode));});}
        @JavascriptInterface public void memoryAutomationExport(){
            runOnUiThread(()->{
                try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json").putExtra(Intent.EXTRA_TITLE,"memory-automation.json"),47);}
                catch(RuntimeException error){report("无法打开文件保存页面");}
            });
        }
        @JavascriptInterface public String memoryAutomationSnapshot(){return ai.automationSnapshot().toString();}
        @JavascriptInterface public String memoryAutomationCommand(String payload){
            try{ai.configureAutomation(new JSONObject(payload));runOnUiThread(MainActivity.this::push);return "";}
            catch(Exception invalid){return invalid.getMessage()==null?"设置保存失败":invalid.getMessage();}
        }
        @JavascriptInterface public void exportDiagnostics() {
            runOnUiThread(() -> {
                Intent picker = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json").putExtra(Intent.EXTRA_TITLE, "requiem-diagnostics.json");
                try { startActivityForResult(picker, 40); }
                catch (RuntimeException unavailable) { report("当前系统无法创建诊断文件"); }
            });
        }
    }
}

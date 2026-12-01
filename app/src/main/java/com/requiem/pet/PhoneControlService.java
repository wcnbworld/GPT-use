package com.requiem.pet;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;

/** User-requested single actions only. No autonomous jobs or retained screen text. */
public final class PhoneControlService extends AccessibilityService {
    private static volatile PhoneControlService current;
    private static volatile String lastTarget="",lastStatus="未开启手机操作权限";
    private final Handler main=new Handler(Looper.getMainLooper());
    private long generation;
    private boolean running;
    private volatile boolean screenshotEnabled;
    static void screenshotRejected(PhoneControlService service){if(current==service)service.screenshotEnabled=false;}
    static PhoneControlService screenshotService(){PhoneControlService service=current;return android.os.Build.VERSION.SDK_INT>=30&&service!=null&&service.screenshotEnabled?service:null;}
    private static volatile String lastCode="idle";
    private static volatile long lastAt;
    private static volatile org.json.JSONObject lastWindowFailure=new org.json.JSONObject();
    static boolean available(){return current!=null;}
    private static volatile String seenApp="",seenLabel="";
    private static volatile long seenAt;
    // Display-only snapshot: never claim cached identity is a freshly verified foreground.
    static ForegroundContext.Info observedForeground(android.content.Context context){
        if(current==null)return ForegroundContext.unknown("permission");
        android.app.KeyguardManager lock=context.getSystemService(android.app.KeyguardManager.class);
        if(lock!=null&&lock.isKeyguardLocked())return ForegroundContext.unknown("locked");
        return ForegroundContext.recent(seenApp,seenLabel,SystemClock.uptimeMillis()-seenAt);
    }
    private static final ForegroundReadCache foregroundCache=new ForegroundReadCache();
    static long foregroundIdentityVersion(){return foregroundCache.identityVersion();}
    static long confirmedForegroundVersion(ForegroundContext.Info app){return foregroundCache.identityVersionIfMatches(app);}
    private final java.util.concurrent.ScheduledExecutorService foregroundReader=java.util.concurrent.Executors.newSingleThreadScheduledExecutor();
    private volatile long lastPassiveStarted=-1;
    private final java.util.concurrent.atomic.AtomicBoolean foregroundReading=new java.util.concurrent.atomic.AtomicBoolean();
    private boolean foregroundRefreshPending;
    private final ForegroundEventGate eventGate=new ForegroundEventGate();
    private final java.util.concurrent.atomic.AtomicLong acceptedEvents=new java.util.concurrent.atomic.AtomicLong(),ignoredEvents=new java.util.concurrent.atomic.AtomicLong();
    private volatile String nodeCacheMode="系统默认";
    private void refreshForegroundAsync(){
        if(current!=this||foregroundReader.isShutdown()||!foregroundReading.compareAndSet(false,true))return;
        try{foregroundReader.schedule(()->{
            lastPassiveStarted=SystemClock.uptimeMillis();
            try{if(current==this){ForegroundContext.Info app=foreground(this);if(app.verified()&&current==this)AiController.get(this).foregroundReadCompleted();}}
            catch(RuntimeException ignored){}
            finally{foregroundReading.set(false);}
        },ForegroundReadCache.passiveDelay(SystemClock.uptimeMillis(),lastPassiveStarted),java.util.concurrent.TimeUnit.MILLISECONDS);}catch(java.util.concurrent.RejectedExecutionException ignored){foregroundReading.set(false);}
    }
    private final Runnable refreshForeground=()->{
        foregroundRefreshPending=false;
        if(current!=this)return;
        refreshForegroundAsync();AiController.get(this).foregroundChanged();
    };
    static ForegroundContext.Info foreground(android.content.Context context){
        PhoneControlService service=current;
        if(service==null)return ForegroundContext.unknown("permission");
        if(Looper.myLooper()==Looper.getMainLooper())return quickForeground(context);
        android.app.KeyguardManager lock=context.getSystemService(android.app.KeyguardManager.class);
        if(lock!=null&&lock.isKeyguardLocked())return ForegroundContext.unknown("locked");
        long epoch=foregroundCache.epoch(),started=SystemClock.uptimeMillis();
        ForegroundContext.Info result;
        try{result=readForeground(context,service);}
        finally{
            long duration=Math.max(0,SystemClock.uptimeMillis()-started);
            service.passiveReads.incrementAndGet();service.passiveMillis.addAndGet(duration);
            service.maxPassiveMillis.accumulateAndGet(duration,Math::max);
            if(duration>=100)service.slowPassiveReads.incrementAndGet();
        }
        if(current!=service||!foregroundCache.publish(epoch,result,SystemClock.uptimeMillis()))return ForegroundContext.unknown("unavailable");
        if(result.verified()){
            seenApp=result.packageName;seenLabel=result.label;seenAt=SystemClock.uptimeMillis();
            if(!result.packageName.equals(context.getPackageName()))lastTarget=result.packageName;
        }
        return result;
    }
    static ForegroundContext.Info quickForeground(android.content.Context context){
        ForegroundContext.Info cached=peekForeground(context);
        if(cached.status.equals("unavailable")&&current!=null)current.refreshForegroundAsync();
        return cached;
    }
    /** Status rendering must not start binder reads or schedule new accessibility work. */
    static ForegroundContext.Info peekForeground(android.content.Context context){
        PhoneControlService service=current;
        if(service==null)return ForegroundContext.unknown("permission");
        android.app.KeyguardManager lock=context.getSystemService(android.app.KeyguardManager.class);
        if(lock!=null&&lock.isKeyguardLocked())return ForegroundContext.unknown("locked");
        ForegroundContext.Info cached=foregroundCache.current(SystemClock.uptimeMillis());
        return cached==null?ForegroundContext.unknown("unavailable"):cached;
    }
    private final java.util.concurrent.atomic.AtomicLong passiveReads=new java.util.concurrent.atomic.AtomicLong(),passiveMillis=new java.util.concurrent.atomic.AtomicLong(),maxPassiveMillis=new java.util.concurrent.atomic.AtomicLong(),slowPassiveReads=new java.util.concurrent.atomic.AtomicLong(),windowScans=new java.util.concurrent.atomic.AtomicLong();
    private final android.util.LruCache<String,String> appLabels=new android.util.LruCache<>(128);
    static org.json.JSONObject foregroundPerformance(){
        PhoneControlService service=current;
        if(service==null)return JsonData.object("connected",false);
        long count=service.passiveReads.get();
        return JsonData.object("connected",true,"reads",count,"windowScans",service.windowScans.get(),"slowReads",service.slowPassiveReads.get(),"averageMs",count==0?0:service.passiveMillis.get()/count,"maxMs",service.maxPassiveMillis.get(),"pending",service.foregroundReading.get(),"acceptedEvents",service.acceptedEvents.get(),"ignoredEvents",service.ignoredEvents.get(),"nodeCacheMode",service.nodeCacheMode);
    }
    private static AccessibilityNodeInfo identityRoot(PhoneControlService service){
        return android.os.Build.VERSION.SDK_INT>=33?service.getRootInActiveWindow(0):service.getRootInActiveWindow();
    }
    private static AccessibilityNodeInfo identityRoot(android.view.accessibility.AccessibilityWindowInfo window){
        return android.os.Build.VERSION.SDK_INT>=33?window.getRoot(0):window.getRoot();
    }
    private static boolean fullOwn(android.content.Context context,Rect bounds){
        android.util.DisplayMetrics metrics=context.getResources().getDisplayMetrics();
        return MainActivity.isForeground()||(long)bounds.width()*bounds.height()*100>=(long)metrics.widthPixels*metrics.heightPixels*65;
    }
    private ForegroundContext.Info identity(android.content.Context context,String pkg,String source){
        String label=appLabels.get(pkg);
        if(label==null){
            label=pkg;
            try{label=context.getPackageManager().getApplicationLabel(context.getPackageManager().getApplicationInfo(pkg,0)).toString();}catch(Exception ignored){}
            if(label.length()>120)label=label.substring(0,120);
            appLabels.put(pkg,label);
        }
        return new ForegroundContext.Info("ready",source,pkg,label);
    }
    /** Called only on the screenshot worker. Read one root identity, never descendants. */
    static ScreenWindowTarget captureWindow(android.content.Context context,PhoneControlService service){
        if(current!=service)return null;
        AccessibilityNodeInfo root=null;android.view.accessibility.AccessibilityWindowInfo window=null;
        try{
            root=identityRoot(service);if(root==null)return null;window=root.getWindow();
            if(window==null||window.getType()!=android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION)return null;
            Rect bounds=new Rect();window.getBoundsInScreen(bounds);String pkg=String.valueOf(root.getPackageName());
            if(bounds.isEmpty()||!ForegroundContext.valid(pkg)||pkg.equals(context.getPackageName())&&!fullOwn(context,bounds))return null;
            return new ScreenWindowTarget(window.getId(),pkg,service.identity(context,pkg,"window").label);
        }catch(RuntimeException unavailable){return null;}
        finally{if(window!=null)try{window.recycle();}catch(RuntimeException ignored){}if(root!=null)try{root.recycle();}catch(RuntimeException ignored){}}
    }
    private static ForegroundContext.Info readForeground(android.content.Context context,PhoneControlService service){
        String own=context.getPackageName(),rootFallback="";boolean floatingOwn=false;
        AccessibilityNodeInfo root=null;
        try{
            root=identityRoot(service);
            if(root!=null){
                String name=String.valueOf(root.getPackageName());Rect bounds=new Rect();root.getBoundsInScreen(bounds);
                boolean full=!name.equals(own)||fullOwn(context,bounds);
                android.view.accessibility.AccessibilityWindowInfo window=root.getWindow();
                boolean application=true,focused=false;
                if(window!=null)try{application=window.getType()==android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION;focused=window.isFocused();}finally{window.recycle();}
                if(ForegroundContext.acceptsFocusedRoot(name,own,application,focused,full))return service.identity(context,name,"root");
                if(application&&ForegroundContext.valid(name)&&(!name.equals(own)||full))rootFallback=name;
                if(name.equals(own)&&!full)floatingOwn=true;
            }
        }catch(RuntimeException ignored){}
        finally{if(root!=null)try{root.recycle();}catch(RuntimeException ignored){}}
        // A focused application usually needs only its root. Overlay/split-window ambiguity
        // still follows the existing full selection rules, without fetching descendants.
        java.util.List<android.view.accessibility.AccessibilityWindowInfo> windows=null;
        service.windowScans.incrementAndGet();
        try{
            windows=service.getWindows();java.util.List<ForegroundContext.Window> candidates=new java.util.ArrayList<>();
            for(android.view.accessibility.AccessibilityWindowInfo window:windows){
                if(window.getType()!=android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION)continue;
                AccessibilityNodeInfo candidate=null;
                try{
                    Rect bounds=new Rect();window.getBoundsInScreen(bounds);if(bounds.isEmpty())continue;
                    candidate=identityRoot(window);if(candidate==null)continue;
                    String name=String.valueOf(candidate.getPackageName());
                    boolean full=!name.equals(own)||fullOwn(context,bounds);
                    if(name.equals(own)&&!full)floatingOwn=true;
                    candidates.add(new ForegroundContext.Window(name,window.isFocused(),window.isActive(),full,window.getLayer()));
                }finally{if(candidate!=null)try{candidate.recycle();}catch(RuntimeException ignored){}}
            }
            String pkg=ForegroundContext.select(candidates,own);
            if(!pkg.isEmpty())return service.identity(context,pkg,"window");
            // Do not let an unfocused active root overrule genuinely ambiguous windows.
            java.util.Set<String> visible=new java.util.HashSet<>();
            for(ForegroundContext.Window candidate:candidates)if(ForegroundContext.valid(candidate.pkg)&&!candidate.pkg.equals(own))visible.add(candidate.pkg);
            if(visible.size()>1)rootFallback="";
        }catch(RuntimeException ignored){}
        finally{if(windows!=null)for(android.view.accessibility.AccessibilityWindowInfo window:windows)try{window.recycle();}catch(RuntimeException ignored){}}
        if(!rootFallback.isEmpty())return service.identity(context,rootFallback,"root");
        return floatingOwn?ForegroundContext.recent(seenApp,seenLabel,SystemClock.uptimeMillis()-seenAt):ForegroundContext.unknown("unavailable");
    }
    static String targetPackage(){return lastTarget;}
    static void captureTarget(){
        PhoneControlService service=current;if(service==null)return;
        ForegroundContext.Info app=quickForeground(service);
        if(app.verified()&&!app.packageName.equals(service.getPackageName()))lastTarget=app.packageName;
        service.refreshForegroundAsync();
    }
    static String status(){return current==null?"未开启手机操作权限":lastStatus;}
    private void operationCache(boolean enabled){
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getServiceInfo();
            if(info!=null){int flags=enabled?info.flags|android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS:info.flags&~android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;if(flags!=info.flags){info.flags=flags;setServiceInfo(info);}}
            if(android.os.Build.VERSION.SDK_INT>=33){boolean accepted=setCacheEnabled(enabled);nodeCacheMode=accepted?(enabled?"手机操作期间启用":"闲置节点缓存已关闭"):"系统未接受缓存切换";}
            else nodeCacheMode="当前安卓不支持切换节点缓存";
        }catch(RuntimeException unavailable){nodeCacheMode="缓存切换不可用，使用系统默认";}
    }
    @Override protected void onServiceConnected(){current=this;try{screenshotEnabled=android.os.Build.VERSION.SDK_INT>=30&&(getServiceInfo().getCapabilities()&android.accessibilityservice.AccessibilityServiceInfo.CAPABILITY_CAN_TAKE_SCREENSHOT)!=0;}catch(RuntimeException unavailable){screenshotEnabled=false;}operationCache(false);lastStatus="无障碍服务已连接，手机操作与前台识别可用";foregroundCache.invalidate();refreshForegroundAsync();AiController.get(this).foregroundChanged();PetService.resumeWanted(this);}
    @Override public boolean onUnbind(Intent intent){stop();foregroundCache.invalidate();if(current==this){current=null;lastTarget="";seenApp="";seenLabel="";seenAt=0;lastStatus="无障碍服务暂未连接";}AiController.get(this).gameQuietWake();return super.onUnbind(intent);}
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        if(event==null)return;
        int evType=event.getEventType();
        CharSequence evPkgCs=event.getPackageName();
        String evPkg=evPkgCs==null?"":evPkgCs.toString();
        if(isLauncherPackage(evPkg)&&(evType==AccessibilityEvent.TYPE_VIEW_SCROLLED||evType==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED||evType==AccessibilityEvent.TYPE_WINDOWS_CHANGED)){
            handleLauncherPageEvent(event);
        }
        if(evType==AccessibilityEvent.TYPE_VIEW_CLICKED||evType==AccessibilityEvent.TYPE_VIEW_LONG_CLICKED||evType==AccessibilityEvent.TYPE_VIEW_FOCUSED||evType==AccessibilityEvent.TYPE_VIEW_SCROLLED||evType==AccessibilityEvent.TYPE_VIEW_SELECTED){
            try{AccessibilityNodeInfo src=event.getSource();if(src!=null){try{android.graphics.Rect r=new android.graphics.Rect();src.getBoundsInScreen(r);android.util.DisplayMetrics dm=getResources().getDisplayMetrics();if(!r.isEmpty()&&!(r.left<=2&&r.top<=2&&r.width()>=dm.widthPixels-4&&r.height()>=dm.heightPixels-4))PetLiveEffects.setGlobalGazeScreenPoint(r.exactCenterX(),r.exactCenterY(),SystemClock.uptimeMillis());}finally{src.recycle();}}}catch(RuntimeException ignored){}
            return;
        }
        if(event.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED&&event.getEventType()!=AccessibilityEvent.TYPE_WINDOWS_CHANGED)return;
        if(event.getEventType()==AccessibilityEvent.TYPE_WINDOWS_CHANGED&&android.os.Build.VERSION.SDK_INT>=28){
            int identityChanges=AccessibilityEvent.WINDOWS_CHANGE_ADDED|AccessibilityEvent.WINDOWS_CHANGE_REMOVED
                |AccessibilityEvent.WINDOWS_CHANGE_ACTIVE|AccessibilityEvent.WINDOWS_CHANGE_FOCUSED;
            // Walking and bubble resizing only alter geometry, not the foreground app.
            if((event.getWindowChanges()&identityChanges)==0){ignoredEvents.incrementAndGet();return;}
        }
        if(event.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED){
            CharSequence pkg=event.getPackageName();
            if(!eventGate.acceptState(pkg==null?null:pkg.toString(),event.getWindowId(),SystemClock.uptimeMillis())){ignoredEvents.incrementAndGet();return;}
        }else eventGate.windowsChanged();
        acceptedEvents.incrementAndGet();
        foregroundCache.invalidate();
        // Bound bursts without postponing the read indefinitely. No event object is retained.
        if(!foregroundRefreshPending){foregroundRefreshPending=true;main.postDelayed(refreshForeground,250);}
    }
    private String cachedHomePackage;
    private final Runnable inspectLauncherPageTask = this::inspectLauncherPageNow;

    private boolean isLauncherPackage(String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        if ("com.miui.home".equals(pkg) || "com.mi.android.globallauncher".equals(pkg)
                || "com.android.launcher".equals(pkg) || "com.android.launcher3".equals(pkg)) {
            return true;
        }
        if (cachedHomePackage == null) {
            try {
                Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
                android.content.pm.ResolveInfo ri = getPackageManager().resolveActivity(home, 0);
                cachedHomePackage = (ri != null && ri.activityInfo != null && ri.activityInfo.packageName != null)
                        ? ri.activityInfo.packageName : "";
            } catch (RuntimeException ignored) {
                cachedHomePackage = "";
            }
        }
        return !cachedHomePackage.isEmpty() && cachedHomePackage.equals(pkg);
    }

    private void handleLauncherPageEvent(AccessibilityEvent event) {
        float ratio = -1f;
        if (event.getEventType() == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            int maxX = event.getMaxScrollX();
            int scrollX = event.getScrollX();
            if (maxX > 0 && scrollX >= 0) {
                ratio = Math.max(0f, Math.min(1f, (float) scrollX / maxX));
            } else {
                int count = event.getItemCount();
                int from = event.getFromIndex();
                if (count > 1 && from >= 0) {
                    ratio = Math.max(0f, Math.min(1f, (float) from / (count - 1)));
                }
            }
        }
        if (ratio >= 0f) {
            PetWallpaperService.updateLauncherPageFromAccessibility(ratio, null);
        }
        main.removeCallbacks(inspectLauncherPageTask);
        main.postDelayed(inspectLauncherPageTask, 90L);
    }

    private void inspectLauncherPageNow() {
        AccessibilityNodeInfo root = null;
        try {
            root = getRootInActiveWindow();
            if (root == null) return;
            CharSequence rpkg = root.getPackageName();
            if (rpkg == null || !isLauncherPackage(rpkg.toString())) return;
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            int sw = dm.widthPixels, sh = dm.heightPixels;
            int topCut = Math.round(sh * 0.08f);
            int dockCut = Math.round(sh * 0.80f);

            int mainAreaIcons = 0;
            float indicatorRatio = -1f;
            ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
            queue.add(root);
            int visited = 0;
            Rect r = new Rect();
            java.util.regex.Pattern cnPage = java.util.regex.Pattern.compile("第\\s*(\\d+)\\s*页.*?共\\s*(\\d+)\\s*页");
            java.util.regex.Pattern slashPage = java.util.regex.Pattern.compile("^(\\d+)\\s*/\\s*(\\d+)$");

            while (!queue.isEmpty() && visited < 120) {
                AccessibilityNodeInfo node = queue.poll();
                visited++;
                if (node == null) continue;
                try {
                    CharSequence desc = node.getContentDescription();
                    CharSequence text = node.getText();
                    String s = desc != null && desc.length() > 0 ? desc.toString().trim()
                            : (text != null ? text.toString().trim() : "");
                    if (indicatorRatio < 0f && !s.isEmpty() && s.length() <= 24) {
                        java.util.regex.Matcher m = cnPage.matcher(s);
                        boolean matched = m.find();
                        if (!matched) {
                            m = slashPage.matcher(s);
                            matched = m.find();
                        }
                        if (matched) {
                            int cur = Integer.parseInt(m.group(1));
                            int tot = Integer.parseInt(m.group(2));
                            if (tot > 1 && cur >= 1 && cur <= tot) {
                                indicatorRatio = (float) (cur - 1) / (tot - 1);
                            }
                        }
                    }
                    if (node.isVisibleToUser() && node.isClickable()) {
                        node.getBoundsInScreen(r);
                        int rw = r.width(), rh = r.height();
                        if (rw > 20 && rh > 20 && rw < sw * 0.88f && rh < sh * 0.72f
                                && r.top >= topCut && r.bottom <= dockCut) {
                            mainAreaIcons++;
                        }
                    }
                    int cc = node.getChildCount();
                    for (int i = 0; i < cc && visited + queue.size() < 120; i++) {
                        AccessibilityNodeInfo child = node.getChild(i);
                        if (child != null) queue.add(child);
                    }
                } finally {
                    if (node != root) node.recycle();
                }
            }
            while (!queue.isEmpty()) {
                AccessibilityNodeInfo rem = queue.poll();
                if (rem != null && rem != root) rem.recycle();
            }
            PetWallpaperService.updateLauncherPageFromAccessibility(indicatorRatio, mainAreaIcons == 0);
        } catch (RuntimeException ignored) {
        } finally {
            if (root != null) {
                try { root.recycle(); } catch (RuntimeException ignored) {}
            }
        }
    }

    @Override public void onInterrupt(){stop();}
    @Override public void onDestroy(){stop();foregroundReader.shutdownNow();appLabels.evictAll();foregroundCache.invalidate();if(current==this){current=null;lastTarget="";seenApp="";seenLabel="";seenAt=0;lastStatus="手机操作服务已停止";}super.onDestroy();}
    static void noteOpenRequested(){lastCode="open_requested";lastAt=System.currentTimeMillis();lastStatus="已请求打开应用，请检查是否已显示";}
    static org.json.JSONObject diagnostics(android.content.Context context){
        PhoneControlService service=current;
        return JsonData.object("authorized",PhoneOperations.authorized(context),"connected",service!=null,"running",service!=null&&service.running,"hasTarget",!lastTarget.isEmpty(),"lastCode",lastCode,"lastAt",lastAt,"lastWindowFailure",lastWindowFailure,"foregroundPerformance",foregroundPerformance(),"context",peekForeground(context).json());
    }
    static void cancel(){if(current!=null)current.stop();}
    private void stop(){generation++;running=false;operationCache(false);foregroundRefreshPending=false;main.removeCallbacksAndMessages(null);lastCode="canceled";lastAt=System.currentTimeMillis();lastStatus="已停止待执行操作";}
    static boolean busy(){return current!=null&&current.running;}
    static void execute(PhoneOperations.Plan plan){
        PhoneControlService service=current;
        if(service==null)return;
        if(service.running){Toast.makeText(service,"上一个操作尚未结束，请稍后重试",Toast.LENGTH_SHORT).show();return;}
        service.running=true;service.operationCache(true);long ticket=++service.generation;
        lastCode="pending";lastAt=System.currentTimeMillis();lastStatus="准备执行："+plan.command.description;
        service.main.postDelayed(()->service.whenReady(plan,ticket,SystemClock.uptimeMillis()+4000),500);
    }
    private void whenReady(PhoneOperations.Plan plan,long ticket,long deadline){
        if(ticket!=generation||current!=this)return;
        KeyguardManager lock=(KeyguardManager)getSystemService(KEYGUARD_SERVICE);
        if(lock!=null&&lock.isKeyguardLocked()){finish("手机已锁定，操作已取消");return;}
        if("remove_task".equals(plan.command.kind)){
            if(plan.packageName.isEmpty()){
                AccessibilityNodeInfo active=null;
                try{active=getRootInActiveWindow();
                    if(active==null||getPackageName().contentEquals(active.getPackageName()==null?"":active.getPackageName())){
                        if(SystemClock.uptimeMillis()<deadline){main.postDelayed(()->whenReady(plan,ticket,deadline),200);return;}
                        finish("没有回到目标应用，已取消移除");return;
                    }
                    if(!plan.targetPackage.contentEquals(active.getPackageName()==null?"":active.getPackageName())){finish("当前应用已变化，未移除任务卡片");return;}
                }catch(RuntimeException failure){finish("无法确认当前应用，未移除任务卡片");return;}
                finally{if(active!=null)active.recycle();}
            }
            String label;
            try{label=getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(plan.targetPackage,0)).toString();}
            catch(Exception failure){finish("无法确认目标应用名称，未移除任务卡片");return;}
            if(!performGlobalAction(GLOBAL_ACTION_RECENTS)){finish("系统未接受打开最近任务，未移除卡片");return;}
            main.postDelayed(()->removeRecentTask(label,ticket,SystemClock.uptimeMillis()+4000),700);return;
        }
        if("open".equals(plan.command.kind)){
            try{Intent intent=getPackageManager().getLaunchIntentForPackage(plan.packageName);if(intent==null){finish("应用无法启动，请手动打开");return;}startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));finish("已请求打开应用："+plan.command.argument);}
            catch(RuntimeException failure){finish("应用打开失败，请检查系统限制");}return;
        }
        if("home".equals(plan.command.kind)||"recents".equals(plan.command.kind)){
            boolean home="home".equals(plan.command.kind);finish(performGlobalAction(home?GLOBAL_ACTION_HOME:GLOBAL_ACTION_RECENTS)?(home?"已回到桌面":"已打开最近任务"):"系统未接受操作");return;
        }
        final AccessibilityNodeInfo root;
        try{root=getRootInActiveWindow();}catch(RuntimeException failure){finish("无法读取目标界面，请检查无障碍服务并重试");return;}
        if(root==null||getPackageName().contentEquals(root.getPackageName()==null?"":root.getPackageName())){
            if(root!=null)root.recycle();if(SystemClock.uptimeMillis()<deadline){main.postDelayed(()->whenReady(plan,ticket,deadline),200);return;}finish("没有回到目标应用，已取消操作，请先手动打开目标应用");return;
        }
        try {
            if(!plan.targetPackage.contentEquals(root.getPackageName()==null?"":root.getPackageName())){
                if(SystemClock.uptimeMillis()<deadline){main.postDelayed(()->whenReady(plan,ticket,deadline),200);return;}
                finish("当前应用已变化，操作已取消，请重新确认目标");return;
            }
            switch(plan.command.kind){
                case "back":finish(performGlobalAction(GLOBAL_ACTION_BACK)?"已返回上一页":"系统未接受返回操作");break;
                case "home":finish(performGlobalAction(GLOBAL_ACTION_HOME)?"已回到桌面":"系统未接受回桌面操作");break;
                case "recents":finish(performGlobalAction(GLOBAL_ACTION_RECENTS)?"已打开最近任务":"系统未接受最近任务操作");break;
                case "click":click(root,plan.command.argument);break;
                case "swipe":swipe(plan.command.argument,ticket);break;
                default:finish("不支持此操作");
            }
        }catch(RuntimeException failure){finish("操作失败，目标界面可能不支持无障碍操作");}
        finally{root.recycle();}
    }
    private static final class RecentSnapshot implements AutoCloseable {
        final LinkedHashMap<String,AccessibilityNodeInfo> matches=new LinkedHashMap<>();
        final java.util.List<RecentTaskPolicy.Box> boxes=new java.util.ArrayList<>();
        String host="";boolean ready,complete=true;
        public void close(){for(AccessibilityNodeInfo node:matches.values())try{node.recycle();}catch(RuntimeException ignored){}}
    }
    private RecentSnapshot recentSnapshot(String label){
        RecentSnapshot result=new RecentSnapshot();
        java.util.List<android.view.accessibility.AccessibilityWindowInfo> windows=null;
        java.util.HashSet<String> allBoxes=new java.util.HashSet<>();
        try{
            windows=getWindows();
            for(android.view.accessibility.AccessibilityWindowInfo window:windows){
                AccessibilityNodeInfo root=window.getRoot();if(root==null)continue;
                ArrayDeque<AccessibilityNodeInfo> pending=new ArrayDeque<>();
                try{
                    String host=String.valueOf(root.getPackageName());if(!RecentTaskPolicy.host(host))continue;
                    pending.add(AccessibilityNodeInfo.obtain(root));int visited=0;
                    while(!pending.isEmpty()&&visited++<1600){
                        AccessibilityNodeInfo node=pending.removeFirst();
                        try{
                            String id=node.getViewIdResourceName();
                            if(node.isVisibleToUser()&&id!=null&&(id.toLowerCase(java.util.Locale.ROOT).contains("recents")||id.toLowerCase(java.util.Locale.ROOT).contains("overview")||RecentTaskPolicy.cardId(id))){result.ready=true;result.host=host;}
                            if(node.isVisibleToUser()&&RecentTaskPolicy.cardId(id)){
                                Rect b=new Rect();node.getBoundsInScreen(b);String key=window.getId()+":"+b.toShortString();
                                if(allBoxes.add(key))result.boxes.add(new RecentTaskPolicy.Box(b.left,b.top,b.right,b.bottom));
                            }
                            if(node.isVisibleToUser()&&(RecentTaskPolicy.label(String.valueOf(node.getText()),label)||RecentTaskPolicy.label(String.valueOf(node.getContentDescription()),label))){
                                AccessibilityNodeInfo card=AccessibilityNodeInfo.obtain(node);
                                for(int depth=0;card!=null&&depth<7;depth++){
                                    boolean dismiss=card.getActionList().stream().anyMatch(action->action.getId()==AccessibilityNodeInfo.ACTION_DISMISS);
                                    Rect b=new Rect();card.getBoundsInScreen(b);android.util.DisplayMetrics m=getResources().getDisplayMetrics();
                                    if(card.isVisibleToUser()&&(RecentTaskPolicy.cardId(card.getViewIdResourceName())||dismiss)&&new RecentTaskPolicy.Box(b.left,b.top,b.right,b.bottom).usable(m.widthPixels,m.heightPixels)){
                                        String key=window.getId()+":"+b.toShortString();
                                        if(result.matches.containsKey(key))card.recycle();else result.matches.put(key,card);
                                        card=null;result.ready=true;result.host=host;break;
                                    }
                                    AccessibilityNodeInfo parent=card.getParent();card.recycle();card=parent;
                                }
                                if(card!=null)card.recycle();
                            }
                            for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo child=node.getChild(i);if(child!=null)pending.add(child);}
                        }finally{node.recycle();}
                    }
                    if(!pending.isEmpty())result.complete=false;
                }finally{root.recycle();for(AccessibilityNodeInfo node:pending)node.recycle();}
            }
        }catch(RuntimeException failure){result.complete=false;}
        finally{if(windows!=null)for(android.view.accessibility.AccessibilityWindowInfo window:windows)try{window.recycle();}catch(RuntimeException ignored){}}
        return result;
    }
    private void removeRecentTask(String label,long ticket,long deadline){
        if(ticket!=generation||current!=this)return;
        KeyguardManager lock=getSystemService(KeyguardManager.class);if(lock!=null&&lock.isKeyguardLocked()){finish("手机已锁定，未移除任务卡片");return;}
        try(RecentSnapshot snapshot=recentSnapshot(label)){
            if(!snapshot.ready||!snapshot.complete||snapshot.matches.isEmpty()){
                if(SystemClock.uptimeMillis()<deadline){main.postDelayed(()->removeRecentTask(label,ticket,deadline),250);return;}
                finish("当前最近任务中没有可确认的「"+label+"」卡片，请手动移除；未清理其他应用");return;
            }
            if(snapshot.matches.size()!=1){finish("发现多个同名任务卡片，未执行移除，请手动选择");return;}
            AccessibilityNodeInfo card=snapshot.matches.values().iterator().next();
            ArrayDeque<AccessibilityNodeInfo> pending=new ArrayDeque<>();pending.add(AccessibilityNodeInfo.obtain(card));int visited=0;
            boolean locked=false;
            try{
                while(!pending.isEmpty()&&visited++<1600){AccessibilityNodeInfo node=pending.removeFirst();
                    try{if(RecentTaskPolicy.locked(String.valueOf(node.getContentDescription()))||RecentTaskPolicy.locked(String.valueOf(node.getText())))locked=true;
                        for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo child=node.getChild(i);if(child!=null)pending.add(child);}
                    }finally{node.recycle();}
                }
                if(!pending.isEmpty()){finish("任务卡片内容过多，未执行移除");return;}
            }finally{for(AccessibilityNodeInfo node:pending)node.recycle();}
            if(locked){finish("该任务卡片已锁定，请先手动解除锁定；未执行移除");return;}
            for(AccessibilityNodeInfo.AccessibilityAction action:card.getActionList()){
                if(action.getId()==AccessibilityNodeInfo.ACTION_DISMISS||RecentTaskPolicy.dismissal(String.valueOf(action.getLabel()))){
                    if(card.performAction(action.getId())){main.postDelayed(()->verifyRecentRemoval(label,ticket,0),600);return;}
                }
            }
            Rect b=new Rect();card.getBoundsInScreen(b);android.util.DisplayMetrics m=getResources().getDisplayMetrics();
            final float[] points;
            try{points=RecentTaskPolicy.gesture(snapshot.host,new RecentTaskPolicy.Box(b.left,b.top,b.right,b.bottom),snapshot.boxes,m.widthPixels,m.heightPixels);}
            catch(IllegalArgumentException unsupported){finish(unsupported.getMessage());return;}
            Path path=new Path();path.moveTo(points[0],points[1]);path.lineTo(points[2],points[3]);
            PetService.makeRoomForGesture();
            GestureDescription gesture=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path,0,350)).build();
            boolean accepted=dispatchGesture(gesture,new GestureResultCallback(){
                @Override public void onCompleted(GestureDescription done){if(ticket==generation)main.postDelayed(()->verifyRecentRemoval(label,ticket,0),500);}
                @Override public void onCancelled(GestureDescription done){if(ticket==generation)finish("卡片移除手势被系统取消，请手动处理");}
            },main);
            if(!accepted){finish("系统未接受卡片移除手势，请手动处理");return;}
            main.postDelayed(()->{if(ticket==generation&&running)finish("卡片移除未收到完成反馈，请检查最近任务");},3500);
        }catch(RuntimeException failure){finish("系统任务界面暂不支持操作，未继续移除");}
    }
    private void verifyRecentRemoval(String label,long ticket,int attempt){
        if(ticket!=generation||current!=this||!running)return;
        try(RecentSnapshot snapshot=recentSnapshot(label)){
            if(snapshot.ready&&snapshot.complete&&snapshot.matches.isEmpty()){finish("已移除「"+label+"」的当前任务卡片；不代表强制停止后台");return;}
            if(attempt<3){main.postDelayed(()->verifyRecentRemoval(label,ticket,attempt+1),300);return;}
            finish("已尝试移除，但无法确认卡片已消失，请检查最近任务");
        }
    }
    private void click(AccessibilityNodeInfo root,String text){
        ArrayDeque<AccessibilityNodeInfo> pending=new ArrayDeque<>();pending.add(AccessibilityNodeInfo.obtain(root));
        LinkedHashMap<String,AccessibilityNodeInfo> candidates=new LinkedHashMap<>();int visited=0;
        try{
            while(!pending.isEmpty()&&visited++<1200){
                AccessibilityNodeInfo node=pending.removeFirst();
                try{
                    if(node.isVisibleToUser()&&node.isEnabled()&&!node.isPassword()&&(text.contentEquals(node.getText()==null?"":node.getText())||text.contentEquals(node.getContentDescription()==null?"":node.getContentDescription()))){
                        AccessibilityNodeInfo button=AccessibilityNodeInfo.obtain(node);
                        for(int depth=0;depth<6&&!button.isClickable();depth++){AccessibilityNodeInfo parent=button.getParent();button.recycle();button=parent;if(button==null)break;}
                        if(button!=null){
                            if(button.isClickable()&&button.isEnabled()&&button.isVisibleToUser()&&!button.isPassword()){
                                Rect bounds=new Rect();button.getBoundsInScreen(bounds);String key=button.getWindowId()+":"+bounds.toShortString();
                                if(candidates.containsKey(key))button.recycle();else candidates.put(key,button);
                            }else button.recycle();
                        }
                    }
                    for(int i=0;i<node.getChildCount();i++){AccessibilityNodeInfo child=node.getChild(i);if(child!=null)pending.addLast(child);}
                }finally{node.recycle();}
            }
            if(!pending.isEmpty()){finish("界面内容过多，未执行点击，请缩小目标范围");return;}
            if(candidates.size()!=1){finish(candidates.isEmpty()?"未找到唯一可点击的「"+text+"」，可能是游戏画面或文字不匹配":"发现多个同名按钮，未执行点击，请手动选择");return;}
            boolean ok=candidates.values().iterator().next().performAction(AccessibilityNodeInfo.ACTION_CLICK);
            finish(ok?"已点击「"+text+"」":"目标未接受点击，请手动操作");
        }finally{for(AccessibilityNodeInfo node:pending)node.recycle();for(AccessibilityNodeInfo node:candidates.values())node.recycle();}
    }
    private void swipe(String direction,long ticket){
        android.util.DisplayMetrics metrics=getResources().getDisplayMetrics();float w=metrics.widthPixels,h=metrics.heightPixels;
        float[] points=PhoneSwipe.points(direction,w,h);Path path=new Path();path.moveTo(points[0],points[1]);path.lineTo(points[2],points[3]);
        GestureDescription gesture=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path,0,400)).build();
        PetService.makeRoomForGesture();
        boolean submitted=dispatchGesture(gesture,new GestureResultCallback(){
            @Override public void onCompleted(GestureDescription gesture){if(ticket==generation)finish("已滑动一次");}
            @Override public void onCancelled(GestureDescription gesture){if(ticket==generation)finish("滑动被系统取消，请重试");}
        },main);
        if(!submitted){finish("系统未接受滑动操作");return;}
        main.postDelayed(()->{if(ticket==generation&&running)finish("滑动未收到完成反馈，请检查画面");},2000);
    }
    private void finish(String message){running=false;operationCache(false);lastAt=System.currentTimeMillis();
        lastCode=message.startsWith("已")?"action_accepted":message.contains("应用已变化")?"target_changed":message.contains("没有回到")?"target_not_ready":message.contains("同名")?"ambiguous_target":message.contains("未找到")?"no_matching_node":message.contains("锁定")?"locked":"action_failed";
        lastStatus=message;Toast.makeText(this,message,Toast.LENGTH_SHORT).show();}
}

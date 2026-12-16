package com.requiem.pet;
import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import org.json.*;
import java.util.*;

/** Selected notification data stays transient; only approved model requests leave this process. */
final class NotificationForwarder {
    static volatile boolean connected;
    static volatile String status="通知转告未开启";
    static void pauseForGame(Context c){main.post(()->{revision++;pending.clear();AiController.get(c).cancelNotification();status="游戏免打扰中，跳过普通通知转告";});}
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static final NotificationPolicy policy=new NotificationPolicy();
    private static final ArrayDeque<Notice> pending=new ArrayDeque<>();
    private static final ArrayDeque<String> latest=new ArrayDeque<>();
    private static long latestAt;
    private static boolean processing,scheduled;
    private static int revision;
    private static final class Notice {
        final String pkg,app,title,body;final boolean direct;final long at;
        Notice(String pkg,String app,String title,String body,boolean direct){this.pkg=pkg;this.app=app;this.title=title;this.body=body;this.direct=direct;at=SystemClock.elapsedRealtime();}
        String original(){return app+"："+(title.isEmpty()?"":title+"。")+(body.isEmpty()?"收到一条通知，未提供更多详情。":body);}
    }
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("notification_forwarding",0);}
    static void resumeSaved(Context c){
        SettingsDefaults.fill(prefs(c),SettingsUpgradePolicy.defaults("enabled",false,"system",true,"model",true));
        if(!prefs(c).getBoolean("enabled",false)||connected)return;
        try{if(authorized(c)){NotificationListenerService.requestRebind(new ComponentName(c,PetNotificationService.class));status="设置已保留，正在重新连接系统通知服务";}}
        catch(RuntimeException unavailable){status="设置已保留，系统通知服务暂未连接";}
    }
    static void listenerConnected(Context c){connected=true;status=prefs(c).getBoolean("enabled",false)?"已连接，等待选定来源的新通知":"通知转告已关闭";}
    static boolean authorized(Context c){
        String allowed=Settings.Secure.getString(c.getContentResolver(),"enabled_notification_listeners");if(allowed==null)return false;
        ComponentName component=new ComponentName(c,PetNotificationService.class);
        for(String entry:allowed.split(":"))if(component.equals(ComponentName.unflattenFromString(entry)))return true;return false;
    }
    static boolean accepts(Context c,String pkg,int flags,int visibility){
        SharedPreferences p=prefs(c);
        return NotificationPolicy.allowed(pkg,c.getPackageName(),p.getBoolean("enabled",false),p.getBoolean("system",true),p.getStringSet("packages",Collections.emptySet()),(flags&Notification.FLAG_ONGOING_EVENT)!=0,(flags&Notification.FLAG_GROUP_SUMMARY)!=0,visibility==Notification.VISIBILITY_SECRET);
    }
    static JSONObject snapshot(Context c){
        SharedPreferences p=prefs(c);boolean enabled=p.getBoolean("enabled",false),permission=authorized(c);
        String description=!enabled?"通知转告已关闭":!permission?"请先开启系统通知使用权":!connected?"已有通知使用权，等待系统连接通知服务":status;
        return JsonData.object("enabled",enabled,"system",p.getBoolean("system",true),"model",p.getBoolean("model",true),"packages",new JSONArray(p.getStringSet("packages",Collections.emptySet())),"authorized",permission,"connected",connected,"status",description);
    }
    static void configure(Context c,JSONObject config)throws Exception{
        JSONArray apps=config.getJSONArray("packages");if(apps.length()>30)throw new IllegalArgumentException("最多选择30个应用");Set<String> selected=new HashSet<>();
        for(int i=0;i<apps.length();i++){String pkg=apps.getString(i);if(!pkg.matches("[a-zA-Z0-9_]+(?:\\.[a-zA-Z0-9_]+)+")||pkg.equals(c.getPackageName()))throw new IllegalArgumentException("应用选择无效");selected.add(pkg);}
        if(!prefs(c).edit().putBoolean("enabled",config.getBoolean("enabled")).putBoolean("system",config.getBoolean("system")).putBoolean("model",config.getBoolean("model")).putStringSet("packages",selected).commit())throw new IllegalArgumentException("保存失败，请检查本机存储");
        main.post(()->{revision++;pending.clear();synchronized(latest){latest.clear();latestAt=0;}policy.clear();AiController.get(c).cancelNotification();status=config.optBoolean("enabled")?"已开启，等待选定来源的新通知":"通知转告已关闭";});
        if(config.getBoolean("enabled")&&authorized(c))try{NotificationListenerService.requestRebind(new ComponentName(c,PetNotificationService.class));}catch(RuntimeException ignored){}
    }
    static void receive(Context c,String key,String pkg,String title,String body){
        if((AiController.translatingGame() || AiController.get(c).gameQuietActive())){status="游戏免打扰中，跳过普通通知转告";return;}
        Context appContext=c.getApplicationContext();
        String rawTitle=NotificationPolicy.cap(title,120),rawBody=NotificationPolicy.cap(body,2000);
        boolean sensitive=NotificationPolicy.sensitive(rawTitle,rawBody);
        String safeTitle=NotificationPolicy.safeTitle(rawTitle,rawBody),safeBody=NotificationPolicy.safeBody(rawTitle,rawBody);
        if(!policy.fresh(key,safeTitle,safeBody,SystemClock.elapsedRealtime()))return;
        String label=pkg;try{label=c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg,0)).toString();}catch(Exception ignored){}
        Notice n=new Notice(pkg,NotificationPolicy.cap(label,60),safeTitle,safeBody,sensitive||NotificationPolicy.simpleSystem(pkg,rawTitle,rawBody));
        main.post(()->{if(!accepts(appContext,n.pkg,0,Notification.VISIBILITY_PUBLIC))return;while(pending.size()>=10){pending.removeFirst();status="通知较多，已跳过较早提醒";}pending.addLast(n);schedule(appContext,0);});
    }
    private static void schedule(Context c,long delay){if(scheduled)return;scheduled=true;main.postDelayed(()->{scheduled=false;process(c);},delay);}
    private static boolean unlocked(Context c){return ((PowerManager)c.getSystemService(Context.POWER_SERVICE)).isInteractive()&&!((KeyguardManager)c.getSystemService(Context.KEYGUARD_SERVICE)).isKeyguardLocked();}
    private static void process(Context c){
        if(processing||pending.isEmpty())return;
        if(!prefs(c).getBoolean("enabled",false)||!authorized(c)||!unlocked(c)){pending.clear();status="当前暂停转告通知";return;}
        while(!pending.isEmpty()&&SystemClock.elapsedRealtime()-pending.peekFirst().at>120000){pending.removeFirst();status="已跳过较早的通知";}
        if(pending.isEmpty())return;
        PetRepository pet=PetRepository.get(c);AiController ai=AiController.get(c);
        if(ai.gameTrActive() || ai.gameQuietActive()){pending.clear();status="游戏免打扰中，跳过普通通知转告";return;}
        if(!pet.overlayActive||pet.quiet()||ai.busy()||VoiceCaptureActivity.isActive()){status=!pet.overlayActive?"请开启悬浮桌宠，通知暂候转告":pet.quiet()?"安静模式，通知暂候转告":"等待当前对话结束后转告通知";schedule(c,1000);return;}
        Notice n=pending.removeFirst();if(!accepts(c,n.pkg,0,Notification.VISIBILITY_PUBLIC)){schedule(c,0);return;}
        if(n.direct||!prefs(c).getBoolean("model",true)||!ai.settings.ready()){deliver(c,n.original(),revision);schedule(c,5000);return;}
        final int ticket=revision;processing=true;status="正在理解选定来源的通知";
        boolean started=ai.summarizeNotification(n.app,n.title,n.body,(reply,error)->{
            processing=false;
            if(ticket==revision&&prefs(c).getBoolean("enabled",false)&&unlocked(c)){
                if(error.equals("已取消通知转述"))status="本次通知转述已取消";
                else deliver(c,error.isEmpty()?n.app+"："+reply:n.original(),ticket);
            }
            schedule(c,5000);
        });
        if(!started){processing=false;pending.addFirst(n);schedule(c,1000);}
    }
    private static void deliver(Context c,String text,int ticket){
        if(ticket!=revision||!prefs(c).getBoolean("enabled",false)||!authorized(c)||!unlocked(c)||(AiController.translatingGame() || AiController.get(c).gameQuietActive()))return;
        synchronized(latest){latest.addLast(text);while(latest.size()>5)latest.removeFirst();latestAt=SystemClock.elapsedRealtime();}
        status="已通过角色气泡转告通知";PetService.notificationNotice(text);
    }
    static boolean isQuery(String prompt){String q=prompt.replaceAll("[\\s，。？！?]","");return Arrays.asList("刚刚有什么通知","刚才收到什么通知","最近有什么通知","刚刚收到什么通知","最近的通知").contains(q);}
    static String latest(){synchronized(latest){if(latest.isEmpty()||SystemClock.elapsedRealtime()-latestAt>600000)return "当前没有近期已转告的通知。请确认已开启通知使用权、选定来源和悬浮桌宠；锁屏期间的通知不会补读。";return String.join("\n",latest);}}
}

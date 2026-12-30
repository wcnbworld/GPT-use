package com.requiem.pet;
import android.content.*;
import android.app.KeyguardManager;
import android.os.*;
import org.json.*;
import java.util.*;

/** Reuses passive foreground reads; UI snapshots never perform an accessibility query. */
final class GameQuietGuard {
    private final Context context;private final SharedPreferences prefs;private final GameNewsGuard classifier;
    private final Handler main=new Handler(Looper.getMainLooper());private final GameQuietPolicy policy=new GameQuietPolicy();
    private volatile boolean active,hidden;private volatile String status="等待进入游戏";
    GameQuietGuard(Context c,GameNewsGuard classifier){context=c;this.classifier=classifier;prefs=c.getSharedPreferences("game-quiet",0);
        if(!prefs.contains("packages"))prefs.edit().putStringSet("packages",new HashSet<>(c.getSharedPreferences("news-game-gate",0).getStringSet("packages",Collections.emptySet()))).apply();
        SettingsDefaults.fill(prefs,SettingsUpgradePolicy.defaults("enabled",true,"automatic",true,"dock",true));
        main.post(tick);
    }
    boolean active(){return active;}
    boolean hideCharacter(){return hidden;}
    boolean dock(){return prefs.getBoolean("dock",true);}
    boolean enabled(){return prefs.getBoolean("enabled",true);}
    void wake(){main.removeCallbacks(tick);main.post(tick);}
    private final Runnable tick=new Runnable(){@Override public void run(){
        boolean running=PetRepository.get(context).overlayActive||ScreenService.active;
        boolean unlocked=context.getSystemService(PowerManager.class).isInteractive()&&!context.getSystemService(KeyguardManager.class).isKeyguardLocked();
        ForegroundContext.Info app=enabled()&&running&&unlocked?PhoneControlService.quickForeground(context):ForegroundContext.unknown("unavailable");
        boolean game=app.verified()&&(prefs.getStringSet("packages",Collections.emptySet()).contains(app.packageName)||(prefs.getBoolean("automatic",true)&&classifier.systemGame(app.packageName)));
        boolean before=active;active=policy.step(SystemClock.uptimeMillis(),enabled()&&running,PhoneControlService.available(),unlocked,app,game);
        status=!enabled()?"游戏免打扰已关闭":!running?"开启悬浮桌宠后生效":!PhoneControlService.available()?"需开启无障碍以识别前台游戏":!unlocked?"已锁屏，免打扰状态重置":!app.verified()?active?"游戏免打扰中，正在重新确认前台":"等待确认前台应用":policy.status();
        boolean changed=hidden!=policy.hideCharacter();
        hidden=policy.hideCharacter();
        if(before!=active)AiController.get(context).gameQuietChanged(active);
        else if(changed)PetService.gameQuietModeChanged();
        main.removeCallbacks(this);main.postDelayed(this,!enabled()||!running||!unlocked?10000:policy.delay(SystemClock.uptimeMillis()));
    }};
    JSONObject snapshot(){return JsonData.object("enabled",enabled(),"automatic",prefs.getBoolean("automatic",true),"dock",dock(),"packages",new JSONArray(prefs.getStringSet("packages",Collections.emptySet())),"active",active,"status",status);}
    void configure(JSONObject value)throws Exception{
        JSONArray list=value.getJSONArray("packages");if(list.length()>50)throw new IllegalArgumentException("最多选择50个游戏应用");Set<String> selected=new HashSet<>();
        for(int i=0;i<list.length();i++){String pkg=list.getString(i);if(!ForegroundContext.valid(pkg)||pkg.equals(context.getPackageName()))throw new IllegalArgumentException("游戏应用选择无效");selected.add(pkg);}
        if(!prefs.edit().putBoolean("enabled",value.getBoolean("enabled")).putBoolean("automatic",value.getBoolean("automatic")).putBoolean("dock",value.optBoolean("dock",dock())).putStringSet("packages",selected).commit())throw new IllegalArgumentException("游戏免打扰保存失败");
        main.post(()->{boolean was=active;policy.reset();active=false;if(was)AiController.get(context).gameQuietChanged(false);wake();});
    }
}

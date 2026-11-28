package com.requiem.pet;
import android.content.*;
import android.content.pm.ApplicationInfo;
import org.json.*;
import java.util.*;
final class GameNewsGuard {
    private final Context context;private final SharedPreferences prefs;
    private final android.util.LruCache<String,GameType> gameTypes=new android.util.LruCache<>(128);
    private static final class GameType {final boolean game;final long at;GameType(boolean game,long at){this.game=game;this.at=at;}}
    GameNewsGuard(Context context){this.context=context;this.prefs=context.getSharedPreferences("news-game-gate",0);}
    boolean enabled(){return prefs.getBoolean("enabled",true);}
    private Set<String> selected(){return prefs.getStringSet("packages",Collections.emptySet());}
    boolean systemGame(String pkg){long now=android.os.SystemClock.elapsedRealtime();GameType cached=gameTypes.get(pkg);if(cached!=null&&now>=cached.at&&now-cached.at<180000)return cached.game;boolean game=false;try{ApplicationInfo info=context.getPackageManager().getApplicationInfo(pkg,0);game=info.category==ApplicationInfo.CATEGORY_GAME||(info.flags&ApplicationInfo.FLAG_IS_GAME)!=0;}catch(Exception unavailable){return false;}gameTypes.put(pkg,new GameType(game,now));return game;}
    boolean blocked(){return enabled()&&blocked(PhoneControlService.foreground(context));}
    boolean cachedBlocked(){return enabled()&&blocked(PhoneControlService.peekForeground(context));}
    private boolean blocked(ForegroundContext.Info app){return enabled()&&GameNewsPolicy.blocked(true,app,app.verified()&&systemGame(app.packageName),selected());}
    JSONObject snapshot(){ForegroundContext.Info app=PhoneControlService.peekForeground(context);boolean paused=blocked(app);
        String status=!enabled()?"游戏暂停新闻已关闭":!app.verified()?"无法确认前台应用；请开启无障碍服务，系统未标注的游戏可手动补选":paused?"游戏中，已暂停自动新闻":"当前非游戏，按原间隔播报新闻";
        return JsonData.object("enabled",enabled(),"packages",new JSONArray(selected()),"paused",paused,"status",status);
    }
    void configure(JSONObject config)throws Exception{
        JSONArray packages=config.getJSONArray("packages");if(packages.length()>50)throw new IllegalArgumentException("最多补选50个游戏应用");
        Set<String> selected=new HashSet<>();for(int i=0;i<packages.length();i++){String pkg=packages.getString(i);if(!ForegroundContext.valid(pkg)||pkg.equals(context.getPackageName()))throw new IllegalArgumentException("游戏应用选择无效");selected.add(pkg);}
        if(!prefs.edit().putBoolean("enabled",config.getBoolean("enabled")).putStringSet("packages",selected).commit())throw new IllegalArgumentException("游戏设置保存失败");
    }
}

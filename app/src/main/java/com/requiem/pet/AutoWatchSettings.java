package com.requiem.pet;
import android.content.*;
import org.json.*;
import java.util.*;
final class AutoWatchSettings {
    private final SharedPreferences prefs;private final String own;
    AutoWatchSettings(Context context){prefs=context.getSharedPreferences("together-auto",0);own=context.getPackageName();
        SettingsDefaults.fill(prefs,SettingsUpgradePolicy.defaults("endSharingOnExit",false));
        if(!prefs.getBoolean("retainSharing115",false))prefs.edit().putBoolean("retainSharing115",true).commit();
    }
    static boolean retentionAfterUpgrade(boolean migrated,boolean endSharing){return endSharing;}
    boolean enabled(){return prefs.getBoolean("enabled",false);}
    boolean endSharing(){return prefs.getBoolean("endSharingOnExit",false);}
    int seconds(){return prefs.getInt("leaveSeconds",15);}
    Set<String> packages(){return new HashSet<>(prefs.getStringSet("packages",Collections.emptySet()));}
    JSONObject snapshot(String status,boolean owned){return JsonData.object("enabled",enabled(),"leaveSeconds",seconds(),"packages",new JSONArray(packages()),"status",status,"automaticSession",owned,"endSharingOnExit",endSharing());}
    void configure(JSONObject value)throws Exception{
        boolean enabled=value.getBoolean("enabled");Object delay=value.get("leaveSeconds");if(!(delay instanceof Number)||((Number)delay).doubleValue()!=((Number)delay).intValue())throw new IllegalArgumentException("停止时间必须是整数秒");int seconds=AutoWatchPolicy.seconds(((Number)delay).intValue());
        JSONArray apps=value.getJSONArray("packages");if(apps.length()>50)throw new IllegalArgumentException("最多选择50个应用");Set<String> selected=new HashSet<>();
        for(int i=0;i<apps.length();i++){String pkg=apps.getString(i);if(!ForegroundContext.valid(pkg)||pkg.equals(own))throw new IllegalArgumentException("应用选择无效");selected.add(pkg);}
        if(enabled&&selected.isEmpty())throw new IllegalArgumentException("请至少选择一个自动一起看的应用");
        if(!prefs.edit().putBoolean("enabled",enabled).putInt("leaveSeconds",seconds).putBoolean("endSharingOnExit",value.has("endSharingOnExit")?value.getBoolean("endSharingOnExit"):endSharing()).putStringSet("packages",selected).commit())throw new IllegalArgumentException("自动一起看设置保存失败");
    }
}

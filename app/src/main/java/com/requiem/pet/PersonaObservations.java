package com.requiem.pet;

import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.os.*;
import org.json.*;
import java.util.*;

/** Optional, permission-checked observation inputs for the existing daily model only. */
final class PersonaObservations {
    static boolean usageAllowed(Context context){
        AppOpsManager ops=context.getSystemService(AppOpsManager.class);
        int mode=Build.VERSION.SDK_INT>=29
            ?ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),context.getPackageName())
            :ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),context.getPackageName());
        return mode==AppOpsManager.MODE_ALLOWED;
    }
    static JSONObject permissions(Context context){
        return JsonData.object("usage",usageAllowed(context),"screen",ScreenService.active,"vision",AiController.get(context).settings.vision(),
            "alarms","本应用闹铃和系统下一次闹铃");
    }
    static String collect(Context context,PersonaBook persona,JSONArray sources,boolean vision){
        long now=System.currentTimeMillis();
        if(persona.root.optBoolean("useUsage")&&usageAllowed(context))try{
            UsageStatsManager manager=context.getSystemService(UsageStatsManager.class);
            Map<String,UsageStats> all=manager==null?null:manager.queryAndAggregateUsageStats(now-24*3600000L,now);
            List<UsageStats> rows=all==null?new ArrayList<>():new ArrayList<>(all.values());
            rows.sort(Comparator.comparingLong(UsageStats::getTotalTimeInForeground).reversed());
            JSONArray top=new JSONArray();
            for(UsageStats row:rows){
                if(top.length()>=8)break;
                if(row.getTotalTimeInForeground()<=0||row.getPackageName().equals(context.getPackageName()))continue;
                String label=row.getPackageName();
                try{label=context.getPackageManager().getApplicationLabel(context.getPackageManager().getApplicationInfo(row.getPackageName(),0)).toString();}
                catch(android.content.pm.PackageManager.NameNotFoundException unavailable){}
                top.put(JsonData.object("app",label,"foregroundMinutes",row.getTotalTimeInForeground()/60000,"lastUsedAt",row.getLastTimeUsed()));
            }
            sources.put(JsonData.object("kind","usage","id","usage-day","text","系统最近一天聚合使用统计，统计桶可能跨越查询起点："+top,"time",now));
        }catch(SecurityException revoked){/* A grant can be revoked between the app-op check and query. */}
        if(persona.root.optBoolean("useAlarms")){
            JSONArray alarms=new JSONArray();
            AlarmManager.AlarmClockInfo next=context.getSystemService(AlarmManager.class).getNextAlarmClock();
            if(next!=null)alarms.put(JsonData.object("source","系统下一次闹铃","at",next.getTriggerTime()));
            JSONArray saved=ReminderStore.snapshot(context).optJSONArray("items");
            for(int i=0;saved!=null&&i<saved.length()&&alarms.length()<10;i++){
                JSONObject row=saved.optJSONObject(i);
                if(row!=null&&row.optString("kind").equals("alarm")&&!row.optBoolean("done"))
                    alarms.put(JsonData.object("source","本应用闹铃","at",row.optLong("due")));
            }
            sources.put(JsonData.object("kind","alarm","id","alarm-times","text","系统公开的下一次闹铃和本应用闹铃时间："+alarms,"time",now));
        }
        if(persona.root.optBoolean("useScreen")&&vision&&ScreenService.active
            &&context.getSystemService(PowerManager.class).isInteractive()
            &&!context.getSystemService(KeyguardManager.class).isKeyguardLocked()){
            ScreenService.Frame frame=ScreenService.sharedFrame(false);
            if(frame!=null){
                sources.put(JsonData.object("kind","screen","id","screen-now","text","用户已授权的本次屏幕画面，仅代表所读取的场景，本次读取时间 "+now,"time",now));
                return frame.image;
            }
        }
        return null;
    }
    static String fingerprint(JSONArray sources,String image){
        JSONArray observations=new JSONArray();
        for(int i=0;i<sources.length();i++){
            JSONObject row=sources.optJSONObject(i);
            if(row.optString("kind").equals("usage")||row.optString("kind").equals("alarm"))
                observations.put(JsonData.object("kind",row.optString("kind"),"text",row.optString("text")));
        }
        return AutomationState.hash(observations.toString()+(image==null?"":AutomationState.hash(image)));
    }
    static JSONObject budgetRequest(JSONObject original)throws Exception{
        JSONObject copy=new JSONObject(original.toString());
        JSONArray messages=copy.optJSONArray("messages");
        for(int i=0;messages!=null&&i<messages.length();i++){
            JSONArray parts=messages.optJSONObject(i).optJSONArray("content");
            if(parts==null)continue;
            for(int n=0;n<parts.length();n++){
                JSONObject part=parts.optJSONObject(n);
                if(part!=null&&part.optString("type").equals("image_url"))part.put("image_url",JsonData.object("url","authorized-image"));
            }
        }
        return copy;
    }
}

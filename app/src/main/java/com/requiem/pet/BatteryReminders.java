package com.requiem.pet;
import android.content.*;
import android.os.*;
import org.json.*;

/** Dynamic battery broadcast only, while the user-started pet service is alive. */
final class BatteryReminders {
    private final Context context;private final SharedPreferences prefs;private final BatteryReminderPolicy policy;
    private String saved;private int percent=-1,configuredThreshold;private boolean connected,complete,registered;
    private final BroadcastReceiver receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent intent){read(intent);}};
    BatteryReminders(Context c){context=c;prefs=c.getSharedPreferences("battery-reminders",0);saved=prefs.getString("cycle","{}");policy=new BatteryReminderPolicy(saved);configuredThreshold=threshold();}
    private boolean on(String key){return prefs.getBoolean(key,true);}
    private int threshold(){return prefs.getInt("threshold",20);}
    void start(){if(registered)return;try{IntentFilter filter=new IntentFilter(Intent.ACTION_BATTERY_CHANGED);Intent initial=Build.VERSION.SDK_INT>=33?context.registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED):context.registerReceiver(receiver,filter);registered=true;prefs.edit().remove("status").apply();if(initial!=null)read(initial);}catch(RuntimeException unavailable){prefs.edit().putString("status","系统电量监听暂不可用，可重启桌宠后重试").apply();}}
    void close(){if(registered){try{context.unregisterReceiver(receiver);}catch(IllegalArgumentException ignored){}registered=false;}policy.clearPending();}
    void settingsChanged(){policy.clearPending();if(configuredThreshold!=threshold()){configuredThreshold=threshold();policy.thresholdChanged(percent,connected,configuredThreshold);saved=policy.encode();prefs.edit().putString("cycle",saved).apply();}}
    private void read(Intent intent){
        if(intent==null)return;int level=intent.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=intent.getIntExtra(BatteryManager.EXTRA_SCALE,-1);if(level<0||scale<=0){policy.clearPending();return;}
        percent=Math.max(0,Math.min(100,Math.round(level*100f/scale)));connected=intent.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0;complete=intent.getIntExtra(BatteryManager.EXTRA_STATUS,-1)==BatteryManager.BATTERY_STATUS_FULL;
        policy.observe(percent,connected,complete,threshold(),SystemClock.elapsedRealtime(),on("enabled")&&on("plug"),on("enabled")&&on("full"),on("enabled")&&on("low"));
        String state=policy.encode();if(!state.equals(saved)){saved=state;prefs.edit().putString("cycle",state).apply();}
    }
    void pulse(boolean allowed){if(!on("enabled")){policy.clearPending();return;}BatteryReminderPolicy.Event event=policy.take(SystemClock.elapsedRealtime(),allowed,threshold(),on("plug"),on("full"),on("low"));if(event!=BatteryReminderPolicy.Event.NONE){String text=policy.text(event);boolean shown=PetService.batteryNotice(text);boolean notified=AiController.get(context).postProactiveNotification("battery","充电提醒",text,false);if(shown||notified)prefs.edit().putString("last",text).apply();}}
    static JSONObject snapshot(Context c){SharedPreferences p=c.getSharedPreferences("battery-reminders",0);return JsonData.object("enabled",p.getBoolean("enabled",true),"plug",p.getBoolean("plug",true),"full",p.getBoolean("full",true),"low",p.getBoolean("low",true),"threshold",p.getInt("threshold",20),"last",p.getString("last",""),"status",p.getString("status",""));}
    static void configure(Context c,JSONObject value)throws Exception{Object raw=value.get("threshold");if(!(raw instanceof Number)||((Number)raw).doubleValue()!=((Number)raw).intValue()||((Number)raw).intValue()<5||((Number)raw).intValue()>50)throw new IllegalArgumentException("低电量阈值需为5–50的整数");
        if(!c.getSharedPreferences("battery-reminders",0).edit().putBoolean("enabled",value.getBoolean("enabled")).putBoolean("plug",value.getBoolean("plug")).putBoolean("full",value.getBoolean("full")).putBoolean("low",value.getBoolean("low")).putInt("threshold",((Number)raw).intValue()).commit())throw new IllegalArgumentException("充电提醒保存失败");}
}

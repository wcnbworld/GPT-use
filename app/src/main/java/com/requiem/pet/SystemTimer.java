package com.requiem.pet;

import android.app.Activity;
import android.content.Intent;
import android.provider.AlarmClock;

/** Clock app owns its timers; we cannot silently query or cancel a particular external timer. */
final class SystemTimer {
    private static android.content.SharedPreferences prefs(Activity a){return a.getSharedPreferences("timer_backend",Activity.MODE_PRIVATE);}
    static boolean external(android.content.Context c){return c.getSharedPreferences("timer_backend",0).getBoolean("external",false);}
    static void local(android.content.Context c){c.getSharedPreferences("timer_backend",0).edit().putBoolean("external",false).apply();}
    static String apply(Activity activity,TimerCommand command,boolean preferSystem){
        if(command.kind.equals("silence")){ReminderStore.silence(activity);return PetTimer.apply(activity,command);}
        if(!command.kind.equals("start") && external(activity)){
            if(command.kind.equals("remaining"))return "此计时由系统时钟管理，请在陪伴页面打开系统时钟查看";
            String error=open(activity);
            return error.isEmpty()?"请在系统时钟停止对应倒计时":"请手动打开系统时钟停止倒计时";
        }
        if(command.kind.equals("start") && preferSystem){
            Intent intent=new Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH,(int)((command.millis+999)/1000))
                .putExtra(AlarmClock.EXTRA_MESSAGE,"桌宠倒计时")
                .putExtra(AlarmClock.EXTRA_SKIP_UI,true);
            boolean launched=false;
            try{activity.startActivity(intent);launched=true;}
            catch(android.content.ActivityNotFoundException|SecurityException failure){/* Local fallback below. */}
            if(launched){
                PetTimer.apply(activity,TimerCommand.parse("取消倒计时"));
                prefs(activity).edit().putBoolean("external",true).apply();
                return "已请求系统时钟启动"+TimerCommand.duration(command.millis)+"倒计时，到时由系统响铃";
            }
        }
        if(command.kind.equals("start"))local(activity);
        String result=PetTimer.apply(activity,command);
        return command.kind.equals("start")&&preferSystem?"系统时钟不可用，"+result+"（陪伴页面可查看）":result;
    }
    static String open(Activity activity){
        try{activity.startActivity(new Intent(AlarmClock.ACTION_SHOW_TIMERS));return "";}
        catch(android.content.ActivityNotFoundException|SecurityException failure){return "此手机未提供系统倒计时入口，可在陪伴页面选择软件计时";}
    }
}

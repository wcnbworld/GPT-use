package com.requiem.pet;

import android.app.*;
import android.content.*;
import android.os.*;
import org.json.JSONObject;

/** One persisted countdown. Handler while alive, system alarm fallback after process loss. */
final class PetTimer {
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static Runnable tick;
    private static final int RUNNING_NOTICE=724;
    static final String CANCEL="com.requiem.pet.CANCEL_TIMER";
    private static int boot(Context c){return android.provider.Settings.Global.getInt(c.getContentResolver(),android.provider.Settings.Global.BOOT_COUNT,-1);}
    private static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("countdown",Context.MODE_PRIVATE);}
    private static PendingIntent alarm(Context c,long id){return PendingIntent.getBroadcast(c,720,new Intent(c,TimerReceiver.class).putExtra("id",id),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    static synchronized String apply(Context context,TimerCommand command){
        Context c=context.getApplicationContext();
        if(command.kind.equals("silence")){silence(c);return "已停止软件计时铃声";}
        long due=prefs(c).getLong("due",0);
        if(command.kind.equals("remaining"))return due==0?"目前没有倒计时": "倒计时还剩"+TimerCommand.duration(Math.max(0,due-SystemClock.elapsedRealtime()));
        if(command.kind.equals("cancel")){stop(c);silence(c);return due==0?"目前没有倒计时":"已取消倒计时";}
        stop(c);silence(c);
        long id=prefs(c).getLong("id",0)+1,deadline=SystemClock.elapsedRealtime()+command.millis;
        AlarmManager manager=c.getSystemService(AlarmManager.class);
        try{
            PendingIntent pending=alarm(c,id);
            if(Build.VERSION.SDK_INT<31||manager.canScheduleExactAlarms())manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,deadline,pending);
            else manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,deadline,pending);
        }catch(RuntimeException failure){throw new IllegalArgumentException("系统未能设置倒计时，请重试");}
        if(!prefs(c).edit().putLong("id",id).putLong("due",deadline).putInt("boot",boot(c)).commit()){manager.cancel(alarm(c,id));throw new IllegalArgumentException("倒计时保存失败，请重试");}
        scheduleTick(c,id,deadline);showRunning(c,deadline,id);
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        String message="已启动"+TimerCommand.duration(command.millis)+"倒计时";
        NotificationChannel progress=nm.getNotificationChannel("pet_timer_running");
        if(!nm.areNotificationsEnabled()||progress!=null&&progress.getImportance()==NotificationManager.IMPORTANCE_NONE)message+="；请开启倒计时通知以查看剩余时间和接收到时提醒";
        return message;
    }
    private static void scheduleTick(Context c,long id,long deadline){
        if(tick!=null)main.removeCallbacks(tick);
        tick=new Runnable(){public void run(){synchronized(PetTimer.class){
            if(!CountdownNotice.same(prefs(c).getLong("id",0),id,prefs(c).getLong("due",0)))return;
            long left=deadline-SystemClock.elapsedRealtime();if(left<=0)fire(c,id);else main.postDelayed(this,Math.min(left,1000));
        }}};main.postDelayed(tick,Math.min(Math.max(1,deadline-SystemClock.elapsedRealtime()),1000));
    }
    private static void showRunning(Context c,long deadline,long id){
        CountdownNotice state=CountdownNotice.at(deadline,SystemClock.elapsedRealtime(),System.currentTimeMillis());if(!state.running)return;
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel("pet_timer_running","倒计时进度",NotificationManager.IMPORTANCE_LOW);channel.setSound(null,null);channel.enableVibration(false);channel.setShowBadge(false);nm.createNotificationChannel(channel);
        PendingIntent open=PendingIntent.getActivity(c,724,new Intent(c,MainActivity.class).putExtra("openClock",true),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Intent cancelIntent=new Intent(c,TimerReceiver.class).setAction(CANCEL).setData(android.net.Uri.parse("pet-timer-cancel:"+id)).putExtra("id",id);
        PendingIntent cancel=PendingIntent.getBroadcast(c,725,cancelIntent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification notice=new Notification.Builder(c,"pet_timer_running").setSmallIcon(R.drawable.ic_pet).setContentTitle("桌宠倒计时 · 剩余时间").setContentText("倒计时进行中").setWhen(state.when).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true).setOngoing(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_PROGRESS).setVisibility(Notification.VISIBILITY_PUBLIC).setContentIntent(open).addAction(new Notification.Action.Builder(null,"取消计时",cancel).build()).build();
        try{nm.notify(RUNNING_NOTICE,notice);}catch(SecurityException denied){}
    }
    static synchronized void restore(Context context){
        Context c=context.getApplicationContext();long due=prefs(c).getLong("due",0),id=prefs(c).getLong("id",0);
        if(due==0)return;
        if(!CountdownNotice.sameBoot(prefs(c).getInt("boot",-1),boot(c))){stop(c);return;}
        if(due<=SystemClock.elapsedRealtime()){fire(c,id);return;}
        scheduleTick(c,id,due);showRunning(c,due,id);
    }
    static synchronized void cancel(Context c,long id){if(CountdownNotice.same(prefs(c).getLong("id",0),id,prefs(c).getLong("due",0)))stop(c);}
    static void silence(Context c){TimerSound.stopOwner("timer");c.getSystemService(NotificationManager.class).cancel(720);}
    static JSONObject snapshot(Context c){
        boolean external=SystemTimer.external(c);long due=prefs(c).getLong("due",0);
        return JsonData.object("external",external,"running",!external&&due>SystemClock.elapsedRealtime(),"remaining",external?0:Math.max(0,due-SystemClock.elapsedRealtime()),"ringing",TimerSound.active());
    }
    private static void stop(Context c){
        c.getSystemService(NotificationManager.class).cancel(RUNNING_NOTICE);
        if(tick!=null){main.removeCallbacks(tick);tick=null;}
        c.getSystemService(AlarmManager.class).cancel(alarm(c,prefs(c).getLong("id",0)));
        prefs(c).edit().putLong("due",0).commit();
    }
    static synchronized void fire(Context c,long id){
        if(prefs(c).getLong("id",0)!=id||prefs(c).getLong("due",0)==0)return;
        stop(c);
        String text="倒计时结束，时间到了！";
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel("pet_timer_alarm","倒计时响铃",NotificationManager.IMPORTANCE_HIGH);
        channel.setSound(null,null);nm.createNotificationChannel(channel);
        PendingIntent open=PendingIntent.getActivity(c,721,new Intent(c,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        TimerSound.start(c);
        PendingIntent stopSound=PendingIntent.getBroadcast(c,722,new Intent(c,TimerReceiver.class).setAction("com.requiem.pet.STOP_TIMER_SOUND"),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        try{nm.notify(720,new Notification.Builder(c,"pet_timer_alarm").setSmallIcon(com.requiem.pet.R.drawable.ic_pet).setContentTitle("桌宠倒计时").setContentText(text).setCategory(Notification.CATEGORY_ALARM).setContentIntent(open).setDeleteIntent(stopSound).addAction(new Notification.Action.Builder(null,"停止铃声",stopSound).build()).setAutoCancel(true).build());}catch(SecurityException ignored){}
        PetService.alarmNotice(text,"timer");
        android.widget.Toast.makeText(c,text,android.widget.Toast.LENGTH_LONG).show();
    }
}

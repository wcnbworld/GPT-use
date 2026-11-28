package com.requiem.pet;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.*;

/** A reminder rings independently of notification-channel sound, for at most one minute. */
public final class ReminderSoundService extends Service {
    private static ReminderSoundService current;
    private final Handler main=new Handler(Looper.getMainLooper());
    private String id="";
    private boolean fallbackSound;
    static void ring(Context c,String id,String text,boolean alarm){
        try{c.startForegroundService(new Intent(c,ReminderSoundService.class).putExtra("id",id).putExtra("text",text).putExtra("alarm",alarm));}
        catch(RuntimeException restricted){TimerSound.start(c,"reminder:"+id);}
    }
    static void silence(Context c,String id){
        if(current!=null&&(id==null||id.equals(current.id)))c.stopService(new Intent(c,ReminderSoundService.class));
        if(id==null)TimerSound.stop();else TimerSound.stopOwner("reminder:"+id);
    }
    @Override public void onCreate(){super.onCreate();current=this;}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null){stopSelf();return START_NOT_STICKY;}
        id=intent.getStringExtra("id");if(id==null||id.isEmpty()){stopSelf();return START_NOT_STICKY;}
        NotificationManager nm=getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel("pet_reminder_playback","提醒正在响铃",NotificationManager.IMPORTANCE_LOW);channel.setSound(null,null);nm.createNotificationChannel(channel);
        PendingIntent stop=PendingIntent.getBroadcast(this,733,new Intent(this,ReminderReceiver.class).setAction("com.requiem.pet.STOP_REMINDER_SOUND").setData(Uri.parse("pet-reminder-stop:"+id)).putExtra("id",id),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Intent openIntent=new Intent(this,MainActivity.class).putExtra(intent.getBooleanExtra("alarm",false)?"openClock":"openNotes",true);
        PendingIntent open=PendingIntent.getActivity(this,734,openIntent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification notification=new Notification.Builder(this,"pet_reminder_playback").setSmallIcon(R.drawable.ic_pet).setContentTitle("桌宠提醒正在响铃").setContentText(intent.getStringExtra("text")).setCategory(Notification.CATEGORY_ALARM).setContentIntent(open).setOngoing(true).addAction(new Notification.Action.Builder(null,"停止铃声",stop).build()).build();
        try{
            if(Build.VERSION.SDK_INT>=29)startForeground(733,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);else startForeground(733,notification);
            TimerSound.start(this,"reminder:"+id);main.removeCallbacksAndMessages(null);main.postDelayed(()->stopSelf(),60000);
        }catch(RuntimeException failure){fallbackSound=true;TimerSound.start(this,"reminder:"+id);stopSelf();}
        return START_NOT_STICKY;
    }
    @Override public void onDestroy(){main.removeCallbacksAndMessages(null);if(!fallbackSound)TimerSound.stopOwner("reminder:"+id);if(current==this)current=null;stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}

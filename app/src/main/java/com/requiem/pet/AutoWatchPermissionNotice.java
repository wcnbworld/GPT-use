package com.requiem.pet;
import android.app.*;
import android.content.*;
/** User-tapped fallback when an OEM blocks background consent activities. Contains no screen content. */
final class AutoWatchPermissionNotice {
    private static final int ID=72;
    private static boolean posted;
    static boolean show(Context context,String pkg,int attempt){
        try{NotificationManager manager=context.getSystemService(NotificationManager.class);if(!manager.areNotificationsEnabled())return false;
            manager.createNotificationChannel(new NotificationChannel("auto-watch-permission","一起看授权",NotificationManager.IMPORTANCE_LOW));
            if(manager.getNotificationChannel("auto-watch-permission").getImportance()==NotificationManager.IMPORTANCE_NONE)return false;
            Intent intent=new Intent(context,ScreenShareActivity.class).putExtra("autoWatchPackage",pkg).putExtra("autoWatchAttempt",attempt).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent open=PendingIntent.getActivity(context,72,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            String label=pkg;try{label=context.getPackageManager().getApplicationLabel(context.getPackageManager().getApplicationInfo(pkg,0)).toString();}catch(Exception ignored){}
            if(label.length()>60)label=label.substring(0,60);
            Notification notice=new Notification.Builder(context,"auto-watch-permission").setSmallIcon(R.drawable.ic_pet).setContentTitle("点击授权自动一起看").setContentText("已检测到"+label+"，点击开启屏幕读取").setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true).setTimeoutAfter(120000).build();manager.notify(ID,notice);posted=true;return true;
        }catch(RuntimeException unavailable){return false;}
    }
    static void cancel(Context context){if(!posted)return;try{context.getSystemService(NotificationManager.class).cancel(ID);posted=false;}catch(RuntimeException ignored){}}
}

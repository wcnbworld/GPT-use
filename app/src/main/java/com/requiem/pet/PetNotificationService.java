package com.requiem.pet;
import android.app.Notification;
import android.service.notification.*;
import android.os.*;

/** Explicitly enabled notification access; no notification actions are ever executed. */
public final class PetNotificationService extends NotificationListenerService {
    @Override public void onListenerConnected(){NotificationForwarder.listenerConnected(this);}
    @Override public void onListenerDisconnected(){NotificationForwarder.connected=false;NotificationForwarder.status="系统通知服务暂未连接，设置保留";}
    @Override public void onNotificationPosted(StatusBarNotification item){
        try{
            Notification n=item.getNotification();
            if(!NotificationForwarder.accepts(this,item.getPackageName(),n.flags,n.visibility))return;
            boolean awake=((PowerManager)getSystemService(POWER_SERVICE)).isInteractive()&&!((android.app.KeyguardManager)getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked();
            if(!awake){NotificationForwarder.status="锁屏时不转述通知";return;}
            CharSequence title=n.extras.getCharSequence(Notification.EXTRA_TITLE),body=n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
            if(body==null||body.length()==0)body=n.extras.getCharSequence(Notification.EXTRA_TEXT);
            NotificationForwarder.receive(this,item.getKey(),item.getPackageName(),title==null?"":title.toString(),body==null?"":body.toString());
        }catch(RuntimeException unavailable){NotificationForwarder.status="本次通知无法读取，其他功能不受影响";}
    }
    @Override public void onDestroy(){NotificationForwarder.connected=false;super.onDestroy();}
}

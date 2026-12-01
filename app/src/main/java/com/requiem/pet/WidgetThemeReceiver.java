package com.requiem.pet;
import android.app.*;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.os.Build;
import java.time.ZoneId;
/** Two non-wakeup alarms per day, and immediate reevaluation after clock/timezone changes. */
public final class WidgetThemeReceiver extends BroadcastReceiver {
 private static final String CHANGE="com.requiem.pet.WIDGET_THEME_CHANGE";
 private static PendingIntent alarm(Context c){return PendingIntent.getBroadcast(c,920,new Intent(c,WidgetThemeReceiver.class).setAction(CHANGE),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
 static void cancel(Context c){try{c.getSystemService(AlarmManager.class).cancel(alarm(c));}catch(RuntimeException ignored){}}
 static void schedule(Context c){
  try{if(AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c,PetWidgetProvider.class)).length==0&&!PetFullWidgetProvider.hasWidgets(c)){cancel(c);return;}
   AlarmManager manager=c.getSystemService(AlarmManager.class);long next=WidgetTheme.nextChange(System.currentTimeMillis(),ZoneId.systemDefault());PendingIntent pending=alarm(c);
   if(Build.VERSION.SDK_INT<31||manager.canScheduleExactAlarms())try{manager.setExact(AlarmManager.RTC,next,pending);return;}catch(SecurityException denied){}
   manager.set(AlarmManager.RTC,next,pending);
  }catch(RuntimeException ignored){/* Reevaluate again on the next launcher or app update. */}
 }
 @Override public void onReceive(Context c,Intent intent){String action=intent.getAction();if(CHANGE.equals(action)||Intent.ACTION_TIME_CHANGED.equals(action)||Intent.ACTION_TIMEZONE_CHANGED.equals(action)||Intent.ACTION_BOOT_COMPLETED.equals(action)){PetWidgetProvider.refresh(c);schedule(c);}}
}

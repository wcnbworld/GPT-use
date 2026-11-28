package com.requiem.pet;

import android.content.*;

/** Re-anchor maintenance after wall-clock or time-zone changes without starting a foreground service. */
public final class MemoryAutomationReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(intent==null||intent.getAction()==null||!java.util.Arrays.asList(
            Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_TIME_CHANGED,Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED).contains(intent.getAction()))return;
        try(CloudArchive archive=new CloudArchive(context)){
            AutomationState state=new AutomationState(archive.automationState());
            MemoryAutomationJob.schedule(context,state.config());
        }catch(RuntimeException ignored){/* The database remains available for explicit recovery on app startup. */}
    }
}

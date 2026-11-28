package com.requiem.pet;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
public final class TimerReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        String action=intent.getAction();
        if(PetTimer.CANCEL.equals(action))PetTimer.cancel(context,intent.getLongExtra("id",-1));
        else if("com.requiem.pet.STOP_TIMER_SOUND".equals(action))PetTimer.silence(context);
        else if(Intent.ACTION_BOOT_COMPLETED.equals(action)||Intent.ACTION_TIME_CHANGED.equals(action))PetTimer.restore(context);
        else PetTimer.fire(context,intent.getLongExtra("id",-1));
    }
}

package com.requiem.pet;
import android.content.*;
public final class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent intent){
        try{
            if("com.requiem.pet.STOP_REMINDER_SOUND".equals(intent.getAction())){String id=intent.getStringExtra("id");if(id!=null){ReminderStore.stopRinging(c,id);}return;}
            if("com.requiem.pet.TODO_DONE".equals(intent.getAction())){ReminderStore.completeTodo(c,intent.getStringExtra("id"));return;}
            if("com.requiem.pet.TODO_LATER".equals(intent.getAction())){ReminderStore.snoozeTodo(c,intent.getStringExtra("id"));return;}
            if("com.requiem.pet.REMIND".equals(intent.getAction()))ReminderStore.fire(c,intent.getStringExtra("id"));
            else ReminderStore.restore(c);
        }catch(IllegalArgumentException failure){/* Preserve corrupt data; the UI reports the error. */}
    }
}

package com.requiem.pet;
import android.content.*;
import android.app.PendingIntent;
import android.widget.RemoteViews;
import android.widget.Toast;

/** Explicit immutable PendingIntent only; never opens the main activity. */
public final class ApiSchemeReceiver extends BroadcastReceiver {
    private static final String TOGGLE="com.requiem.pet.API_SCHEME_TOGGLE";
    @Override public void onReceive(Context context,Intent intent){
        if(!TOGGLE.equals(intent.getAction()))return;
        String error=AiController.get(context).apiSchemeChange(JsonData.object("operation","toggle"));
        Toast.makeText(context,error.isEmpty()?new ApiSchemeStore(context).widgetLabel():error,Toast.LENGTH_SHORT).show();
    }
    static void bind(Context context,RemoteViews view,int button){
        String label=new ApiSchemeStore(context).widgetLabel();view.setTextViewText(button,label);
        view.setContentDescription(button,label+"，点击切换接口方案");
        Intent intent=new Intent(context,ApiSchemeReceiver.class).setAction(TOGGLE);
        view.setOnClickPendingIntent(button,PendingIntent.getBroadcast(context,9201,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
    }
}

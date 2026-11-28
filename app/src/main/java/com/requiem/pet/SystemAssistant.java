package com.requiem.pet;
import android.app.role.RoleManager;
import android.content.*;
import android.os.Build;
import android.provider.Settings;
import org.json.JSONObject;
/** Read only our own selection state. Role assignment always belongs to the system confirmation UI. */
final class SystemAssistant {
    static JSONObject snapshot(Context context){
        try{
            boolean available=false,selected=false;
            if(Build.VERSION.SDK_INT>=29){RoleManager roles=context.getSystemService(RoleManager.class);available=roles!=null&&roles.isRoleAvailable(RoleManager.ROLE_ASSISTANT);selected=available&&roles.isRoleHeld(RoleManager.ROLE_ASSISTANT);}
            if(!selected){String saved=Settings.Secure.getString(context.getContentResolver(),"assistant");ComponentName component=saved==null?null:ComponentName.unflattenFromString(saved);selected=component!=null&&context.getPackageName().equals(component.getPackageName());}
            return JsonData.object("verified",true,"selected",selected,"roleAvailable",available,"status",selected?"桌宠软件已设为系统默认助理；请将指纹键轻拍两下设为语音助手并测试":"尚未将桌宠软件设为系统默认助理");
        }catch(RuntimeException unavailable){return JsonData.object("verified",false,"selected",false,"roleAvailable",false,"status","暂时无法读取默认助理状态，请在系统设置中确认");}
    }
    static Intent request(Context context){
        // ASSISTANT is non-requestable in Android roles.xml. Role availability does not mean
        // createRequestRoleIntent is supported; always let the user choose in Settings.
        return new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS);
    }
}

package com.requiem.pet;

import android.os.Build;
import android.view.WindowManager;
import java.lang.reflect.Field;

/** Pet movement is animated by the app; system window movement must follow immediately. */
final class WindowMovePolicy {
    private static Field privateFlags;
    private static boolean resolved;
    static String apply(WindowManager.LayoutParams params){
        if(Build.VERSION.SDK_INT>=34){
            params.setCanPlayMoveAnimation(false);
            return "public";
        }
        try{
            if(!resolved){
                resolved=true;
                privateFlags=WindowManager.LayoutParams.class.getField("privateFlags");
            }
            if(privateFlags==null)return "unavailable";
            privateFlags.setInt(params,privateFlags.getInt(params)|(1<<6));
            return "legacy";
        }catch(ReflectiveOperationException|RuntimeException unavailable){
            privateFlags=null;
            return "unavailable";
        }
    }
}

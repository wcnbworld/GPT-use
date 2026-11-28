package com.requiem.pet;

import android.app.*;
import android.content.*;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

/** Explicit user shortcut entry. Accepts no chat text, files, URLs or phone-operation commands. */
public final class ChatShortcutActivity extends Activity {
    static final String ACTION="com.requiem.pet.action.OPEN_FLOATING_CHAT";
    private boolean launched;
    static Intent launchIntent(Context context){return new Intent(context,ChatShortcutActivity.class).setAction(ACTION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        if(Intent.ACTION_CREATE_SHORTCUT.equals(getIntent().getAction())){
            Intent result=new Intent();result.putExtra(Intent.EXTRA_SHORTCUT_INTENT,launchIntent(this));result.putExtra(Intent.EXTRA_SHORTCUT_NAME,"打开悬浮聊天");
            result.putExtra(Intent.EXTRA_SHORTCUT_ICON_RESOURCE,Intent.ShortcutIconResource.fromContext(this,R.mipmap.ic_launcher));setResult(RESULT_OK,result);finish();
        }
    }
    @Override protected void onResume(){super.onResume();if(!isFinishing()&&!launched){launched=true;getWindow().getDecorView().post(this::openChat);}}
    private void openChat(){
        if(isFinishing())return;
        if(getSystemService(KeyguardManager.class).isKeyguardLocked()){Toast.makeText(this,"请先解锁手机再打开聊天",Toast.LENGTH_SHORT).show();finish();return;}
        if(!Settings.canDrawOverlays(this)){fallback("请先在软件中允许悬浮窗；已打开软件内聊天");return;}
        try{startForegroundService(new Intent(this,PetService.class).setAction(ACTION));finish();}
        catch(RuntimeException blocked){fallback("系统未允许打开悬浮聊天，已打开软件内聊天");}
    }
    private void fallback(String reason){Toast.makeText(this,reason,Toast.LENGTH_LONG).show();try{startActivity(new Intent(this,MainActivity.class).putExtra("openChat",true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));}catch(RuntimeException ignored){}finish();}
}

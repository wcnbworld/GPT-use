package com.requiem.pet;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.*;
import android.os.Build;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

/** Starts only after the user clicks the together-watch button; no main-screen navigation. */
public final class TogetherWatchActivity extends Activity {
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        TextView status=new TextView(this);status.setText("准备一起看…");status.setPadding(32,24,32,24);setContentView(status);
        if(state!=null)return;
        AiController ai=AiController.get(this);
        if(!ai.watchSettings.ready()){notice("请先在一起看接口设置保存 API Key");return;}
        if(!ai.watchSettings.vision()){notice("请为一起看选择支持图片的模型并开启图片支持");return;}
        if(ai.watchScreenshot()){String error=ai.startTogether();notice(error.isEmpty()?"截屏一起看已开启":error);return;}
        if(ScreenService.active){String error=ai.startTogether();notice(error.isEmpty()?"一起看已开启":error);return;}
        try{
            MediaProjectionManager manager=getSystemService(MediaProjectionManager.class);
            Intent permission=Build.VERSION.SDK_INT>=34?manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()):manager.createScreenCaptureIntent();
            startActivityForResult(permission,30);
        }catch(RuntimeException failure){notice("系统无法开启画面读取，请稍后重试");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=30)return;
        if(AiController.get(this).watchScreenshot()){notice("取图方式已改为截屏，请重新开启一起看");return;}
        if(result==RESULT_OK&&data!=null){
            try{startForegroundService(new Intent(this,ScreenService.class).putExtra("permission",data).putExtra("together",true));finish();}
            catch(RuntimeException failure){notice("一起看启动失败，请重新授权");}
        }else notice("未授权画面读取，一起看未开启");
    }
    private void notice(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();finish();}
}

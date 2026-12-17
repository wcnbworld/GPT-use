package com.requiem.pet;
import android.app.Activity;
import android.content.*;
import android.media.projection.*;
import android.os.*;
import android.widget.Toast;
/** Explicit checkbox-initiated projection permission. No capture upload or automatic sending. */
public final class ScreenShareActivity extends Activity {
    private boolean quickAllowed;
    static boolean launchForQuickAsk(Context context,String token){try{context.startActivity(new Intent(context,ScreenShareActivity.class).putExtra("quickAskToken",token).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));return true;}catch(RuntimeException failure){Toast.makeText(context,"系统未能打开授权，请到桌宠首页开启屏幕读取",Toast.LENGTH_LONG).show();return false;}}
    static void launch(Context context){try{context.startActivity(new Intent(context,ScreenShareActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP));}catch(RuntimeException unavailable){Toast.makeText(context,"请到桌宠首页开启屏幕读取",Toast.LENGTH_LONG).show();}}
    static void launchForAuto(Context context,String pkg,int attempt){try{context.startActivity(new Intent(context,ScreenShareActivity.class).putExtra("autoWatchPackage",pkg).putExtra("autoWatchAttempt",attempt).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP));}catch(RuntimeException unavailable){Toast.makeText(context,"系统限制自动弹出授权，请到桌宠首页开启屏幕读取",Toast.LENGTH_LONG).show();}}
    static void launchForGameTr(Context context,String pkg,int token){try{context.startActivity(new Intent(context,ScreenShareActivity.class).putExtra("gameTrToken",token).putExtra("gameTrPackage",pkg==null?"":pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP));}catch(RuntimeException unavailable){AiController.get(context).cancelGameShare(token);Toast.makeText(context,"请到桌宠首页开启屏幕读取以启用 GAME TR",Toast.LENGTH_LONG).show();}}
    private int token(){return getIntent().getIntExtra("gameTrToken",0);}
    private boolean reuse(){
        if(!ScreenService.active) return false;
        if(token()!=0) AiController.get(this).beginSharedGame(token(),getIntent().getStringExtra("gameTrPackage"));
        quickAllowed=true;
        finish();
        return true;
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(getIntent().hasExtra("autoWatchPackage"))AiController.get(this).autoWatchPermissionOpened(getIntent().getIntExtra("autoWatchAttempt",-1));
        if(reuse())return;
        if(state!=null)return;
        AiController ai=AiController.get(this);
        if(getIntent().hasExtra("autoWatchPackage")&&!ai.autoWatchPermissionAllowed(getIntent().getStringExtra("autoWatchPackage"))){finish();return;}
        if(OutsideCameraActivity.isActive()||ai.cloudAuthUi()){notice("请先退出看看外面或完成登录授权，再附带手机画面");return;}
        if(!getIntent().hasExtra("gameTrPackage")&&(getIntent().hasExtra("quickAskToken")?!ai.quickScreenReason().isEmpty():!(getIntent().hasExtra("autoWatchPackage")||ai.togetherActive()?ai.watchSettings:ai.settings).vision())){notice("请先在当前模式的接口中开启图片输入支持");return;}
        try{MediaProjectionManager manager=getSystemService(MediaProjectionManager.class);Intent request=Build.VERSION.SDK_INT>=34 && token()==0?manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()):manager.createScreenCaptureIntent();startActivityForResult(request,30);}
        catch(RuntimeException unavailable){notice("当前系统无法开启画面读取，请稍后重试");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(request!=30)return;
        if(result!=RESULT_OK||data==null){if(token()!=0){notice("未开启共享，可在 GAME TR 中选用无障碍截屏");return;}notice(getIntent().hasExtra("autoWatchPackage")?"未授权屏幕读取，本次不自动开启一起看":"未授权读取；输入已保留，没有发送截图");return;}
        if(getIntent().hasExtra("autoWatchPackage")&&!AiController.get(this).autoWatchPermissionAllowed(getIntent().getStringExtra("autoWatchPackage"))){finish();return;}
        if(reuse())return;
        if(token()!=0 && !AiController.get(this).pendingGameShare(token())){finish();return;}
        try{
            startForegroundService(new Intent(this,ScreenService.class).putExtra("permission",data)
                .putExtra("gameTrToken",token()).putExtra("gameTrPackage",getIntent().getStringExtra("gameTrPackage")));
            quickAllowed=true;
            finish();
        }
        catch(RuntimeException unavailable){notice("屏幕读取启动失败，请重新授权；没有发送截图");}
    }
    @Override protected void onDestroy(){if(isFinishing()&&!quickAllowed&&token()!=0)AiController.get(this).cancelGameShare(token());if(isFinishing()&&getIntent()!=null&&getIntent().hasExtra("quickAskToken"))PetService.screenAskPermissionResult(getIntent().getStringExtra("quickAskToken"),quickAllowed);super.onDestroy();}
    private void notice(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();finish();}
}

package com.requiem.pet;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Context;
import android.graphics.*;
import android.hardware.HardwareBuffer;
import android.os.*;
import android.util.Base64;
import android.view.Display;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Explicit Android 11+ accessibility screenshot. One request, no projection or polling loop. */
final class OneShotScreenCapture {
    interface Listener{void complete(String image,ForegroundContext.Info app,String error);}
    interface FrameListener{void complete(ScreenService.Frame frame,String error);}
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static final ExecutorService encoder=Executors.newSingleThreadExecutor(task->{Thread thread=new Thread(task,"single-screen-encode");thread.setDaemon(true);return thread;});
    static boolean available(){return Build.VERSION.SDK_INT>=30&&PhoneControlService.screenshotService()!=null;}
    private static boolean unlocked(Context context){return context.getSystemService(PowerManager.class).isInteractive()&&!context.getSystemService(KeyguardManager.class).isKeyguardLocked();}
    static void capture(Context context,Listener listener){captureFrame(context,true,(frame,error)->listener.complete(frame==null?null:frame.image,frame==null?ForegroundContext.unknown("unavailable"):frame.app,error));}
    @android.annotation.TargetApi(30)
    static void captureFrame(Context context,boolean hideOverlays,FrameListener listener){
        main.post(()->{
            PhoneControlService service=PhoneControlService.screenshotService();
            if(Build.VERSION.SDK_INT<30||service==null){listener.complete(null,"无障碍单次截屏尚未就绪，请重新开启桌宠的无障碍服务或使用系统共享授权");return;}
            if(!unlocked(context)||OutsideCameraActivity.isActive()||AiController.get(context).cloudAuthUi()){listener.complete(null,"当前暂停读取手机画面，请解锁并退出摄像头或登录授权页后重试");return;}
            Runnable restorePet;
            try{restorePet=hideOverlays?PetService.hideForCapture(false):()->{};}catch(RuntimeException failure){listener.complete(null,"未能隐藏桌宠窗口，本次未截屏");return;}
            Runnable restore;
            try{Runnable restoreVoice=hideOverlays?VoiceCaptureActivity.hideForScreenCapture():()->{};restore=()->{try{restoreVoice.run();}catch(RuntimeException ignored){}try{restorePet.run();}catch(RuntimeException ignored){}};}catch(RuntimeException failure){try{restorePet.run();}catch(RuntimeException ignored){}listener.complete(null,"未能隐藏语音窗口，本次未截屏");return;}
            final int[] masks=PetService.captureMasks();
            final ScreenWindowTarget[] target={null};
            AtomicBoolean done=new AtomicBoolean();
            long deadline=SystemClock.uptimeMillis()+6000;
            Runnable timeout=()->{if(done.compareAndSet(false,true)){try{restore.run();}finally{listener.complete(null,"单次截屏超时，请重试或检查无障碍服务连接");}}};
            main.postDelayed(timeout,6000);
            main.postDelayed(()->{
                if(done.get())return;if(SystemClock.uptimeMillis()>=deadline){timeout.run();return;}
                if(service!=PhoneControlService.screenshotService()||!unlocked(context)){if(done.compareAndSet(false,true)){main.removeCallbacks(timeout);try{restore.run();}finally{listener.complete(null,"无障碍已断开或手机已锁屏，本次未截屏");}}return;}
                try{AccessibilityService.TakeScreenshotCallback callback=new AccessibilityService.TakeScreenshotCallback(){
                    @Override public void onFailure(int error){if(error==AccessibilityService.ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS)PhoneControlService.screenshotRejected(service);if(done.compareAndSet(false,true)){main.removeCallbacks(timeout);try{restore.run();}finally{listener.complete(null,failure(error));}}}
                    @Override public void onSuccess(AccessibilityService.ScreenshotResult shot){
                        HardwareBuffer buffer;try{buffer=shot.getHardwareBuffer();}catch(RuntimeException invalid){onFailure(AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR);return;}if(buffer==null){onFailure(AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR);return;}
                        if(done.get()){buffer.close();return;}
                        encoder.execute(()->{
                            String image=null,error="";ScreenChangePolicy.Signature signature=null;ForegroundContext.Info app=ForegroundContext.unknown("unavailable");
                            Bitmap hardware=null,software=null,scaled=null;
                            try{
                                if(done.get())return;
                                hardware=Bitmap.wrapHardwareBuffer(buffer,shot.getColorSpace());if(hardware==null)throw new IllegalArgumentException("无法读取截屏像素");
                                software=hardware.copy(Bitmap.Config.ARGB_8888,false);if(software==null)throw new IllegalArgumentException("截屏转换失败");
                                double factor=Math.min(1,(hideOverlays?2048.0:1280.0)/Math.max(software.getWidth(),software.getHeight()));
                                scaled=Bitmap.createScaledBitmap(software,Math.max(1,(int)Math.round(software.getWidth()*factor)),Math.max(1,(int)Math.round(software.getHeight()*factor)),true);
                                signature=signature(scaled,target[0]==null?masks:new int[0],software.getWidth(),software.getHeight());
                                ByteArrayOutputStream bytes=new ByteArrayOutputStream();if(!scaled.compress(Bitmap.CompressFormat.JPEG,hideOverlays?88:80,bytes)||bytes.size()>6*1024*1024)throw new IllegalArgumentException("截屏图片过大，请调整画面后重试");
                                image=Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP);app=PhoneControlService.foreground(context);
                                if(target[0]!=null){if(!ForegroundContext.stillMatches(target[0].app,app))throw new IllegalArgumentException("前台应用已切换，请重新取图");app=target[0].app;}
                            }catch(Exception|OutOfMemoryError failure){image=null;error=failure instanceof IllegalArgumentException?failure.getMessage():"单次截屏处理失败，请稍后重试";}
                            finally{if(scaled!=null&&scaled!=software)scaled.recycle();if(software!=null)software.recycle();if(hardware!=null)hardware.recycle();buffer.close();}
                            String result=image,message=error;ForegroundContext.Info identity=app;ScreenChangePolicy.Signature visual=signature;
                            main.post(()->{if(done.compareAndSet(false,true)){main.removeCallbacks(timeout);try{restore.run();}finally{
                                if(!unlocked(context))listener.complete(null,"手机已锁屏，本次截图未发送");
                                else if(service!=PhoneControlService.screenshotService())listener.complete(null,"无障碍已断开，本次截图未发送");
                                else if(OutsideCameraActivity.isActive()||AiController.get(context).cloudAuthUi())listener.complete(null,"当前已进入相机或登录授权页，本次截图未发送");
                                else listener.complete(result==null||visual==null?null:new ScreenService.Frame(result,visual,0,identity),message);
                            }}});
                        });
                    }
                };
                if(Build.VERSION.SDK_INT>=34){
                    encoder.execute(()->{
                        ScreenWindowTarget foreground=PhoneControlService.captureWindow(context,service);
                        main.post(()->{
                            if(done.get())return;
                            if(SystemClock.uptimeMillis()>=deadline){timeout.run();return;}
                            if(service!=PhoneControlService.screenshotService()||!unlocked(context)||OutsideCameraActivity.isActive()||AiController.get(context).cloudAuthUi()){callback.onFailure(AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR);return;}
                            target[0]=foreground;
                            try{if(foreground!=null)service.takeScreenshotOfWindow(foreground.id,context.getMainExecutor(),callback);
                                else service.takeScreenshot(Display.DEFAULT_DISPLAY,context.getMainExecutor(),callback);
                            }catch(RuntimeException unavailable){callback.onFailure(AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR);}
                        });
                    });
                }else service.takeScreenshot(Display.DEFAULT_DISPLAY,context.getMainExecutor(),callback);
                }catch(RuntimeException denied){if(done.compareAndSet(false,true)){main.removeCallbacks(timeout);try{restore.run();}finally{listener.complete(null,"无法调用单次截屏，请重新开启桌宠的无障碍服务");}}}
            },hideOverlays?500:0);
        });
    }
    private static ScreenChangePolicy.Signature signature(Bitmap bitmap,int[] masks,int screenWidth,int screenHeight){
        int cols=ScreenChangePolicy.COLUMNS,rows=ScreenChangePolicy.ROWS,width=bitmap.getWidth(),height=bitmap.getHeight();
        Bitmap sample=Bitmap.createScaledBitmap(bitmap,cols*3,rows*3,true);int[] colors=new int[cols*rows*9];
        try{sample.getPixels(colors,0,cols*3,0,0,cols*3,rows*3);}finally{if(sample!=bitmap)sample.recycle();}
        return ScreenshotPixels.read(width,height,colors,masks,screenWidth,screenHeight);
    }
    static String failure(int code){switch(code){case 2:return "无障碍截屏权限不可用，请在系统设置重新开启桌宠的无障碍服务";case 3:return "截屏间隔太短，请稍后再点问桌宠";case 4:return "当前显示屏不支持单次截屏";case 5:return "当前窗口无法截屏，请切换到普通页面后重试";case 6:return "当前页面包含受保护内容，系统禁止截图，本次未发送";default:return "系统单次截屏失败，请重试或检查无障碍服务";}}
}

package com.requiem.pet;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.hardware.camera2.*;
import android.media.Image;
import android.media.ImageReader;
import android.os.*;
import android.util.Size;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;

/** Visible live camera, sampled only while this activity is resumed. Never records video/files. */
public final class OutsideCameraActivity extends Activity {
    private static final OutsideVisibility visibility=new OutsideVisibility();
    private static boolean launching;
    public static boolean isActive(){return visibility.active();}
    public static synchronized void launch(Context context){
        if(launching)return;launching=true;
        try{context.startActivity(new Intent(context,OutsideCameraActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP));}
        catch(RuntimeException denied){Toast.makeText(context,"无法打开看看外面，请从软件中的按钮重试",Toast.LENGTH_LONG).show();}
        finally{launching=false;}
    }
    private final Handler main=new Handler(Looper.getMainLooper());
    private HandlerThread thread;
    private Handler cameraHandler;
    private TextureView preview;private ImageView frozenPreview;
    private final OutsideFrozenFrame frozenFrame=new OutsideFrozenFrame();
    private boolean previewReady;
    private Button toggle,switchCamera;
    private EditText question;
    private String pendingQuestion;
    private String lastError="";
    private long lastErrorAt;
    private OrientationEventListener orientationListener;
    private int characterAngle;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private ImageReader reader;
    private Surface previewSurface;
    private boolean resumed,paused,opening,waiting,analyzing,front,permissionPending,framePrepared;
    private volatile int epoch;
    private volatile int captureRequest;
    private int sensorOrientation,lensFacing;
    private long lastSent=-1;
    private AiController ai;
    private final Runnable sample=new Runnable(){@Override public void run(){sampleFrame();if(resumed&&!paused)main.postDelayed(this,1000);}};
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);paused=saved!=null&&saved.getBoolean("outsidePaused",false);visibility.show(this);ScreenService.outsideChanged();ai=AiController.get(this);ai.interacted();
        orientationListener=new OrientationEventListener(this,android.hardware.SensorManager.SENSOR_DELAY_UI){
            @Override public void onOrientationChanged(int degrees){
                if(!resumed)return;
                int angle=PetRotation.fromSensor(degrees,characterAngle);
                if(angle!=characterAngle){characterAngle=angle;PetService.cameraBodyRotation(angle);}
            }
        };
        thread=new HandlerThread("outside-camera");thread.start();cameraHandler=new Handler(thread.getLooper());
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(PetTheme.PAPER);getWindow().setNavigationBarColor(PetTheme.PAPER);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(PetTheme.PAPER);root.setFocusableInTouchMode(true);
        root.setPadding(dp(16),dp(16),dp(16),dp(16));
        root.setOnApplyWindowInsetsListener((v,insets)->{
            int left=insets.getSystemWindowInsetLeft(),top=insets.getSystemWindowInsetTop(),right=insets.getSystemWindowInsetRight(),bottom=insets.getSystemWindowInsetBottom();
            if(Build.VERSION.SDK_INT>=30){android.graphics.Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime());left=safe.left;top=safe.top;right=safe.right;bottom=safe.bottom;}
            root.setPadding(dp(16)+left,dp(16)+top,dp(16)+right,dp(16)+bottom);return insets;
        });
        FrameLayout viewfinder=new FrameLayout(this);viewfinder.setBackground(panel(PetTheme.PANEL,20));viewfinder.setClipToOutline(true);
        root.addView(viewfinder,new LinearLayout.LayoutParams(-1,0,1));
        preview=new TextureView(this);FrameLayout.LayoutParams surface=new FrameLayout.LayoutParams(-1,-1);surface.setMargins(dp(2),dp(2),dp(2),dp(2));viewfinder.addView(preview,surface);
        preview.setContentDescription("后置摄像头实时取景");
        preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            public void onSurfaceTextureAvailable(SurfaceTexture surface,int w,int h){openCamera();}
            public void onSurfaceTextureSizeChanged(SurfaceTexture surface,int w,int h){transform();}
            public boolean onSurfaceTextureDestroyed(SurfaceTexture surface){stopCamera();return true;}
            public void onSurfaceTextureUpdated(SurfaceTexture surface){if(resumed&&!paused&&camera!=null&&session!=null){previewReady=true;preview.setAlpha(1f);}}
        });
        frozenPreview=new ImageView(this);frozenPreview.setBackgroundColor(PetTheme.PANEL);frozenPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);frozenPreview.setVisibility(View.GONE);viewfinder.addView(frozenPreview,new FrameLayout.LayoutParams(surface));
        LinearLayout compose=new LinearLayout(this);compose.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams composeLayout=new LinearLayout.LayoutParams(-1,-2);composeLayout.topMargin=dp(12);root.addView(compose,composeLayout);
        question=new EditText(this);question.setTextSize(15);question.setTextColor(PetTheme.INK);question.setHintTextColor(PetTheme.HINT);question.setHint("想问什么？");question.setSingleLine(true);question.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND|android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);question.setMinHeight(dp(48));question.setPadding(dp(14),dp(10),dp(14),dp(10));question.setBackground(panel(PetTheme.PANEL,14));question.setInputType(android.text.InputType.TYPE_CLASS_TEXT);question.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2000)});
        compose.addView(question,new LinearLayout.LayoutParams(0,-2,1));
        question.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void afterTextChanged(android.text.Editable s){}public void onTextChanged(CharSequence s,int start,int before,int count){
            boolean typing=question.hasFocus()&&s.length()>0;ai.inputActive("camera",typing);
            if(typing&&waiting&&analyzing&&pendingQuestion==null){++captureRequest;ai.cancel();analyzing=false;waiting=false;lastSent=SystemClock.elapsedRealtime();}
        }});
        Button send=button("发送");send.setOnClickListener(v->sendQuestion());
        question.setOnEditorActionListener((view,action,event)->{
            boolean enter=event!=null&&event.getKeyCode()==KeyEvent.KEYCODE_ENTER;
            if(action==android.view.inputmethod.EditorInfo.IME_ACTION_SEND||enter){
                if(event==null||(event.getAction()==KeyEvent.ACTION_UP&&event.getRepeatCount()==0))sendQuestion();
                return true;
            }
            return false;
        });
        LinearLayout.LayoutParams sendLayout=new LinearLayout.LayoutParams(dp(64),dp(48));sendLayout.leftMargin=dp(8);compose.addView(send,sendLayout);
        LinearLayout buttons=new LinearLayout(this);LinearLayout.LayoutParams buttonsLayout=new LinearLayout.LayoutParams(-1,dp(48));buttonsLayout.topMargin=dp(12);root.addView(buttons,buttonsLayout);
        toggle=button(paused?"继续":"暂停");toggle.setOnClickListener(v->{if(paused){stopCamera();clearFrozenFrame();paused=false;lastSent=-1;toggle.setText("暂停");openCamera();main.removeCallbacks(sample);main.post(sample);}else pauseCamera();});addControl(buttons,toggle,0);
        switchCamera=button("切换到前置");switchCamera.setOnClickListener(v->{front=!front;switchCamera.setText(front?"切换到后置":"切换到前置");if(!paused){stopCamera();clearFrozenFrame();lastSent=-1;preview.setContentDescription(front?"前置摄像头实时取景":"后置摄像头实时取景");openCamera();}});addControl(buttons,switchCamera,8);
        Button close=button("关闭");close.setOnClickListener(v->finish());addControl(buttons,close,8);setContentView(root);root.requestFocus();
    }
    private void sendQuestion(){
        String prompt=question.getText().toString().trim();
        if(prompt.isEmpty()){question.setError("请输入问题");return;}
        if(paused){sendFrozenQuestion(prompt);return;}
        if(session==null||camera==null){showError("摄像头尚未就绪，请稍后重试");return;}
        // A manual question supersedes our automatic model request, never another manual request.
        // At this point its JPEG has already been consumed, so a new capture cannot be paired with it.
        boolean replacingAutomatic=waiting&&analyzing&&pendingQuestion==null;
        if(replacingAutomatic){++captureRequest;ai.cancel();analyzing=false;waiting=false;}
        if(waiting||(!replacingAutomatic&&ai.busy())){showError("正在处理画面，请稍等再提问");return;}
        captureFrame(prompt,replacingAutomatic);
    }
    private void clearFrozenFrame(){frozenFrame.clear();if(frozenPreview!=null){frozenPreview.setImageDrawable(null);frozenPreview.setVisibility(View.GONE);}}
    private void pauseCamera(){
        Bitmap still=null;
        if(resumed&&previewReady&&preview.isAvailable())try{int width=preview.getWidth(),height=preview.getHeight();float scale=Math.min(1f,1280f/Math.max(width,height));if(width>0&&height>0)still=preview.getBitmap(Math.max(1,Math.round(width*scale)),Math.max(1,Math.round(height*scale)));}catch(RuntimeException|OutOfMemoryError unavailable){}
        clearFrozenFrame();final Bitmap frame=still;final int token=frozenFrame.begin(frame!=null,front);
        paused=true;main.removeCallbacks(sample);stopCamera();toggle.setText("继续");
        if(frame==null){showError("尚未取得可保留的画面，点击继续取景后再暂停。");return;}
        frozenPreview.setImageBitmap(frame);frozenPreview.setContentDescription(front?"已暂停的前置摄像头画面":"已暂停的后置摄像头画面");frozenPreview.setVisibility(View.VISIBLE);
        cameraHandler.post(()->{if(!frozenFrame.current(token))return;String encoded=null;try{ByteArrayOutputStream output=new ByteArrayOutputStream();if(frame.compress(Bitmap.CompressFormat.JPEG,80,output)&&output.size()<=2*1024*1024)encoded=android.util.Base64.encodeToString(output.toByteArray(),android.util.Base64.NO_WRAP);}catch(RuntimeException|OutOfMemoryError unavailable){}frozenFrame.ready(token,encoded);});
    }
    private void sendFrozenQuestion(String prompt){
        if(!resumed)return;
        if(!frozenFrame.present()){showError("没有可提问的暂停画面，请继续取景后再暂停。");return;}
        if(waiting){showError("正在回答，请稍后再提问");return;}
        pendingQuestion=prompt;waiting=true;framePrepared=true;int request=++captureRequest;
        awaitFrozenQuestion(prompt,epoch,request,frozenFrame.token(),SystemClock.elapsedRealtime()+30000);
    }
    private void awaitFrozenQuestion(String prompt,int ticket,int request,int frameToken,long deadline){
        if(ticket!=epoch||request!=captureRequest||!OutsidePolicy.preparedAllowed(resumed,paused,true)||!frozenFrame.current(frameToken))return;
        if(frozenFrame.preparing()){
            if(SystemClock.elapsedRealtime()>=deadline){waiting=false;pendingQuestion=null;showError("暂停画面准备超时，请继续取景后重试。");return;}
            main.postDelayed(()->awaitFrozenQuestion(prompt,ticket,request,frameToken,deadline),100);return;
        }
        String data=frozenFrame.data();if(data==null){waiting=false;pendingQuestion=null;showError("暂停画面未能准备好，请继续取景后再暂停。");return;}
        String source=frozenFrame.front()?"前置":"后置";
        sendPreparedFrame("[暂停保留画面·"+source+"摄像头，非实时] "+prompt,data,prompt,ticket,request,deadline,true,frameToken);
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putBoolean("outsidePaused",paused);}
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private android.graphics.drawable.GradientDrawable panel(int color,int radius){
        android.graphics.drawable.GradientDrawable background=new android.graphics.drawable.GradientDrawable();background.setColor(color);background.setCornerRadius(dp(radius));background.setStroke(dp(1),PetTheme.LINE);return background;
    }
    private Button button(String text){
        Button button=new Button(this);button.setText(text);button.setTextSize(14);button.setTextColor(PetTheme.ACCENT);button.setAllCaps(false);button.setSingleLine(true);button.setMinimumWidth(0);button.setMinWidth(0);button.setMinimumHeight(0);button.setMinHeight(0);button.setPadding(dp(6),0,dp(6),0);button.setStateListAnimator(null);
        button.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(PetTheme.RIPPLE),panel(PetTheme.SOFT,14),null));button.setBackgroundTintList(null);return button;
    }
    private void addControl(LinearLayout row,Button button,int gap){LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(0,-1,1);layout.leftMargin=dp(gap);row.addView(button,layout);}
    private void showError(String message){
        long now=SystemClock.elapsedRealtime();if(!message.equals(lastError)||now-lastErrorAt>=10000){lastError=message;lastErrorAt=now;Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    }
    @Override protected void onStart(){super.onStart();if(visibility.show(this))ScreenService.outsideChanged();}
    @Override protected void onStop(){super.onStop();if(visibility.hide(this))ScreenService.outsideChanged();}
    @Override protected void onResume(){super.onResume();resumed=true;if(orientationListener!=null&&orientationListener.canDetectOrientation())orientationListener.enable();if(!paused){openCamera();main.removeCallbacks(sample);main.post(sample);}}
    @Override protected void onPause(){ai.inputActive("camera",false);resumed=false;if(orientationListener!=null)orientationListener.disable();characterAngle=0;PetService.cameraBodyRotation(0);main.removeCallbacks(sample);stopCamera();super.onPause();}
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){super.onRequestPermissionsResult(code,permissions,grants);if(code==734){permissionPending=false;if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)openCamera();else{paused=true;toggle.setText("继续");showError("未获得相机权限，未采集或上传。可在系统应用权限中开启相机后重试。");}}}
    private Size previewSize;
    private void openCamera(){
        if(!resumed||paused||opening||camera!=null||!preview.isAvailable())return;
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){if(permissionPending)return;permissionPending=true;requestPermissions(new String[]{Manifest.permission.CAMERA},734);return;}
        if(!((PowerManager)getSystemService(POWER_SERVICE)).isInteractive()||((android.app.KeyguardManager)getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked()){showError("锁屏时不启用相机");return;}
        previewReady=false;preview.setAlpha(1f);
        try{
            CameraManager manager=(CameraManager)getSystemService(CAMERA_SERVICE);String chosen=null;CameraCharacteristics traits=null;
            for(String id:manager.getCameraIdList()) {CameraCharacteristics c=manager.getCameraCharacteristics(id);Integer facing=c.get(CameraCharacteristics.LENS_FACING);if(facing!=null&&facing==(front?CameraCharacteristics.LENS_FACING_FRONT:CameraCharacteristics.LENS_FACING_BACK)){chosen=id;traits=c;break;}}
            if(chosen==null||traits==null){paused=true;toggle.setText("继续");showError(front?"没有找到前置摄像头，请切换到后置。":"没有找到后置摄像头，请切换到前置。");return;}
            Integer orientation=traits.get(CameraCharacteristics.SENSOR_ORIENTATION);sensorOrientation=orientation==null?0:orientation;Integer facing=traits.get(CameraCharacteristics.LENS_FACING);lensFacing=facing==null?CameraCharacteristics.LENS_FACING_BACK:facing;
            android.hardware.camera2.params.StreamConfigurationMap map=traits.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);if(map==null)throw new IllegalStateException();
            Size jpeg=smallSize(map.getOutputSizes(ImageFormat.JPEG),1280);previewSize=smallSize(map.getOutputSizes(SurfaceTexture.class),1280);
            reader=ImageReader.newInstance(jpeg.getWidth(),jpeg.getHeight(),ImageFormat.JPEG,2);final int ticket=++epoch;
            reader.setOnImageAvailableListener(source->receivedFrame(source,ticket),cameraHandler);
            opening=true;
            manager.openCamera(chosen,new CameraDevice.StateCallback(){
                @Override public void onOpened(CameraDevice device){if(ticket!=epoch||!resumed||paused){device.close();return;}opening=false;camera=device;startPreview(ticket);}
                @Override public void onDisconnected(CameraDevice device){device.close();if(ticket==epoch){stopCamera();showError("摄像头已断开，可以暂停后继续重试。");}}
                @Override public void onError(CameraDevice device,int error){device.close();if(ticket==epoch){stopCamera();showError("摄像头不可用或被其他应用占用（"+error+"），可暂停后继续重试。");}}
            },main);
        }catch(SecurityException denied){stopCamera();showError("相机权限被系统拒绝，请在应用权限中开启后重试。");}
        catch(Exception unavailable){stopCamera();showError("无法打开摄像头，请确认设备有可用相机且未被其他应用占用。");}
    }
    static Size smallSize(Size[] sizes,int edge){
        if(sizes==null||sizes.length==0)throw new IllegalArgumentException();
        Size best=null;for(Size s:sizes)if(Math.max(s.getWidth(),s.getHeight())<=edge&&(best==null||(long)s.getWidth()*s.getHeight()>(long)best.getWidth()*best.getHeight()))best=s;
        if(best!=null)return best;best=sizes[0];for(Size s:sizes)if((long)s.getWidth()*s.getHeight()<(long)best.getWidth()*best.getHeight())best=s;return best;
    }
    private void startPreview(int ticket){
        try{
            SurfaceTexture texture=preview.getSurfaceTexture();if(texture==null)throw new IllegalStateException();texture.setDefaultBufferSize(previewSize.getWidth(),previewSize.getHeight());previewSurface=new Surface(texture);transform();
            camera.createCaptureSession(Arrays.asList(previewSurface,reader.getSurface()),new CameraCaptureSession.StateCallback(){
                @Override public void onConfigured(CameraCaptureSession configured){if(ticket!=epoch||camera==null||!resumed||paused){configured.close();return;}session=configured;
                    try{CaptureRequest.Builder request=camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);request.addTarget(previewSurface);configured.setRepeatingRequest(request.build(),null,main);}catch(CameraAccessException|IllegalStateException error){stopCamera();showError("取景启动失败，请暂停后重试。");}}
                @Override public void onConfigureFailed(CameraCaptureSession configured){if(ticket==epoch){stopCamera();showError("该设备不支持当前取景配置，请退出后重试。");}}
            },main);
        }catch(Exception error){stopCamera();showError("摄像头预览启动失败，请重试。");}
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration configuration){
        super.onConfigurationChanged(configuration);
        preview.post(()->{if(resumed){preview.getRootView().requestApplyInsets();transform();}});
    }
    private void transform(){
        if(previewSize==null)return;
        int rotation=getWindowManager().getDefaultDisplay().getRotation();boolean landscape=rotation==Surface.ROTATION_90||rotation==Surface.ROTATION_270;
        Matrix matrix=new Matrix();float width=preview.getWidth(),height=preview.getHeight();if(width==0||height==0)return;
        android.graphics.RectF view=new android.graphics.RectF(0,0,width,height),buffer=new android.graphics.RectF(0,0,landscape?previewSize.getHeight():previewSize.getWidth(),landscape?previewSize.getWidth():previewSize.getHeight());
        float cx=view.centerX(),cy=view.centerY();buffer.offset(cx-buffer.centerX(),cy-buffer.centerY());matrix.setRectToRect(view,buffer,Matrix.ScaleToFit.FILL);
        float scale=Math.max(height/buffer.height(),width/buffer.width());matrix.postScale(scale,scale,cx,cy);if(landscape)matrix.postRotate(rotation==Surface.ROTATION_90?-90:90,cx,cy);else if(rotation==Surface.ROTATION_180)matrix.postRotate(180,cx,cy);
        if(lensFacing==CameraCharacteristics.LENS_FACING_FRONT)matrix.postScale(-1,1,cx,cy);preview.setTransform(matrix);
    }
    private void sampleFrame(){captureFrame(null);}
    private void captureFrame(String manualQuestion){captureFrame(manualQuestion,false);}
    private void captureFrame(String manualQuestion,boolean awaitingAutomaticCancel){
        if(manualQuestion==null&&question!=null&&question.hasFocus()&&question.length()>0)return;
        if(session==null||camera==null||!OutsidePolicy.due(resumed,paused,waiting,ai.busy()&&!awaitingAutomaticCancel,SystemClock.elapsedRealtime(),manualQuestion==null?lastSent:-1,ai.outsideInterval()))return;
        if(!((PowerManager)getSystemService(POWER_SERVICE)).isInteractive()||((android.app.KeyguardManager)getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked()){paused=true;stopCamera();toggle.setText("继续");showError("锁屏已暂停摄像头");return;}
        if(!ai.watchSettings.ready()&&!ai.settings.ready()){showError("请先在设置中配置支持图片的模型和 API Key，当前未上传画面。");return;}
        if(!(ai.watchSettings.ready()&&ai.watchSettings.vision())&&!(ai.settings.ready()&&ai.settings.vision())){showError("当前模型未开启图片输入，请先配置视觉模型；未上传画面。");return;}
        pendingQuestion=manualQuestion;framePrepared=false;waiting=true;lastSent=SystemClock.elapsedRealtime();final int requestId=++captureRequest;
        try{CaptureRequest.Builder request=camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);request.addTarget(reader.getSurface());
            int rotation=getWindowManager().getDefaultDisplay().getRotation();int degrees=new int[]{0,90,180,270}[rotation];request.set(CaptureRequest.JPEG_ORIENTATION,OutsidePolicy.jpegRotation(sensorOrientation,degrees,lensFacing==CameraCharacteristics.LENS_FACING_FRONT));request.set(CaptureRequest.JPEG_QUALITY,(byte)80);
            final int ticket=epoch;main.postDelayed(()->{if(ticket==epoch&&requestId==captureRequest&&waiting&&!framePrepared){paused=true;stopCamera();toggle.setText("继续");showError("摄像头画面读取超时，已暂停；点击继续重试。");}},6000);session.capture(request.build(),new CameraCaptureSession.CaptureCallback(){@Override public void onCaptureFailed(CameraCaptureSession s,CaptureRequest r,CaptureFailure f){if(ticket==epoch&&requestId==captureRequest){waiting=false;showError("本次画面读取失败，稍后自动重试。");}}},main);
        }catch(CameraAccessException|IllegalStateException error){waiting=false;showError("画面读取失败，可暂停后继续重试。");}
    }
    private void receivedFrame(ImageReader source,int ticket){
        final int request=captureRequest;
        String encoded=null;
        try(Image frame=source.acquireLatestImage()){
            if(frame==null||ticket!=epoch)return;
            ByteBuffer bytes=frame.getPlanes()[0].getBuffer();if(bytes.remaining()>4*1024*1024)throw new IOException();byte[] jpeg=new byte[bytes.remaining()];bytes.get(jpeg);encoded=prepareJpeg(jpeg);
        }catch(Exception|OutOfMemoryError error){}
        final String data=encoded;
        main.post(()->{
            if(ticket!=epoch||request!=captureRequest||!resumed||paused){return;}
            if(data==null){waiting=false;showError("画面读取失败，稍后自动重试。");return;}
            final String sentQuestion=pendingQuestion;String prompt=sentQuestion==null?"看看眼前的场景，说点你的想法，20到50字即可。":sentQuestion;
            framePrepared=true;
            sendPreparedFrame((front?"[前置摄像头实时画面] ":"[后置摄像头实时画面] ")+prompt,data,sentQuestion,ticket,request,SystemClock.elapsedRealtime()+30000);

        });
    }
    private void sendPreparedFrame(String prompt,String data,String sentQuestion,int ticket,int request,long deadline){sendPreparedFrame(prompt,data,sentQuestion,ticket,request,deadline,false,-1);}
    private void sendPreparedFrame(String prompt,String data,String sentQuestion,int ticket,int request,long deadline,boolean frozen,int frameToken){
        if(ticket!=epoch||request!=captureRequest||!OutsidePolicy.preparedAllowed(resumed,paused,frozen)||frozen&&!frozenFrame.current(frameToken))return;
        // Keep the frame captured at Send; do not recapture after the canceled request releases its lock.
        if(ai.busy()){
            if(SystemClock.elapsedRealtime()>=deadline){if(!frozen)pauseCamera();else{waiting=false;pendingQuestion=null;}showError("上一请求未及时结束，问题已保留，请稍后重试。");return;}
            main.postDelayed(()->sendPreparedFrame(prompt,data,sentQuestion,ticket,request,deadline,frozen,frameToken),100);return;
        }
        analyzing=true;
        ai.analyzeOutside(prompt,data,sentQuestion!=null,(text,error)->{
            if(ticket!=epoch||request!=captureRequest)return;
            waiting=false;analyzing=false;
            if(error.isEmpty()){
                lastSent=OutsidePolicy.afterReply(lastSent,SystemClock.elapsedRealtime(),sentQuestion!=null);
                if(sentQuestion!=null&&!text.isEmpty())PetService.chatReply(text);
                if(sentQuestion!=null&&question.getText().toString().trim().equals(sentQuestion))question.setText("");
            }else{if(!frozen)pauseCamera();else{pendingQuestion=null;}showError(error+(frozen?"；暂停画面已保留，可以重试。":"；已暂停，请检查设置后重试。"));}
        });
    }
    private static String prepareJpeg(byte[] jpeg)throws IOException {
        Bitmap bitmap=null;
        try {
            BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,options);
            if(options.outWidth<1||options.outHeight<1)throw new IOException("invalid image");
            options.inSampleSize=1;while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>1280)options.inSampleSize*=2;
            options.inJustDecodeBounds=false;bitmap=BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,options);if(bitmap==null)throw new IOException("invalid image");
            android.media.ExifInterface exif=new android.media.ExifInterface(new ByteArrayInputStream(jpeg));
            int orientation=exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,1);Matrix matrix=new Matrix();
            switch(orientation){case 2:matrix.setScale(-1,1);break;case 3:matrix.setRotate(180);break;case 4:matrix.setScale(1,-1);break;case 5:matrix.setRotate(90);matrix.postScale(-1,1);break;case 6:matrix.setRotate(90);break;case 7:matrix.setRotate(270);matrix.postScale(-1,1);break;case 8:matrix.setRotate(270);break;}
            if(!matrix.isIdentity()){Bitmap rotated=Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),matrix,true);if(rotated!=bitmap)bitmap.recycle();bitmap=rotated;}
            ByteArrayOutputStream output=new ByteArrayOutputStream();if(!bitmap.compress(Bitmap.CompressFormat.JPEG,80,output)||output.size()>2*1024*1024)throw new IOException("image too large");
            return android.util.Base64.encodeToString(output.toByteArray(),android.util.Base64.NO_WRAP);
        }finally{if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();}
    }
    private void stopCamera(){
        ++epoch;++captureRequest;opening=false;previewReady=false;if(preview!=null)preview.setAlpha(0f);if(analyzing){ai.cancel();analyzing=false;}waiting=false;pendingQuestion=null;
        if(session!=null){session.close();session=null;}if(camera!=null){camera.close();camera=null;}if(reader!=null){reader.close();reader=null;}if(previewSurface!=null){previewSurface.release();previewSurface=null;}
    }
    @Override protected void onDestroy(){main.removeCallbacksAndMessages(null);stopCamera();clearFrozenFrame();if(thread!=null)thread.quitSafely();if(visibility.hide(this))ScreenService.outsideChanged();super.onDestroy();}
}

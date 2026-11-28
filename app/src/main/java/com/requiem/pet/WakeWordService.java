package com.requiem.pet;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.media.*;
import android.os.*;
import android.provider.Settings;
import org.json.JSONObject;
import java.util.*;
import java.util.concurrent.*;

/** User-started microphone foreground service. Wake audio is processed offline and never retained. */
public final class WakeWordService extends Service {
    private static volatile WakeWordService current;
    private static volatile String lastStatus="";
    private static final Handler handoff=new Handler(Looper.getMainLooper());
    private static final Set<Object> voiceOwners=Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<Object> speechOwners=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ScheduledExecutorService io=Executors.newSingleThreadScheduledExecutor(r->new Thread(r,"pet-offline-wake"));
    private final WakePolicy gate=new WakePolicy();
    private volatile int audioToken=-1,audioSession=-1;
    private volatile boolean closed,foreground,recording,silenced,loaded;
    private volatile long revision,conflictUntil;
    private volatile String loadedWord="",status="准备本地唤醒…";
    private long wakeCount,lastWakeAt,lastPanelWake;
    private boolean launchBlocked;
    private String notificationText="";
    private WakeModel model;
    private AudioRecord microphone;
    private WakeAudioRoute inputRoute;
    private int sampleRate=16000,microphoneRoute;private long openedAt;
    private final short[] converted=new short[1600];
    private ScheduledFuture<?> nextTick;
    private final short[] pcm=new short[1600];
    private int used,failures;
    private AudioManager audio;
    private AudioManager.AudioRecordingCallback recordingCallback;
    static JSONObject snapshot(Context context){
        boolean enabled=context.getSharedPreferences("voice",0).getBoolean("wakeEnabled",false);WakeWordService owner=current;
        return JsonData.object("enabled",enabled,"word",context.getSharedPreferences("voice",0).getString("wakeWord",WakeWords.DEFAULT),"input",context.getSharedPreferences("voice",0).getString("wakeInput","auto"),"greetingResult",WakeGreeting.snapshot(context),"greeting",context.getSharedPreferences("voice",0).getBoolean("wakeGreeting",true),"sensitivity",context.getSharedPreferences("voice",0).getString("wakeSensitivity","balanced"),"actualInput",owner!=null&&owner.inputRoute!=null?owner.inputRoute.actual():"未收音","audioRouteStatus",owner!=null&&owner.inputRoute!=null?owner.inputRoute.status():"","running",owner!=null&&owner.foreground&&!owner.closed,"listening",owner!=null&&owner.recording,"supported",Build.VERSION.SDK_INT>=29,"status",owner!=null?owner.status:enabled?"未在运行；"+(!lastStatus.isEmpty()?lastStatus:"请在设置保存并开启"):!lastStatus.isEmpty()?lastStatus:"语音唤醒已关闭","wakeCount",owner==null?0:owner.wakeCount,"lastWakeAt",owner==null?0:owner.lastWakeAt);
    }
    static void pause(Context context){halt(context,"语音唤醒已暂停，设置保留，麦克风已释放");}
    static void stop(Context context){context.getSharedPreferences("voice",0).edit().putBoolean("wakeEnabled",false).commit();halt(context,"语音唤醒已关闭，麦克风已释放");}
    private static void halt(Context context,String message){lastStatus=message;WakeWordService owner=current;if(owner!=null){owner.status=message;owner.audioToken=-1;owner.gate.stop();owner.stopSelf();}context.stopService(new Intent(context,WakeWordService.class));}
    static void resumeSaved(Context context){
        if(current!=null||!context.getSharedPreferences("voice",0).getBoolean("wakeEnabled",false)||Build.VERSION.SDK_INT<29||!PetRepository.get(context).overlayActive||!Settings.canDrawOverlays(context)||context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)return;
        try{context.startForegroundService(new Intent(context,WakeWordService.class));}catch(RuntimeException blocked){lastStatus="设置已保留，系统暂未允许启动麦克风服务，请保持软件前台重试";}
    }
    static void withVoice(Object owner,Runnable start){
        voiceOwners.add(owner);WakeWordService service=current;
        if(service==null||service.closed){start.run();return;}
        service.refreshState();
        try{service.io.execute(()->{boolean bluetooth=service.inputRoute!=null&&service.inputRoute.bluetooth();service.closeAudio();handoff.postDelayed(start,bluetooth?250:0);});}catch(RejectedExecutionException stopped){handoff.post(start);}
    }
    static void voiceDone(Object owner){voiceOwners.remove(owner);WakeWordService service=current;if(service!=null&&!service.closed)service.refreshState();}
    static void speechState(Object owner,boolean speaking){boolean changed=speaking?speechOwners.add(owner):speechOwners.remove(owner);WakeWordService service=current;if(changed&&service!=null&&!service.closed)service.refreshState();}
    static void voicePanelChanged(){WakeWordService service=current;if(service!=null&&!service.closed){if(VoiceCaptureActivity.isActive()){service.lastPanelWake=service.wakeCount;service.launchBlocked=false;}service.refreshState();}}
    @Override public void onCreate(){
        super.onCreate();current=this;audio=getSystemService(AudioManager.class);inputRoute=new WakeAudioRoute(this,audio);
        NotificationChannel channel=new NotificationChannel("wake-word","语音唤醒",NotificationManager.IMPORTANCE_LOW);channel.setSound(null,null);getSystemService(NotificationManager.class).createNotificationChannel(channel);
        if(Build.VERSION.SDK_INT>=29){recordingCallback=new AudioManager.AudioRecordingCallback(){@Override public void onRecordingConfigChanged(List<AudioRecordingConfiguration> configs){for(AudioRecordingConfiguration config:configs)if(Build.VERSION.SDK_INT>=29&&config.getClientAudioSessionId()==audioSession&&config.isClientSilenced()){silenced=true;conflictUntil=SystemClock.uptimeMillis()+5000;refreshState();}}};audio.registerAudioRecordingCallback(recordingCallback,main);}
    }
    private Notification notice(){
        PendingIntent settings=PendingIntent.getActivity(this,81,new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent speak=PendingIntent.getActivity(this,82,new Intent(this,VoiceCaptureActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(this,83,new Intent(this,WakeWordService.class).setAction("stop-wake"),PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,"wake-word").setSmallIcon(com.requiem.pet.R.drawable.ic_pet).setContentTitle("桌宠语音唤醒 · "+getSharedPreferences("voice",0).getString("wakeWord",WakeWords.DEFAULT)).setContentText(status).setStyle(new Notification.BigTextStyle().bigText(status)).setContentIntent(settings).setOngoing(true).setOnlyAlertOnce(true).addAction(new Notification.Action.Builder(null,"直接说话",speak).build()).addAction(new Notification.Action.Builder(null,"关闭唤醒",stop).build()).build();
    }
    private void ensureForegroundBeforeStop(){
        if(foreground)return;
        try{
            if(Build.VERSION.SDK_INT>=29)startForeground(18,notice(),android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            else startForeground(18,notice());
            foreground=true;
        }catch(RuntimeException ignored){}
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null||"stop-wake".equals(intent.getAction())){ensureForegroundBeforeStop();stop(this);return START_NOT_STICKY;}
        if(Build.VERSION.SDK_INT<29||checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED||!getSharedPreferences("voice",0).getBoolean("wakeEnabled",false)){status="未开启唤醒，请在设置检查麦克风权限";lastStatus=status;ensureForegroundBeforeStop();stopSelf();return START_NOT_STICKY;}
        try{startForeground(18,notice(),android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);foreground=true;}catch(RuntimeException unavailable){status="系统未允许启动麦克风服务，请回到软件设置重新开启";lastStatus=status;stopSelf();return START_NOT_STICKY;}
        final long ticket=++revision;launchBlocked=false;loaded=false;audioToken=-1;gate.stop();status="正在加载本地唤醒模型…";
        final String word=getSharedPreferences("voice",0).getString("wakeWord",WakeWords.DEFAULT);
        final String sensitivity=getSharedPreferences("voice",0).getString("wakeSensitivity","balanced");
        io.execute(()->{
            if(nextTick!=null)nextTick.cancel(false);closeAudio();if(model!=null){model.close();model=null;}
            try{
                String grammar=WakeModel.compile(this,word);WakeModel fresh=new WakeModel(this,grammar,sensitivity);
                if(closed||ticket!=revision){fresh.close();return;}model=fresh;loadedWord=word;loaded=true;failures=0;
                main.post(this::refreshState);schedule(0);
            }catch(Exception|LinkageError failure){status="本地唤醒初始化失败，请检查系统兼容性或更换唤醒词";lastStatus=status;main.post(()->{if(ticket==revision)stopSelf();});}
        });
        main.removeCallbacks(heartbeat);main.post(heartbeat);return START_NOT_STICKY;
    }
    private boolean eligible(){
        return !closed&&!launchBlocked&&foreground&&loaded&&getSharedPreferences("voice",0).getBoolean("wakeEnabled",false)&&loadedWord.equals(getSharedPreferences("voice",0).getString("wakeWord",WakeWords.DEFAULT))&&PetService.wakeVisible()&&Settings.canDrawOverlays(this)&&getSystemService(PowerManager.class).isInteractive()&&!getSystemService(KeyguardManager.class).isKeyguardLocked()&&voiceOwners.isEmpty()&&speechOwners.isEmpty()&&!VoiceCaptureActivity.isActive()&&!OutsideCameraActivity.isActive()&&!AiController.get(this).cloudAuthUi()&&!AiController.get(this).wakeManualBusy()&&inputRoute.allowedMode()&&SystemClock.uptimeMillis()>=conflictUntil&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
    }
    private void refreshState(){
        if(closed)return;
        audioToken=gate.update(eligible(),SystemClock.uptimeMillis());
        if(!loaded)return;
        if(launchBlocked){status="系统未打开收音面板，请点击通知直接说话或重新保存设置";return;}
        if(SystemClock.uptimeMillis()<conflictUntil)status="麦克风被系统或其他应用占用，稍后重试";
        else if(!getSystemService(PowerManager.class).isInteractive()||getSystemService(KeyguardManager.class).isKeyguardLocked())status="锁屏暂停唤醒";
        else if(!voiceOwners.isEmpty()||!speechOwners.isEmpty()||VoiceCaptureActivity.isActive())status="语音会话中，暂停等待唤醒";
        else if(AiController.get(this).wakeManualBusy())status="正在处理对话，暂缓唤醒";
        else if(!PetService.wakeVisible())status="桌宠暂不可见，暂停唤醒";
        else if(!inputRoute.allowedMode())status="通话或其他语音应用使用音频，暂停唤醒";
        else if(audioToken>=0)status=(recording?inputRoute.actual()+" · 本地等待唤醒，不上传环境录音":inputRoute.status());
        else status="暂缓唤醒，等待当前操作结束";
    }
    private final Runnable heartbeat=new Runnable(){@Override public void run(){if(closed)return;refreshState();if(!status.equals(notificationText)){notificationText=status;try{getSystemService(NotificationManager.class).notify(18,notice());}catch(RuntimeException ignored){}}main.postDelayed(this,1000);}};
    private void schedule(long delay){if(!closed&&!io.isShutdown())try{if(nextTick!=null&&!nextTick.isDone())nextTick.cancel(false);nextTick=io.schedule(this::audioTick,delay,TimeUnit.MILLISECONDS);}catch(RejectedExecutionException ignored){}}
    @SuppressWarnings("MissingPermission")
    private void audioTick(){
        if(closed||!loaded||model==null)return;int token=audioToken;
        if(token<0||SystemClock.uptimeMillis()<conflictUntil){closeAudio();schedule(500);return;}
        try{
            long now=SystemClock.uptimeMillis();
            if(!inputRoute.prepare(getSharedPreferences("voice",0).getString("wakeInput","auto"),now)){closeRecorder();schedule(100);return;}
            if(microphone!=null&&microphoneRoute!=inputRoute.generation())closeRecorder();
            if(microphone==null){
                RuntimeException failure=null;
                for(int rate:inputRoute.bluetooth()?new int[]{16000,8000}:new int[]{16000}){
                    try{
                        int minimum=AudioRecord.getMinBufferSize(rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);if(minimum<=0)throw new IllegalStateException();
                        microphone=new AudioRecord(inputRoute.source(),rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(minimum,6400));
                        if(microphone.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException();
                        AudioDeviceInfo preferred=inputRoute.preferred();if(preferred!=null&&!microphone.setPreferredDevice(preferred))throw new IllegalStateException();
                        silenced=false;audioSession=microphone.getAudioSessionId();microphone.startRecording();sampleRate=rate;microphoneRoute=inputRoute.generation();openedAt=now;inputRoute.recorderOpened();failure=null;break;
                    }catch(RuntimeException unavailable){failure=unavailable;closeRecorder();}
                }
                if(failure!=null){if(inputRoute.bluetooth()){inputRoute.failed(now,"蓝牙麦克风无法启动");schedule(250);return;}throw failure;}
            }
            if(silenced){closeAudio();schedule(500);return;}
            if(!inputRoute.confirm(microphone,openedAt,now)){used=0;recording=false;microphone.read(pcm,0,WakeAudioPolicy.frame(sampleRate),AudioRecord.READ_NON_BLOCKING);schedule(50);return;}
            recording=true;
            int frame=WakeAudioPolicy.frame(sampleRate);int count=microphone.read(pcm,used,frame-used,AudioRecord.READ_NON_BLOCKING);if(count<0)throw new IllegalStateException();used+=count;
            if(used==frame){used=0;String keyword=model.feed(WakeAudioPolicy.modelPcm(pcm,sampleRate,converted),1600);if(!keyword.isEmpty()){if(keyword.equals(WakeWords.label(loadedWord))){closeRecorder();main.post(()->wake(token,keyword));return;}else model.reset();}}
            failures=0;schedule(20);
        }catch(RuntimeException|LinkageError failure){closeAudio();conflictUntil=SystemClock.uptimeMillis()+5000;status="本地收音暂不可用，请检查麦克风权限或其他应用占用";if(++failures>=3){lastStatus=status;main.post(this::stopSelf);}else schedule(1000);}
    }
    private void wake(int token,String keyword){
        try{
            if(!eligible()||!keyword.equals(WakeWords.label(loadedWord))||!gate.hit(token,SystemClock.uptimeMillis()))return;
            audioToken=-1;wakeCount++;lastWakeAt=System.currentTimeMillis();status="已唤醒，正在进入语音识别…";
            try{startActivity(new Intent(this,VoiceCaptureActivity.class).putExtra("wakeWord",keyword).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP));}
            catch(RuntimeException restricted){launchBlocked=true;status="系统限制后台打开收音面板，请点击通知里的直接说话";}
            final long expected=wakeCount;main.postDelayed(()->{if(!closed&&wakeCount==expected&&lastPanelWake<expected){launchBlocked=true;refreshState();}},5000);
        }finally{try{io.execute(()->{closeAudio();schedule(500);});}catch(RejectedExecutionException ignored){}}
    }
    private void closeAudio(){closeRecorder();if(inputRoute!=null)inputRoute.close();}
    private void closeRecorder(){
        AudioRecord old=microphone;microphone=null;audioSession=-1;recording=false;used=0;
        if(old!=null){try{old.stop();}catch(RuntimeException ignored){}old.release();if(model!=null&&!closed&&loaded)try{model.reset();}catch(RuntimeException ignored){}}
    }
    @Override public void onDestroy(){
        closed=true;foreground=false;loaded=false;audioToken=-1;revision++;gate.stop();main.removeCallbacksAndMessages(null);
        if(recordingCallback!=null)try{audio.unregisterAudioRecordingCallback(recordingCallback);}catch(RuntimeException ignored){}
        if(current==this)current=null;lastStatus=status;
        try{io.execute(()->{if(nextTick!=null)nextTick.cancel(false);closeAudio();if(model!=null){model.close();model=null;}});}catch(RejectedExecutionException ignored){}io.shutdown();
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent){return null;}
}

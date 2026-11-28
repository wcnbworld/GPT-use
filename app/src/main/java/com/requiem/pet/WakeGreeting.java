package com.requiem.pet;

import android.app.Activity;
import android.content.Context;
import android.media.*;
import android.os.*;
import android.speech.tts.*;
import java.util.*;
import java.util.function.Consumer;
import org.json.JSONObject;

/** Bounded, explicit wake acknowledgement. No automatic reply reading or volume changes. */
final class WakeGreeting implements AutoCloseable {
    private final Activity activity;private final Handler main=new Handler(Looper.getMainLooper());
    private final WakeGreetingFlow flow;private final Consumer<String> status;private final AudioManager audio;
    private final AudioAttributes attributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
    private TextToSpeech engine;private AudioFocusRequest focus;private boolean closed,terminal;private Runnable finished;
    static JSONObject snapshot(Context context){android.content.SharedPreferences p=context.getSharedPreferences("voice",0);return JsonData.object("stage",p.getString("greetingStage","none"),"status",p.getString("greetingStatus","尚未播放唤醒回应"),"at",p.getLong("greetingAt",0),"volume",p.getInt("greetingVolume",-1),"maxVolume",p.getInt("greetingMaxVolume",-1),"engine",p.getString("greetingEngine",""));}
    WakeGreeting(Activity activity,Runnable listen,Consumer<String> status){
        this.activity=activity;this.status=status;audio=activity.getSystemService(AudioManager.class);
        flow=new WakeGreetingFlow(new WakeGreetingFlow.Player(){
            @Override public void play(Runnable done){startSpeech(done);}
            @Override public void timeout(){failure("语音初始化或播放超过6秒，已停止并转为聆听",true);}
            @Override public void stop(){releaseSpeech();}
        },new WakeGreetingFlow.Timer(){
            @Override public void after(long delay,Runnable action){main.postDelayed(action,delay);}
            @Override public void clear(){main.removeCallbacksAndMessages(null);}
        },()->{close();if(!activity.isFinishing()&&!activity.isDestroyed())listen.run();});
    }
    private void record(String stage,String message){
        activity.getSharedPreferences("voice",0).edit().putString("greetingStage",stage).putString("greetingStatus",message).putLong("greetingAt",System.currentTimeMillis()).apply();status.accept(message);
    }
    void start(){WakeWordService.withVoice(this,()->{if(!closed)flow.start();});}
    private void startSpeech(Runnable done){
        finished=done;WakeWordService.speechState(this,true);record("preparing","正在准备系统中文语音…");
        try{
            int volume=audio.getStreamVolume(AudioManager.STREAM_MUSIC),max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            activity.getSharedPreferences("voice",0).edit().putInt("greetingVolume",volume).putInt("greetingMaxVolume",max).putString("greetingEngine","").apply();
            if(volume==0){failure("媒体音量为0，请先调高媒体音量后试听",true);return;}
            engine=new TextToSpeech(activity.getApplicationContext(),result->main.post(()->initialize(result)));
        }catch(RuntimeException unavailable){failure("系统中文语音引擎无法启动，请在系统语音设置中检查",true);}
    }
    private void initialize(int result){
        if(closed||engine==null||finished==null)return;
        try{
            String name=engine.getDefaultEngine();activity.getSharedPreferences("voice",0).edit().putString("greetingEngine",name==null?"":name).apply();
            if(result!=TextToSpeech.SUCCESS){failure("系统语音引擎初始化失败，请检查是否已安装并启用语音引擎",true);return;}
            int language=engine.setLanguage(Locale.SIMPLIFIED_CHINESE);
            Set<Voice> voices=engine.getVoices();Voice selected=engine.getVoice();List<WakeGreetingVoices.Choice> choices=new ArrayList<>();
            if(voices!=null)for(Voice v:voices)if(v!=null&&v.getLocale()!=null)choices.add(new WakeGreetingVoices.Choice(v.getName(),v.getLocale().getLanguage(),v.getLocale().getCountry(),v.isNetworkConnectionRequired(),v.getFeatures()==null||!v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)));
            String chosen=WakeGreetingVoices.choose(choices,selected==null?"":selected.getName());boolean chosenOk=false;
            if(!chosen.isEmpty()&&voices!=null)for(Voice v:voices)if(chosen.equals(v.getName())){chosenOk=engine.setVoice(v)==TextToSpeech.SUCCESS;break;}
            if(!chosenOk&&(language==TextToSpeech.LANG_MISSING_DATA||language==TextToSpeech.LANG_NOT_SUPPORTED)){failure("系统引擎没有可用中文语音，请安装中文语音包后重试",true);return;}
            if(engine.setAudioAttributes(attributes)==TextToSpeech.ERROR){failure("系统语音引擎未接受媒体播放通道",true);return;}
            focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes).setOnAudioFocusChangeListener(change->{if(change==AudioManager.AUDIOFOCUS_LOSS||change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)failure("其他应用占用了音频，唤醒回应已停止",true);},main).build();
            if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){failure("系统未允许临时播放音频，请结束通话或其他独占音频后重试",true);return;}
            engine.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                @Override public void onStart(String id){main.post(()->{if(!closed&&finished!=null)record("playing","系统正在播放“我在”…");});}
                @Override public void onDone(String id){main.post(()->complete());}
                @Override public void onError(String id){main.post(()->failure("中文语音合成或播放失败，请检查语音包及引擎网络",true));}
                @Override public void onError(String id,int code){main.post(()->failure("中文语音合成或播放失败（代码"+code+"），请检查语音包及引擎网络",true));}
                @Override public void onStop(String id,boolean interrupted){main.post(()->failure("系统中断了唤醒回应",false));}
            });
            Bundle parameters=new Bundle();parameters.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM,AudioManager.STREAM_MUSIC);parameters.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME,1f);
            if(engine.speak("我在",TextToSpeech.QUEUE_FLUSH,parameters,"pet-wake-greeting")==TextToSpeech.ERROR)failure("系统语音引擎未接受朗读请求",true);
        }catch(RuntimeException unavailable){failure("系统语音服务异常，请检查中文语音引擎后重试",true);}
    }
    private void complete(){
        if(!closed&&finished!=null){if(!terminal){terminal=true;record("completed","系统报告播放完成；若未听到声音，请检查媒体音量和耳机输出");}Runnable done=finished;finished=null;done.run();}
    }
    private void failure(String message,boolean toast){
        if(!closed&&finished!=null&&!terminal){terminal=true;record("failed",message);if(toast)android.widget.Toast.makeText(activity,message,android.widget.Toast.LENGTH_SHORT).show();complete();}
    }
    private void releaseSpeech(){
        finished=null;TextToSpeech old=engine;engine=null;
        if(old!=null){try{old.stop();}catch(RuntimeException ignored){}try{old.shutdown();}catch(RuntimeException ignored){}}
        AudioFocusRequest owned=focus;focus=null;if(owned!=null)try{audio.abandonAudioFocusRequest(owned);}catch(RuntimeException ignored){}
        WakeWordService.speechState(this,false);
    }
    @Override public void close(){if(closed)return;closed=true;if(!terminal)record("cancelled","唤醒回应或试听已取消");flow.cancel();WakeWordService.voiceDone(this);}
}

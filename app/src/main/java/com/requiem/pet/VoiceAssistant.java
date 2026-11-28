package com.requiem.pet;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Locale;

/** Foreground, explicitly started speech input; recognition text is a draft, never a command. */
final class VoiceAssistant {
    interface Listener { void changed(); void recognized(String text); }
    private final Context context;
    private final boolean mediaOutput;
    private static volatile String chatReadStatus="";
    private static final SpeechPlaybackState PLAYBACK = new SpeechPlaybackState();
    private long playbackAttempt;

    static String playbackDescription(){return PLAYBACK.describe();}
    private void playback(SpeechPlaybackState.Phase phase){PLAYBACK.update(playbackAttempt,phase);}
    static String chatReadStatus(){return chatReadStatus;}
    private int engineGeneration;
    private final Listener listener;
    private final SharedPreferences prefs;
    private final Handler main=new Handler(Looper.getMainLooper());
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private OfflineChatSpeech offlineSpeech;
    private DoubaoChatSpeech onlineSpeech;
    private boolean listening,speaking,ready,destroyed,engineInitialized;
    private boolean reportingChatRead;
    private long outputGeneration,inputGeneration;
    private String pendingSpeech="";
    private String status="点击说话，识别后确认发送";
    private final Runnable timeout=()->{if(listening){cancelInput();status="识别超时，请重新点击说话";changed();}};

    private final Runnable speechTimeout=()->outputFailed("系统朗读启动超时，请检查文字转语音设置");
    private final Runnable offlineTimeout=()->{
        playback(SpeechPlaybackState.Phase.FAILED);stopSpeech();status="离线朗读启动超时，可以切换到系统音色";changed();
    };
    private final Runnable onlineTimeout=()->{
        playback(SpeechPlaybackState.Phase.FAILED);stopSpeech();status="豆包语音等待超时，请检查网络后重试";changed();
    };

    VoiceAssistant(Context context,Listener listener) {this(context,listener,false);}
    VoiceAssistant(Context context,Listener listener,boolean mediaOutput) {
        this.mediaOutput=mediaOutput;
        this.context=context;this.listener=listener;prefs=context.getSharedPreferences("voice",Context.MODE_PRIVATE);
    }
    static boolean floatingAutomatic(Context context){
        return context.getSharedPreferences("voice",Context.MODE_PRIVATE).getBoolean("floatingAutomatic",true);
    }
    static boolean configureFloatingAutomatic(Context context,boolean enabled){
        return context.getSharedPreferences("voice",Context.MODE_PRIVATE).edit().putBoolean("floatingAutomatic",enabled).commit();
    }
    static String floatingReadVoice(Context context){
        String voice=context.getSharedPreferences("voice",Context.MODE_PRIVATE).getString("floatingReadVoice","system");
        return ("xiaoya".equals(voice)||KokoroVoicePack.VOICE.equals(voice)||DoubaoVoiceSettings.VOICE.equals(voice))
            ? voice : "system";
    }
    static boolean configureFloatingReadVoice(Context context,String voice){
        if(KokoroVoicePack.VOICE.equals(voice)){
            if(!KokoroVoicePack.installed(context))return false;
        }else if(!"system".equals(voice)&&!"xiaoya".equals(voice)&&!DoubaoVoiceSettings.VOICE.equals(voice))return false;
        if(voice.equals(floatingReadVoice(context)))return true;
        boolean saved=context.getSharedPreferences("voice",Context.MODE_PRIVATE).edit().putString("floatingReadVoice",voice).commit();
        if(saved){
            chatReadStatus="";
            if(!KokoroVoicePack.VOICE.equals(voice))OfflineChatSpeech.releaseIdleModel();
        }
        return saved;
    }
    static boolean kokoroSmooth(Context context){
        return context.getSharedPreferences("voice",Context.MODE_PRIVATE).getBoolean("kokoroSmooth",false);
    }
    static boolean configureKokoroSmooth(Context context,boolean enabled){
        return context.getSharedPreferences("voice",Context.MODE_PRIVATE).edit().putBoolean("kokoroSmooth",enabled).commit();
    }

    static void prepareChatRead(Context context){
        if(KokoroVoicePack.VOICE.equals(floatingReadVoice(context)))OfflineChatSpeech.warmKokoro(context);
    }

    void prepareAutomaticReply(){
        if(automaticReplyEnabled())prepareChatRead(context);
    }
    boolean automaticReplyEnabled(){return prefs.getBoolean("automatic",false);}

    static boolean unlockedInteractive(Context context){
        PowerManager power=context.getSystemService(PowerManager.class);
        KeyguardManager keyguard=context.getSystemService(KeyguardManager.class);
        return power!=null&&power.isInteractive()&&keyguard!=null&&!keyguard.isKeyguardLocked();
    }
    private void ensureOutput() {
        if(destroyed||tts!=null)return;
        int engine=++engineGeneration;
        try { tts=new TextToSpeech(context.getApplicationContext(), result->main.post(()->{
            if(engine==engineGeneration)initializeOutput(result);
        })); }
        catch(RuntimeException failure){outputFailed("朗读引擎不可用，可在系统设置启用中文语音");}
    }
    boolean isSpeaking(){return speaking;}
    JSONObject snapshot(){return JsonData.object("listening",listening,"speaking",speaking,"ready",ready,"automatic",prefs.getBoolean("automatic",false),"floatingHold",prefs.getBoolean("floatingHold",true),"status",status);}
    private void changed(){if(reportingChatRead&&!destroyed)chatReadStatus=status;WakeWordService.speechState(this,!destroyed&&speaking);if(!destroyed)listener.changed();}
    void configure(boolean automatic){prefs.edit().putBoolean("automatic",automatic).apply();if(!automatic)stopSpeech();changed();}
    private void outputFailed(String message) {
        playback(SpeechPlaybackState.Phase.FAILED);
        main.removeCallbacks(speechTimeout);engineGeneration++;
        pendingSpeech="";speaking=false;ready=false;engineInitialized=false;
        TextToSpeech old=tts;tts=null;if(old!=null)try{old.shutdown();}catch(RuntimeException ignored){}
        status=message;changed();
    }
    private void initializeOutput(int result) {
        if(destroyed||tts==null)return;
        if(result!=TextToSpeech.SUCCESS){if(!pendingSpeech.isEmpty())outputFailed("朗读初始化失败，可在系统设置检查中文语音");else{TextToSpeech old=tts;tts=null;try{old.shutdown();}catch(RuntimeException ignored){}}return;}
        engineInitialized=true;
        if(pendingSpeech.isEmpty())return;
        try {
        int language=tts.setLanguage(Locale.SIMPLIFIED_CHINESE);
        if(language==TextToSpeech.LANG_MISSING_DATA||language==TextToSpeech.LANG_NOT_SUPPORTED){outputFailed("系统朗读引擎缺少中文语音，可在系统设置安装中文语音包");return;}
        int usage=mediaOutput?AudioAttributes.USAGE_MEDIA:AudioAttributes.USAGE_ASSISTANT;
        if(tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())==TextToSpeech.ERROR&&mediaOutput){
            outputFailed("系统朗读引擎未接受媒体播放通道");return;
        }
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            private void update(String id,SpeechPlaybackState.Phase phase,String message){
                main.post(()->{
                    if(destroyed||!Long.toString(outputGeneration).equals(id))return;
                    main.removeCallbacks(speechTimeout);
                    playback(phase);speaking=phase==SpeechPlaybackState.Phase.PLAYING;status=message;changed();
                });
            }
            @Override public void onStart(String id){update(id,SpeechPlaybackState.Phase.PLAYING,"正在朗读回复");}
            @Override public void onDone(String id){update(id,SpeechPlaybackState.Phase.FINISHED,"朗读结束，可以继续说话");}
            @Override public void onError(String id){update(id,SpeechPlaybackState.Phase.FAILED,"朗读失败，请检查系统语音引擎");}
            @Override public void onError(String id,int code){update(id,SpeechPlaybackState.Phase.FAILED,"系统朗读失败（代码 "+code+"）");}
        });
        ready=true;
        String queued=pendingSpeech;pendingSpeech="";
        if(!queued.isEmpty())speak(queued);else changed();
        }catch(RuntimeException failure){outputFailed("朗读引擎不可用，可在系统设置检查中文语音");}
    }
    void refreshOutput(){/* No implicit TTS startup or repeated missing-engine prompts. */}
    void startInput() {
        if(destroyed||listening)return;
        reportingChatRead=false;
        cancelInput();final long ticket=inputGeneration;
        WakeWordService.withVoice(this,()->{if(!destroyed&&ticket==inputGeneration)startInputReady();});
    }
    private void startInputReady(){
        if(destroyed||listening)return;
        stopSpeech();
        if(!SpeechRecognizer.isRecognitionAvailable(context)){WakeWordService.voiceDone(this);status="手机没有可用的语音识别服务，请在系统设置启用或安装语音识别服务";changed();return;}
        try {
            recognizer=SpeechRecognizer.createSpeechRecognizer(context);
            final SpeechRecognizer current=recognizer;
            recognizer.setRecognitionListener(new RecognitionListener(){
                private boolean valid(){return !destroyed&&listening&&recognizer==current;}
                @Override public void onReadyForSpeech(Bundle params){if(valid()){status="正在听，请说话…";changed();}}
                @Override public void onBeginningOfSpeech(){}
                @Override public void onRmsChanged(float rms){}
                @Override public void onBufferReceived(byte[] buffer){}
                @Override public void onEndOfSpeech(){if(valid()){status="正在识别…";changed();}}
                @Override public void onError(int code){if(valid()){cancelInput();status=recognitionError(code);changed();}}
                @Override public void onResults(Bundle results){
                    if(!valid())return;
                    ArrayList<String> values=results==null?null:results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    String text=values==null||values.isEmpty()?"":values.get(0);
                    cancelInput();text=VoiceText.draft(text);
                    status=text.isEmpty()?"没有识别到文字，请重试":"已识别，请检查文字后点击发送";
                    if(!text.isEmpty())listener.recognized(text);changed();
                }
                @Override public void onPartialResults(Bundle results){}
                @Override public void onEvent(int type,Bundle params){}
            });
            Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE,"zh-CN")
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,false);
            listening=true;status="正在启动语音识别…";changed();
            recognizer.startListening(intent);main.postDelayed(timeout,25000);
        }catch(SecurityException denied){cancelInput();status="请允许麦克风权限后重试";changed();}
        catch(RuntimeException failure){cancelInput();status="语音识别无法启动，请检查系统识别服务";changed();}
    }
    static String recognitionError(int code) {
        switch(code){
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:return "麦克风权限未开启，请在系统设置允许后重试";
            case SpeechRecognizer.ERROR_NO_MATCH:case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:return "没有听清，请重新点击说话";
            case SpeechRecognizer.ERROR_NETWORK:case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:return "语音识别网络不可用，请检查网络后重试";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:return "系统语音识别正在忙，请稍后重试";
            default:return "语音识别失败，请重试或检查系统语音服务";
        }
    }
    private void cancelInput(){inputGeneration++;listening=false;main.removeCallbacks(timeout);if(recognizer!=null){SpeechRecognizer old=recognizer;recognizer=null;try{old.cancel();old.destroy();}catch(RuntimeException ignored){}}WakeWordService.voiceDone(this);}
    void cancel(){reportingChatRead=false;cancelInput();status="已停止识别，输入框中的文字保留";changed();}
    void speakReply(String text){if(automaticReplyEnabled())speak(text);}
    OfflineChatSpeech startStreamingReply(String first){
        if(destroyed||!mediaOutput||!KokoroVoicePack.VOICE.equals(floatingReadVoice(context))
            ||!KokoroVoicePack.installed(context)||mediaMuted())return null;
        cancelInput();stopSpeech();
        reportingChatRead=true;
        playbackAttempt=PLAYBACK.begin("晓晓");
        return speakOffline(first,true,true);
    }

    void stopStreamingReply(OfflineChatSpeech job){
        if(offlineSpeech!=job)return;
        stopSpeech();
        status="已停止朗读";changed();
    }

    private boolean mediaMuted(){
        AudioManager audio=context.getSystemService(AudioManager.class);
        return audio!=null&&(audio.getStreamVolume(AudioManager.STREAM_MUSIC)==0||audio.isStreamMute(AudioManager.STREAM_MUSIC));
    }

    private void speakDoubao(String text){
        long ticket=++outputGeneration;
        speaking=true;status="正在请求豆包语音…";
        onlineSpeech=DoubaoChatSpeech.start(context,text,main,new DoubaoChatSpeech.Listener(){
            @Override public void retrying(){
                if(ticket!=outputGeneration||destroyed)return;
                main.removeCallbacks(onlineTimeout);
                main.postDelayed(onlineTimeout,25000);
                status="豆包服务器返回错误，正在切换连接重试…";changed();
            }
            @Override public void started(){
                if(ticket!=outputGeneration||destroyed)return;
                main.removeCallbacks(onlineTimeout);
                PetRepository.replyPresence(context,onlineSpeech,true);
                playback(SpeechPlaybackState.Phase.PLAYING);
                status="豆包正在朗读";changed();
            }
            @Override public void finished(String error){
                if(ticket!=outputGeneration||destroyed)return;
                main.removeCallbacks(onlineTimeout);
                PetRepository.replyPresence(context,onlineSpeech,false);
                playback(error.isEmpty()?SpeechPlaybackState.Phase.FINISHED:SpeechPlaybackState.Phase.FAILED);
                onlineSpeech=null;speaking=false;
                status=error.isEmpty()?"豆包朗读结束":error;changed();
            }
        });
        main.postDelayed(onlineTimeout,25000);
        changed();
    }

    private OfflineChatSpeech speakOffline(String text,boolean kokoro,boolean streaming){
        String name=kokoro?"晓晓":"小雅";
        long ticket=++outputGeneration;
        speaking=true;status="正在准备"+name+"朗读…";
        OfflineChatSpeech.Listener output=new OfflineChatSpeech.Listener(){
            @Override public void started(){
                if(ticket!=outputGeneration||destroyed)return;
                main.removeCallbacks(offlineTimeout);
                playback(SpeechPlaybackState.Phase.PLAYING);
                status=name+"正在朗读";changed();
            }
            @Override public void finished(String error){
                if(ticket!=outputGeneration||destroyed)return;
                main.removeCallbacks(offlineTimeout);
                playback(error.isEmpty()?SpeechPlaybackState.Phase.FINISHED:SpeechPlaybackState.Phase.FAILED);
                offlineSpeech=null;speaking=false;
                status=error.isEmpty()?name+"朗读结束":error;changed();
            }
        };
        boolean smooth=kokoro&&kokoroSmooth(context);
        offlineSpeech=streaming?OfflineChatSpeech.stream(context,smooth,text,main,output)
            :OfflineChatSpeech.start(context,kokoro,smooth,text,main,output);
        main.postDelayed(offlineTimeout,kokoro?45000:25000);
        changed();
        return offlineSpeech;
    }
    void speak(String raw) {
        if(destroyed)return;
        String text=VoiceText.spoken(raw);
        reportingChatRead=mediaOutput;
        if(text.isEmpty()){
            if(reportingChatRead){status="这条回复没有可朗读的文字";changed();}
            return;
        }
        cancelInput();stopSpeech();
        String voice=mediaOutput?floatingReadVoice(context):"system";
        boolean doubao=DoubaoVoiceSettings.VOICE.equals(voice);
        boolean kokoro=KokoroVoicePack.VOICE.equals(voice);
        boolean xiaoya="xiaoya".equals(voice);
        playbackAttempt=PLAYBACK.begin(doubao?"豆包":kokoro?"晓晓":xiaoya?"小雅":"系统");
        if(mediaOutput&&mediaMuted()){
            playback(SpeechPlaybackState.Phase.MUTED);
            status="媒体音量为零或已静音，请调高媒体音量";changed();return;
        }
        if(doubao){speakDoubao(text);return;}
        if(kokoro&&!KokoroVoicePack.installed(context)){
            playback(SpeechPlaybackState.Phase.FAILED);
            status="晓晓音色不可用，请在语音设置下载";changed();return;
        }
        if(kokoro||xiaoya){speakOffline(text,kokoro,false);return;}
        if(!ready){pendingSpeech=text;speaking=true;status="正在准备朗读…";changed();
            if(mediaOutput)main.postDelayed(speechTimeout,15000);
            if(tts==null)ensureOutput();else if(engineInitialized)initializeOutput(TextToSpeech.SUCCESS);
            return;}
        outputGeneration++;speaking=true;status="正在准备朗读…";
        Bundle parameters=null;
        if(mediaOutput){
            parameters=new Bundle();
            parameters.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM,AudioManager.STREAM_MUSIC);
            parameters.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME,1f);
        }
        try {
            if(tts.speak(text,TextToSpeech.QUEUE_FLUSH,parameters,Long.toString(outputGeneration))==TextToSpeech.ERROR){
                playback(SpeechPlaybackState.Phase.FAILED);speaking=false;status="朗读失败，请检查系统语音引擎";
            }else if(mediaOutput)main.postDelayed(speechTimeout,15000);
        }
        catch(RuntimeException failure){playback(SpeechPlaybackState.Phase.FAILED);speaking=false;status="朗读服务不可用，请重试";}
        changed();
    }
    void stopSpeech(){
        playback(SpeechPlaybackState.Phase.STOPPED);playbackAttempt=0;
        main.removeCallbacks(speechTimeout);main.removeCallbacks(offlineTimeout);main.removeCallbacks(onlineTimeout);
        WakeWordService.speechState(this,false);pendingSpeech="";outputGeneration++;speaking=false;
        if(offlineSpeech!=null){offlineSpeech.cancel();offlineSpeech=null;}
        if(onlineSpeech!=null){
            onlineSpeech.cancel();
            PetRepository.replyPresence(context,onlineSpeech,false);
            onlineSpeech=null;
        }
        if(tts!=null)try{tts.stop();}catch(RuntimeException ignored){}
    }
    void stop(){reportingChatRead=false;cancelInput();stopSpeech();status="已停止语音";changed();}
    void destroy(){destroyed=true;cancelInput();stopSpeech();main.removeCallbacksAndMessages(null);if(tts!=null){try{tts.shutdown();}catch(RuntimeException ignored){}tts=null;}}
}

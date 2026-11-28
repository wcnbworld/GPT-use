package com.requiem.pet;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;

/** Small foreground microphone window over the current app; never opens the main control center. */
public final class VoiceCaptureActivity extends Activity {
    private static volatile boolean active;
    private static volatile VoiceCaptureActivity current;
    private int captureHides;
    private float captureAlpha=1f;
    static boolean isActive(){return active;}
    private VoiceAssistant voice;
    private WakeGreeting greeting;private boolean wakeGreetingHandled;
    private AiController ai;
    private TextView status,transcript;
    private Button operationSettings,speak;private LinearLayout phoneSuggestionRows;private boolean offerVisible;
    private final Handler main=new Handler(Looper.getMainLooper());
    private boolean started,waiting,reading,heardRead,destroyed;
    private VoiceSubmission submission=new VoiceSubmission();
    private String phase="input";
    private TaskCommand pendingTask;
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);wakeGreetingHandled=saved!=null&&saved.getBoolean("wakeGreetingHandled",false);current=this;active=true;WakeWordService.voicePanelChanged();ai=AiController.get(this);ai.userActive();
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(16),dp(12),dp(16),dp(12));
        GradientDrawable background=new GradientDrawable();background.setColor(PetTheme.PANEL);background.setCornerRadius(dp(16));body.setBackground(background);
        TextView title=new TextView(this);title.setText("和"+PetRepository.get(this).petName()+"说话");title.setTextColor(PetTheme.INK);title.setTextSize(16);body.addView(title);
        status=new TextView(this);status.setTextSize(14);status.setTextColor(PetTheme.MUTED);status.setPadding(0,dp(10),0,dp(6));status.setText("正在准备收音…");status.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);body.addView(status);
        transcript=new TextView(this);transcript.setTextSize(14);transcript.setTextColor(PetTheme.INK);transcript.setMaxLines(3);transcript.setEllipsize(TextUtils.TruncateAt.END);body.addView(transcript);
        phoneSuggestionRows=new LinearLayout(this);phoneSuggestionRows.setOrientation(LinearLayout.VERTICAL);body.addView(phoneSuggestionRows);
        LinearLayout controls=new LinearLayout(this);
        speak=control("说话");speak.setOnClickListener(v->beginSpeaking());controls.addView(speak,new LinearLayout.LayoutParams(0,dp(48),1));
        Button close=control("取消 / 停止");close.setOnClickListener(v->{closeGreeting();submission.cancel();if(waiting)ai.cancel();if(voice!=null)voice.stop();finish();});
        LinearLayout.LayoutParams closeLayout=new LinearLayout.LayoutParams(0,dp(48),1);closeLayout.leftMargin=dp(8);controls.addView(close,closeLayout);body.addView(controls);
        operationSettings=new Button(this);operationSettings.setText("开启手机操作权限");operationSettings.setVisibility(android.view.View.GONE);
        operationSettings.setOnClickListener(v->{try{startActivity(new android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));finish();}catch(RuntimeException failure){status.setText("请在系统设置搜索无障碍，开启桌宠软件手机操作服务");}});body.addView(operationSettings);
        setContentView(body);
        WindowManager.LayoutParams params=getWindow().getAttributes();params.width=Math.min(dp(290),getResources().getDisplayMetrics().widthPixels-dp(24));params.height=WindowManager.LayoutParams.WRAP_CONTENT;params.gravity=Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL;params.y=dp(48);params.dimAmount=0;getWindow().setAttributes(params);
        voice=new VoiceAssistant(this,new VoiceAssistant.Listener(){
            @Override public void changed(){
                if(destroyed||isFinishing())return;
                JSONObject snapshot=voice==null?null:voice.snapshot();if(snapshot==null)return;
                updateSpeakButton();
                if("input".equals(phase))status.setText(snapshot.optString("status"));
                if(reading){
                    status.setText(snapshot.optString("status"));
                    if(snapshot.optBoolean("speaking"))heardRead=true;
                    else if(heardRead){reading=false;if(!offerVisible)main.postDelayed(()->finish(),600);else status.setText("可选择下方设置入口，或继续说话");}
                }
            }
            @Override public void recognized(String text){sendRecognized(text);}
        });
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},51);
    }
    private Button control(String label){
        Button button=new Button(this);button.setText(label);button.setTextSize(15);button.setTextColor(PetTheme.ACCENT);button.setAllCaps(false);button.setMinWidth(0);button.setMinimumWidth(0);button.setPadding(dp(8),0,dp(8),0);
        GradientDrawable background=new GradientDrawable();background.setColor(PetTheme.SOFT);background.setCornerRadius(dp(12));background.setStroke(dp(1),PetTheme.LINE);button.setBackground(background);button.setBackgroundTintList(null);return button;
    }
    private void updateSpeakButton(){
        if(speak==null)return;
        boolean listening=voice!=null&&voice.snapshot().optBoolean("listening");
        speak.setEnabled(!waiting&&pendingTask==null&&!listening&&greeting==null&&!destroyed&&!isFinishing());
    }
    private void beginSpeaking(){
        if(waiting||pendingTask!=null||destroyed||isFinishing()||voice==null)return;
        closeGreeting();main.removeCallbacksAndMessages(null);submission.cancel();reading=false;heardRead=false;voice.stop();
        offerVisible=false;if(phoneSuggestionRows!=null)phoneSuggestionRows.removeAllViews();
        submission=new VoiceSubmission();phase="input";started=false;transcript.setText("");operationSettings.setVisibility(android.view.View.GONE);
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},51);
        else startWhenReady();
        updateSpeakButton();
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)startWhenReady();}
    private void startWhenReady(){
        if(started||isFinishing()||destroyed||voice==null||!hasWindowFocus()||checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)return;
        started=true;
        if(!wakeGreetingHandled&&getSharedPreferences("voice",0).getBoolean("wakeGreeting",true)){
            wakeGreetingHandled=true;phase="greeting";
            greeting=new WakeGreeting(this,()->{greeting=null;phase="input";if(hasWindowFocus())voice.startInput();else started=false;updateSpeakButton();},text->{if(!destroyed&&!isFinishing())status.setText(text);});
            greeting.start();updateSpeakButton();
        }else voice.startInput();
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
        if(request==52){TaskCommand command=pendingTask;pendingTask=null;if(command!=null&&!isFinishing())completeTask(command);return;}
        if(request==51){if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)startWhenReady();else{status.setText("未允许麦克风，未录音或发送消息");main.postDelayed(()->finish(),1800);}}
    }
    private void sendRecognized(String text){
        if(isFinishing()||destroyed)return;
        String prompt=submission.accept(text);if(prompt.isEmpty())return;
        if(TaskCommand.matches(prompt)){
            phase="reminder";transcript.setText(prompt);
            try{
                TaskCommand command=TaskCommand.parse(prompt,System.currentTimeMillis(),java.time.ZoneId.systemDefault());
                if(command.due>0&&android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){pendingTask=command;updateSpeakButton();requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},52);}
                else completeTask(command);
            } catch(IllegalArgumentException failure){status.setText(failure.getMessage());updateSpeakButton();PetService.timerNotice(failure.getMessage());}
            return;
        }
        waiting=true;updateSpeakButton();phase="waiting";transcript.setText(prompt);status.setText("已识别，正在发送并等待回复…");
        boolean attachScreen=VoiceScreenRequest.attach(ai.togetherActive(),prompt);
        if(attachScreen)status.setText("已识别，正在读取当前画面并发送…");
        ai.send(this,prompt,attachScreen,(reply,error)->{
            waiting=false;updateSpeakButton();
            if(destroyed||isFinishing())return;
            if(!hasWindowFocus()){finish();return;}
            phase="reply";
            if(!error.isEmpty()){status.setText(error);updateSpeakButton();if(LocalCommand.classify(prompt)==LocalCommand.Kind.PHONE&&!PhoneControlService.available())operationSettings.setVisibility(android.view.View.VISIBLE);return;}
            if(reply.isEmpty()){status.setText("这次没有收到回复，请稍后重试");return;}
            transcript.setText(reply);status.setText("已收到回复");
            renderPhoneSuggestions();
            if(PetService.readVoiceCaptureReply(reply)){
                if(!offerVisible)main.postDelayed(()->finish(),600);
                return;
            }
            reading=true;voice.speakReply(reply);
            if(!voice.snapshot().optBoolean("speaking")){reading=false;if(!offerVisible)main.postDelayed(()->finish(),1800);}
        });
    }
    private void renderPhoneSuggestions(){
        phoneSuggestionRows.removeAllViews();org.json.JSONArray offers=ai.snapshot().optJSONArray("phoneSuggestions");offerVisible=offers!=null&&offers.length()>0;
        if(offers!=null)for(int i=0;i<Math.min(2,offers.length());i++){JSONObject offer=offers.optJSONObject(i);if(offer==null)continue;String token=offer.optString("id");Button action=control(offer.optString("label"));
            action.setOnClickListener(v->{if(voice!=null)voice.stop();ai.acceptPhoneSuggestion(this,token,(reply,error)->{if(error.isEmpty())finish();else status.setText(error);});});
            phoneSuggestionRows.addView(action,new LinearLayout.LayoutParams(-1,dp(44)));
        }
    }
    static boolean hasCaptureWindow(){VoiceCaptureActivity owner=current;return active&&owner!=null&&!owner.destroyed&&!owner.isFinishing()&&owner.getWindow()!=null&&owner.getWindow().getAttributes().alpha>0;}
    /** Main-thread capture lease. Multiple captures cannot restore a still-hidden microphone window. */
    static Runnable hideForScreenCapture(){
        VoiceCaptureActivity owner=current;if(!active||owner==null||owner.destroyed||owner.isFinishing()||owner.getWindow()==null)return ()->{};
        WindowManager.LayoutParams attrs=owner.getWindow().getAttributes();
        if(owner.captureHides==0){owner.captureAlpha=attrs.alpha;attrs.alpha=0;try{owner.getWindow().setAttributes(attrs);}catch(RuntimeException failure){attrs.alpha=owner.captureAlpha;try{owner.getWindow().setAttributes(attrs);}catch(RuntimeException ignored){}throw failure;}}
        owner.captureHides++;
        java.util.concurrent.atomic.AtomicBoolean restored=new java.util.concurrent.atomic.AtomicBoolean();
        return ()->{if(!restored.compareAndSet(false,true))return;owner.captureHides=Math.max(0,owner.captureHides-1);
            if(owner.captureHides==0&&current==owner&&!owner.destroyed&&!owner.isFinishing()&&owner.getWindow()!=null){WindowManager.LayoutParams original=owner.getWindow().getAttributes();original.alpha=owner.captureAlpha;try{owner.getWindow().setAttributes(original);}catch(RuntimeException ignored){/* Window already detached; never crash a completed capture. */}}
        };
    }
    private void completeTask(TaskCommand command){
        updateSpeakButton();ai.completeLocalTask(command,(reply,error)->{
            if(isFinishing()||destroyed)return;
            String result=error.isEmpty()?reply:error;status.setText(result);Toast.makeText(this,result,Toast.LENGTH_LONG).show();PetService.timerNotice(result);
            if(error.isEmpty())main.postDelayed(()->finish(),2400);else updateSpeakButton();
        });
    }
    private void closeGreeting(){if(greeting!=null){greeting.close();greeting=null;}}
    @Override protected void onSaveInstanceState(Bundle state){state.putBoolean("wakeGreetingHandled",wakeGreetingHandled);super.onSaveInstanceState(state);}
    @Override protected void onResume(){super.onResume();current=this;active=true;WakeWordService.voicePanelChanged();}
    @Override protected void onPause(){closeGreeting();if(voice!=null)voice.stop();if(current==this){active=false;WakeWordService.voicePanelChanged();}super.onPause();}
    @Override public void onBackPressed(){closeGreeting();submission.cancel();if(waiting)ai.cancel();super.onBackPressed();}
    @Override protected void onDestroy(){closeGreeting();submission.cancel();destroyed=true;if(current==this){current=null;active=false;}main.removeCallbacksAndMessages(null);if(voice!=null){voice.destroy();voice=null;}WakeWordService.voicePanelChanged();super.onDestroy();}
}

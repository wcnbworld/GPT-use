package com.requiem.pet;

import android.app.Activity;
import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.InputFilter;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import org.json.JSONObject;
import java.util.concurrent.*;

/** Exported SEND/PROCESS_TEXT entry. Nothing is uploaded until the user asks a question. */
public final class SharedAskActivity extends Activity {
    private AiController ai;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService reader=Executors.newSingleThreadExecutor();
    private Future<?> preparation;
    private SharedPageReader pageReader;
    private TextView status,result;
    private EditText question;
    private Button send,close;
    private final java.util.List<Button> shortcuts=new java.util.ArrayList<>();
    private String text="";
    private volatile String image;
    private ImageView imagePreview;
    private android.graphics.Bitmap previewBitmap;
    private Uri imageUri;
    private boolean waiting,destroyed,aiSubmitted;
    private TextView sourcePreview;
    private LinearLayout choices;
    private int turn,aiTicket=-1;
    private String lastPreview="";
    private final Runnable poll=new Runnable(){public void run(){if(destroyed)return;ai.inputActive("shared-ask",hasWindowFocus());if(waiting&&aiSubmitted){JSONObject state=ai.replyProgress();String partial=state.optString("partialReply"),phase=state.optString("requestPhase");if(!phase.isEmpty())status.setText(phase);if(!partial.isEmpty()&&!partial.equals(lastPreview)&&PetService.replyAvailable()){lastPreview=partial;PetService.chatPartial(partial,state.optInt("streamToken"));}}main.postDelayed(this,1000);}};
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);setResult(RESULT_CANCELED);ai=AiController.get(this);ai.userActive();
        String incomingError="";
        try{
            Intent intent=getIntent();String action=intent==null?"":intent.getAction();
            if(Intent.ACTION_PROCESS_TEXT.equals(action)){CharSequence selected=intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);text=SharedAsk.validateText(selected==null?"":selected.toString());}
            else if(Intent.ACTION_SEND.equals(action)){
                CharSequence body=intent.getCharSequenceExtra(Intent.EXTRA_TEXT);String subject=intent.getStringExtra(Intent.EXTRA_SUBJECT);
                if(body==null){String html=intent.getStringExtra(Intent.EXTRA_HTML_TEXT);if(html!=null){if(html.length()>100000)throw new IllegalArgumentException("分享内容过长，请缩短后重试");body=SharedPageReader.extract(html);}}
                text=SharedAsk.combine(subject,body==null?"":body.toString());
                String mime=intent.getType();
                if(mime!=null&&mime.startsWith("image/")){Object extra=Build.VERSION.SDK_INT>=33?intent.getParcelableExtra(Intent.EXTRA_STREAM,Uri.class):intent.getParcelableExtra(Intent.EXTRA_STREAM);if(extra instanceof Uri)imageUri=(Uri)extra;
                    if(imageUri==null&&intent.getClipData()!=null&&intent.getClipData().getItemCount()==1)imageUri=intent.getClipData().getItemAt(0).getUri();
                    if(imageUri==null||!"content".equals(imageUri.getScheme()))throw new IllegalArgumentException("没有收到有效图片，请从原App重新分享单张图片");
                }else if(mime!=null&&!mime.equals("text/plain")&&!mime.equals("text/html"))throw new IllegalArgumentException("当前支持分享文字、链接或单张图片");
            }else throw new IllegalArgumentException("请从文字选择菜单或系统分享菜单打开“问桌宠”");
            if(text.isEmpty()&&imageUri==null)throw new IllegalArgumentException("没有收到内容，请重新选择文字或分享");
        }catch(RuntimeException failure){incomingError=failure instanceof IllegalArgumentException&&failure.getMessage()!=null?failure.getMessage():"分享内容无法读取，请从原App重新分享";}
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(16),dp(12),dp(16),dp(12));GradientDrawable background=new GradientDrawable();background.setColor(PetTheme.PANEL);background.setCornerRadius(dp(18));body.setBackground(background);
        TextView title=label("问"+PetRepository.get(this).petName(),17,PetTheme.INK);body.addView(title);
        TextView preview=label(imageUri!=null?"已收到一张图片"+(text.isEmpty()?"":"\n"+text):text,12,PetTheme.MUTED);preview.setMaxLines(4);preview.setEllipsize(android.text.TextUtils.TruncateAt.END);preview.setPadding(0,dp(10),0,dp(8));body.addView(preview);sourcePreview=preview;
        if(imageUri!=null){imagePreview=new ImageView(this);imagePreview.setScaleType(ImageView.ScaleType.FIT_CENTER);imagePreview.setContentDescription("本次分享图片预览");body.addView(imagePreview,new LinearLayout.LayoutParams(-1,dp(96)));}
        choices=new LinearLayout(this);for(String action:new String[]{"值得买吗","总结一下","解释一下"}){Button button=button(action);button.setMinimumHeight(dp(42));shortcuts.add(button);LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(0,-2,1);layout.rightMargin=dp(4);choices.addView(button,layout);button.setOnClickListener(v->{question.setText(action);submit();});}body.addView(choices);
        question=new EditText(this);question.setTextSize(15);question.setTextColor(PetTheme.INK);question.setHint("想问什么？也可以直接点上方问题");question.setMinLines(1);question.setMaxLines(3);question.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);question.setFilters(new InputFilter[]{new InputFilter.LengthFilter(SharedAsk.MAX_QUESTION)});question.setImeOptions(EditorInfo.IME_ACTION_SEND|EditorInfo.IME_FLAG_NO_EXTRACT_UI);question.setOnEditorActionListener((v,action,event)->{if(action==EditorInfo.IME_ACTION_SEND||event!=null&&event.getKeyCode()==KeyEvent.KEYCODE_ENTER&&event.getAction()==KeyEvent.ACTION_UP&&!event.isShiftPressed()){submit();return true;}return false;});if(saved!=null)question.setText(saved.getString("question",""));body.addView(question);
        status=label(incomingError.isEmpty()?"点击快捷问题或发送后，内容才会交给已配置的模型。链接会尝试读取公开正文。":incomingError,11,PetTheme.MUTED);status.setPadding(0,dp(8),0,dp(6));status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);body.addView(status);
        result=label("",14,PetTheme.INK);result.setTextIsSelectable(true);result.setVisibility(View.GONE);body.addView(result);
        LinearLayout controls=new LinearLayout(this);close=button("关闭");close.setOnClickListener(v->{cancelTurn();finish();});send=button("发送");send.setOnClickListener(v->submit());controls.addView(close,new LinearLayout.LayoutParams(0,dp(44),1));LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(0,dp(44),1);right.leftMargin=dp(8);controls.addView(send,right);body.addView(controls);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(body,new ScrollView.LayoutParams(-1,-2));setContentView(scroll);getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);getWindow().setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);WindowManager.LayoutParams params=getWindow().getAttributes();params.dimAmount=0;params.y=dp(12);getWindow().setAttributes(params);getWindow().setLayout(Math.min(dp(440),getResources().getDisplayMetrics().widthPixels-dp(24)),Math.min(dp(420),getResources().getDisplayMetrics().heightPixels*3/4));
        scroll.getViewTreeObserver().addOnGlobalLayoutListener(()->{if(destroyed||isFinishing())return;android.graphics.Rect visible=new android.graphics.Rect();scroll.getWindowVisibleDisplayFrame(visible);if(visible.bottom<=0)return;int max=Math.min(dp(waiting?170:420),getResources().getDisplayMetrics().heightPixels*3/4);int height=Math.max(dp(96),Math.min(max,visible.bottom-dp(40)));WindowManager.LayoutParams layout=getWindow().getAttributes();if(layout.height!=height)getWindow().setLayout(Math.min(dp(440),getResources().getDisplayMetrics().widthPixels-dp(24)),height);});
        if(!incomingError.isEmpty()){send.setEnabled(false);question.setEnabled(false);for(Button button:shortcuts)button.setEnabled(false);}
        if(imageUri!=null&&incomingError.isEmpty())reader.execute(()->{try{image=SharedImage.read(this,imageUri);android.graphics.Bitmap previewImage=SharedImage.preview(image);main.post(()->{if(destroyed){if(previewImage!=null)previewImage.recycle();return;}previewBitmap=previewImage;imagePreview.setImageBitmap(previewBitmap);});}catch(Exception|OutOfMemoryError failure){main.post(()->{if(!destroyed)status.setText(failure instanceof IllegalArgumentException?failure.getMessage():"图片暂时无法读取，请重新分享");});}});
        if(PetService.wanted(this))PetService.resumeWanted(this);main.post(poll);
    }
    private void submit(){
        if(waiting||destroyed||isFinishing())return;String ask=question.getText().toString().trim();if(ask.isEmpty()){status.setText("写一个问题，或点上方快捷问题");return;}
        try{ai.validateSharedSource(text);if(ask.length()>SharedAsk.MAX_QUESTION)throw new IllegalArgumentException("问题过长");ai.validateSharedSource(ask);}catch(IllegalArgumentException sensitive){status.setText(sensitive.getMessage());return;}
        waiting=true;aiSubmitted=false;setWaiting(true);status.setText(imageUri!=null?"正在读取分享图片…":"正在准备分享内容…");result.setVisibility(View.GONE);ai.inputActive("shared-ask",true);ai.userActive();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(question.getWindowToken(),0);
        int ticket=++turn;pageReader=new SharedPageReader();SharedPageReader reading=pageReader;
        preparation=reader.submit(()->{try{
            String picture=image;if(imageUri!=null&&picture==null)picture=SharedImage.read(this,imageUri);
            if(Thread.currentThread().isInterrupted())return;
            SharedPageReader.Result page=reading.read(SharedAsk.firstPublicLink(text));SharedAsk.Input input=new SharedAsk.Input(text,ask,picture,page.text,page.notice);String decoded=picture;
            main.post(()->{if(destroyed||ticket!=turn||!waiting)return;image=decoded;aiSubmitted=true;status.setText("正在等待桌宠回复…");aiTicket=ai.sendShared(input,(reply,error)->{
                if(ticket!=turn)return;String answer=error.isEmpty()?(reply.isEmpty()?"本次没有收到可显示的回复，请重试":reply):error;
                if(destroyed)return;waiting=false;aiSubmitted=false;setWaiting(false);status.setText(error.isEmpty()?"已收到回复":"发送失败，内容保留，可以重试");
                if(PetService.replyAvailable()){PetService.chatFinal(answer,ai.replyProgress().optInt("streamToken"),error.isEmpty()&&!reply.isEmpty());if(error.isEmpty())finish();}
                else{result.setText(answer);result.setVisibility(View.VISIBLE);status.setText(error.isEmpty()?"桌宠未显示，回复暂放在这里":"发送失败，内容保留，可以重试");}
            });
            });
        }catch(Exception|OutOfMemoryError failure){main.post(()->{if(destroyed||ticket!=turn)return;waiting=false;setWaiting(false);status.setText(failure instanceof IllegalArgumentException?failure.getMessage():failure instanceof OutOfMemoryError?"图片处理内存不足，请缩小后重试":"无法读取分享图片或链接，请重新分享；未发送内容");});}});
    }
    private void setWaiting(boolean value){if(sourcePreview!=null)sourcePreview.setVisibility(value?View.GONE:View.VISIBLE);if(choices!=null)choices.setVisibility(value?View.GONE:View.VISIBLE);if(imagePreview!=null)imagePreview.setVisibility(value?View.GONE:View.VISIBLE);question.setVisibility(value?View.GONE:View.VISIBLE);send.setVisibility(value?View.GONE:View.VISIBLE);getWindow().getDecorView().requestLayout();send.setEnabled(!value);question.setEnabled(!value);for(Button button:shortcuts)button.setEnabled(!value);close.setText(value?"取消":"关闭");}
    private void cancelTurn(){turn++;if(pageReader!=null)pageReader.cancel();if(preparation!=null)preparation.cancel(true);if(aiSubmitted)ai.cancelShared(aiTicket);waiting=false;aiSubmitted=false;ai.inputActive("shared-ask",false);}
    private TextView label(String value,int size,int color){TextView view=new TextView(this);view.setText(value);view.setTextSize(Math.max(14,size));view.setTextColor(color);return view;}
    private Button button(String title){Button button=new Button(this);button.setText(title);button.setTextSize(14);button.setTextColor(PetTheme.ACCENT);button.setAllCaps(false);button.setMinWidth(0);button.setMinimumWidth(0);button.setPadding(dp(4),0,dp(4),0);GradientDrawable background=new GradientDrawable();background.setColor(PetTheme.SOFT);background.setCornerRadius(dp(10));background.setStroke(dp(1),PetTheme.LINE);button.setBackground(background);button.setBackgroundTintList(null);return button;}
    @Override public void onConfigurationChanged(android.content.res.Configuration config){super.onConfigurationChanged(config);getWindow().setLayout(Math.min(dp(440),getResources().getDisplayMetrics().widthPixels-dp(24)),Math.min(dp(420),getResources().getDisplayMetrics().heightPixels*3/4));}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override protected void onResume(){super.onResume();if(ai!=null)ai.inputActive("shared-ask",true);}
    @Override protected void onPause(){if(ai!=null)ai.inputActive("shared-ask",false);super.onPause();}
    @Override protected void onSaveInstanceState(Bundle state){state.putString("question",question==null?"":question.getText().toString());super.onSaveInstanceState(state);}
    @Override public void onBackPressed(){cancelTurn();super.onBackPressed();}
    @Override protected void onDestroy(){cancelTurn();destroyed=true;main.removeCallbacksAndMessages(null);if(pageReader!=null)pageReader.cancel();reader.shutdownNow();if(imagePreview!=null)imagePreview.setImageDrawable(null);if(previewBitmap!=null)previewBitmap.recycle();image=null;super.onDestroy();}
}

package com.requiem.pet;

import android.content.Context;
import android.app.Dialog;
import android.app.AlertDialog;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuItem;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Window;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

/** Focusable overlay chat: stays on the current app and shares the main chat history. */
final class FloatingChatWindow {
    private static final int COMPOSER_HEIGHT_DP=120;
    private final Context context;
    private final WindowManager windows;
    private final AiController ai;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ChatRoot root;
    private Dialog dialog;
    private AlertDialog deleteDialog;
    private static final int DELETE_MESSAGE_ACTION=0x72657001;
    private static final int READ_MESSAGE_ACTION=0x72657002;
    private VoiceAssistant messageVoice;
    private ChatReplySpeech activeReplySpeech;
    private String readingText="";
    private Runnable pendingAutomaticRead;
    private String readStatus="";
    private WindowManager.LayoutParams params;
    private ScrollView scroll,composerScroll;
    private LinearLayout historyRows,suggestionRows;private String offerSignature="";private TextView liveReply,emptyHistory;
    private String historySignature="";private boolean historyTouching;
    private Button olderHistory;
    private JSONArray shownHistory=new JSONArray();
    private long historyVersion=-1;
    private boolean expandedHistory,hasOlderHistory,loadingOlderHistory;
    private EditText input;
    private Button send,askScreen,paste;private boolean pastePending;
    private final QuickScreenAsk quickAsk=new QuickScreenAsk();
    private long quickDeadline;
    private CheckBox attach;
    private android.widget.TextView attachReason;
    private boolean added, waiting;
    private String draft = "", localError = "";
    private boolean lastTogether,keyboardVisible;
    private String lastPartial="";
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (root == null) return;
            if (!Settings.canDrawOverlays(context)) { close(); return; }
            refresh(); handler.postDelayed(this, 1000);
        }
    };

    FloatingChatWindow(Context context, WindowManager windows, AiController ai) {
        this.context = context; this.windows = windows; this.ai = ai;
    }
    Runnable hideForCapture(){
        ChatRoot shown=root;WindowManager.LayoutParams layout=params;
        if(shown==null||!added)return ()->{};
        final int flags=layout.flags,visibility=shown.getVisibility();
        try{
            ((InputMethodManager)context.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(shown.getWindowToken(),0);
            shown.clearFocus();shown.setVisibility(View.INVISIBLE);
            layout.flags=flags|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            applyWindowLayout(layout);
        }catch(RuntimeException failure){close();throw failure;}
        return ()->{
            if(root!=shown||!added||!Settings.canDrawOverlays(context))return;
            try{layout.flags=flags;applyWindowLayout(layout);shown.setVisibility(visibility);}
            catch(RuntimeException failure){close();}
        };
    }
    boolean isShowing() { return root != null && added; }

    void show() {
        if (root != null) return;
        if (!Settings.canDrawOverlays(context)) return;
        ai.userActive();ai.chatOpen(true);
        if (!waiting) localError = ai.snapshot().optString("error");
        lastTogether=ai.togetherActive();
        root = new ChatRoot(); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(8), dp(12), dp(8));
        root.setFocusableInTouchMode(true);root.requestFocus();
        root.setBackground(background(PetTheme.SURFACE, 14));
        historySignature="";historyTouching=false;
        scroll = new ScrollView(context);scroll.setFillViewport(false);
        scroll.setOnTouchListener((view,event)->{if(event.getActionMasked()==MotionEvent.ACTION_DOWN)historyTouching=true;if(event.getActionMasked()==MotionEvent.ACTION_UP||event.getActionMasked()==MotionEvent.ACTION_CANCEL)historyTouching=false;return false;});
        LinearLayout timeline=new LinearLayout(context);timeline.setOrientation(LinearLayout.VERTICAL);
        TextView historyTitle=new TextView(context);historyTitle.setText("聊天记录");historyTitle.setTextSize(14);historyTitle.setTextColor(PetTheme.MUTED);historyTitle.setPadding(0,dp(2),0,dp(8));timeline.addView(historyTitle);
        olderHistory=button("加载更早消息");olderHistory.setVisibility(View.GONE);
        olderHistory.setOnClickListener(view->loadOlderHistory());
        timeline.addView(olderHistory,new LinearLayout.LayoutParams(-1,dp(38)));
        emptyHistory=new TextView(context);emptyHistory.setText("还没有聊天记录，想聊点什么？");emptyHistory.setTextSize(14);emptyHistory.setTextColor(PetTheme.MUTED);timeline.addView(emptyHistory);
        historyRows=new LinearLayout(context);historyRows.setOrientation(LinearLayout.VERTICAL);timeline.addView(historyRows,new LinearLayout.LayoutParams(-1,-2));
        suggestionRows=new LinearLayout(context);suggestionRows.setOrientation(LinearLayout.VERTICAL);timeline.addView(suggestionRows,new LinearLayout.LayoutParams(-1,-2));offerSignature="";
        liveReply=new TextView(context);liveReply.setTextSize(15);liveReply.setTextColor(PetTheme.INK);liveReply.setPadding(dp(10),dp(8),dp(10),dp(8));liveReply.setBackground(background(PetTheme.SOFT,10));liveReply.setTextIsSelectable(true);liveReply.setVisibility(View.GONE);timeline.addView(liveReply,new LinearLayout.LayoutParams(-1,-2));
        scroll.addView(timeline,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        composerScroll=new ScrollView(context);composerScroll.setFillViewport(true);
        LinearLayout.LayoutParams composeBounds=new LinearLayout.LayoutParams(-1,dp(COMPOSER_HEIGHT_DP));composeBounds.topMargin=dp(6);root.addView(composerScroll,composeBounds);
        View divider=new View(context);divider.setBackgroundColor(PetTheme.LINE);
        // The composer keeps its original checkbox and buttons; history scrolls independently.
        LinearLayout body = new LinearLayout(context); body.setOrientation(LinearLayout.VERTICAL);
        body.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        attach = new CheckBox(context); attach.setText("附带当前画面"); attach.setTextSize(14); attach.setTextColor(PetTheme.ACCENT);
        attach.setChecked(lastTogether);
        attach.setOnCheckedChangeListener((button,checked)->{if(checked&&!ScreenService.active&&!ai.snapshot().optBoolean("screenSingleShotAvailable"))ScreenShareActivity.launch(context);});
        attach.setMinimumHeight(0);attach.setMinHeight(0);attach.setPadding(0,0,0,0);
        body.addView(attach, new LinearLayout.LayoutParams(-1, dp(32)));
        attachReason=new android.widget.TextView(context);attachReason.setTextSize(13);attachReason.setTextColor(PetTheme.ACCENT);attachReason.setVisibility(View.GONE);body.addView(attachReason,new LinearLayout.LayoutParams(-1,-2));
        input = new EditText(context); input.setTextSize(15); input.setTextColor(PetTheme.INK);
        input.setHint("想聊些什么？"); input.setMinLines(1); input.setMaxLines(3);
        input.setGravity(Gravity.BOTTOM|Gravity.START);input.setIncludeFontPadding(false);input.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);input.setLongClickable(true);
        input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(2000)});
        input.setText(draft);
        input.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){ai.inputActive("floating",input!=null&&input.hasFocus());}public void afterTextChanged(android.text.Editable s){}});
        input.setMinimumHeight(0);input.setMinHeight(dp(32));input.setPadding(dp(2),dp(2),dp(2),dp(2));
        input.setOnClickListener(view->focusInput(root));
        body.addView(input,new LinearLayout.LayoutParams(-1,0,1));
        View inputLine=new View(context);inputLine.setBackgroundColor(PetTheme.LINE);LinearLayout.LayoutParams lineBounds=new LinearLayout.LayoutParams(-1,dp(1));lineBounds.bottomMargin=dp(4);body.addView(inputLine,lineBounds);
        LinearLayout buttons=new LinearLayout(context);buttons.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        askScreen=button("问桌宠");askScreen.setContentDescription("截取当前屏幕并让桌宠评论");askScreen.setOnClickListener(view->askCurrentScreen());askScreen.setBackground(background(PetTheme.SOFT,10));askScreen.setMinimumHeight(0);askScreen.setMinHeight(0);
        buttons.addView(askScreen,new LinearLayout.LayoutParams(dp(76),dp(36)));
        paste=button("粘贴");paste.setContentDescription("将剪贴板文字粘贴到光标处或替换所选文字");paste.setTooltipText("粘贴文字，不自动发送");paste.setBackground(background(PetTheme.SURFACE,10));paste.setMinimumHeight(0);paste.setMinHeight(0);paste.setOnClickListener(view->pasteClipboard());
        buttons.addView(paste,new LinearLayout.LayoutParams(dp(52),dp(36)));
        buttons.addView(new View(context),new LinearLayout.LayoutParams(0,1,1));
        Button close=button("关闭");close.setContentDescription("关闭悬浮对话框");close.setOnClickListener(view->closeAndContinueReading());
        close.setBackground(background(PetTheme.SURFACE,10));close.setMinimumHeight(0);close.setMinHeight(0);
        buttons.addView(close,new LinearLayout.LayoutParams(dp(64),dp(36)));
        send=button("发送");send.setOnClickListener(view->send());send.setBackground(background(PetTheme.SOFT,10));
        send.setMinimumHeight(0);send.setMinHeight(0);
        LinearLayout.LayoutParams sendBounds=new LinearLayout.LayoutParams(dp(64),dp(36));sendBounds.leftMargin=dp(8);
        buttons.addView(send,sendBounds);body.addView(buttons,new LinearLayout.LayoutParams(-1,dp(40)));
        composerScroll.addView(body, new ScrollView.LayoutParams(-1, -2));

        params = new WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT);
        // This window must be focusable to accept text and show the keyboard above the current app.
        params.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL; params.y = 0;
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN;
        updateBounds(null);
        ChatRoot shown = root;
        shown.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            if (root != shown || !added) return;
            Rect visible = new Rect(); shown.getWindowVisibleDisplayFrame(visible);
            updateBounds(visible);
            if(root==shown&&shown.getVisibility()==View.VISIBLE){int[] location=new int[2];shown.getLocationOnScreen(location);PetService.keepAboveChat(location[1]);}
        });
        try {
            // A real Window/DecorView hosts Android's floating text-selection ActionMode.
            // A bare LinearLayout attached directly to WindowManager has no such host.
            dialog=new Dialog(context,R.style.PetGreenTheme){
                @Override public boolean dispatchTouchEvent(MotionEvent ev){
                    if(ev!=null){
                        int action=ev.getActionMasked();
                        if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_MOVE)PetLiveEffects.setActivePointerScreenPoint(ev.getRawX(),ev.getRawY());
                        else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)PetLiveEffects.clearActivePointer();
                    }
                    return super.dispatchTouchEvent(ev);
                }
                @Override public void cancel(){
                    if(root==shown){closeAndContinueReading();return;}
                    super.cancel();
                }
            };
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dialog.setCanceledOnTouchOutside(false);
            dialog.setContentView(shown);
            Window window=dialog.getWindow();
            window.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.getDecorView().setPadding(0,0,0,0);
            window.setAttributes(params);
            dialog.setOnCancelListener(d->{if(root==shown)closeAndContinueReading();});
            dialog.setOnDismissListener(d->{if(root==shown)close();});
            dialog.show();params=window.getAttributes();added=true;
            refresh();scrollToBottom();handler.postDelayed(poll, 1000);
        } catch (RuntimeException failure) {
            close(); Toast.makeText(context, "悬浮对话框未能打开，请检查悬浮窗权限", Toast.LENGTH_SHORT).show();
        }
    }

    private void applyWindowLayout(WindowManager.LayoutParams layout){
        if(dialog!=null&&dialog.getWindow()!=null)dialog.getWindow().setAttributes(layout);
    }
    private void updateBounds(Rect visible){try{updateBoundsInternal(visible);}catch(RuntimeException failure){close();}}
    private void updateBoundsInternal(Rect visible) {
        if (root == null || params == null) return;
        Point size = new Point(); windows.getDefaultDisplay().getSize(size);
        int available=visible!=null&&visible.height()>0?Math.min(size.y,visible.height()):size.y;
        keyboardVisible=size.y-available>dp(100);
        int[] dimensions=FloatingComposeLayout.panel(size.x,size.y,available,dp(520),dp(COMPOSER_HEIGHT_DP),dp(96),dp(12));
        int width=dimensions[0],height=dimensions[1];
        if(composerScroll!=null){LinearLayout.LayoutParams bounds=(LinearLayout.LayoutParams)composerScroll.getLayoutParams();int composerHeight=Math.max(1,Math.min(dp(COMPOSER_HEIGHT_DP),height-dp(22)));if(bounds.height!=composerHeight){bounds.height=composerHeight;composerScroll.setLayoutParams(bounds);}}
        // BOTTOM gravity is relative to the system's usable frame, which follows the IME.
        // Do not mix absolute screen Y with window-relative Y or leave a bottom gap.
        if(params.width==width&&params.height==height&&params.y==0)return;
        params.width=width;params.height=height;params.x=0;params.y=0;
        if (added) {
            try { applyWindowLayout(params); }
            catch (RuntimeException failure) { close(); }
        }
    }

    private void focusInput(ChatRoot shown) {
        shown.post(() -> {
            if (root != shown || input == null || !input.isEnabled()) return;
            try{input.requestFocus();
            ((InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);}catch(RuntimeException failure){close();}
        });
    }

    private void pasteClipboard(){
        if(root==null||input==null||!input.isEnabled()||waiting||pastePending)return;
        pastePending=true;ChatRoot shown=root;EditText target=input;target.requestFocus();
        pasteWhenFocused(shown,target,android.os.SystemClock.uptimeMillis()+750);
    }
    private void pasteWhenFocused(ChatRoot shown,EditText target,long deadline){
        if(root!=shown||input!=target)return;
        if(!added||!target.isEnabled()||waiting||quickAsk.pending()||shown.getVisibility()!=View.VISIBLE){pastePending=false;return;}
        if(!shown.hasWindowFocus()){
            if(android.os.SystemClock.uptimeMillis()<deadline){handler.postDelayed(()->pasteWhenFocused(shown,target,deadline),50);return;}
            pastePending=false;Toast.makeText(context,"请先点击输入框，再点粘贴",Toast.LENGTH_SHORT).show();return;
        }
        pastePending=false;
        try{
            android.content.ClipboardManager clipboard=context.getSystemService(android.content.ClipboardManager.class);
            android.content.ClipData clip=clipboard==null?null:clipboard.getPrimaryClip();
            if(clip==null||clip.getItemCount()==0)throw new IllegalArgumentException("剪贴板中没有可粘贴的文字");
            android.content.ClipData.Item item=clip.getItemAt(0);CharSequence text=item.getText();
            // URI copies become literal links; never open a provider or fetch an attachment here.
            if(text==null&&item.getUri()!=null)text=item.getUri().toString();
            if(text==null)throw new IllegalArgumentException("此剪贴板内容不是文字，请先复制文字再粘贴");
            PasteEdit edit=PasteEdit.prepare(target.length(),target.getSelectionStart(),target.getSelectionEnd(),text.toString(),2000);
            target.getText().replace(edit.start,edit.end,edit.text);target.setSelection(edit.start+edit.text.length());
            focusInput(shown);
        }catch(IllegalArgumentException failure){Toast.makeText(context,failure.getMessage(),Toast.LENGTH_LONG).show();}
        catch(RuntimeException unavailable){Toast.makeText(context,"暂时无法读取剪贴板，请重新复制后再试",Toast.LENGTH_SHORT).show();}
    }

    private void askCurrentScreen(){
        if(root==null||waiting||quickAsk.pending())return;
        JSONObject snapshot=ai.snapshot();if(ai.busy()&&!snapshot.optBoolean("automaticBusy")){Toast.makeText(context,"桌宠正在回复，请稍后再试",Toast.LENGTH_SHORT).show();return;}
        String reason=ai.quickScreenReason();if(!reason.isEmpty()){localError=reason;attachReason.setText(reason);attachReason.setVisibility(View.VISIBLE);Toast.makeText(context,reason,Toast.LENGTH_LONG).show();return;}
        String token=quickAsk.begin();quickDeadline=android.os.SystemClock.elapsedRealtime()+120000;
        if(ScreenService.active||OneShotScreenCapture.available()){if(quickAsk.permission(token,true))sendQuickScreen(token);return;}
        refresh();if(!ScreenShareActivity.launchForQuickAsk(context,token)){quickAsk.cancel();refresh();}
    }
    void screenAskPermission(String token,boolean allowed){
        if(root==null||!quickAsk.pending(token))return;
        if(!allowed){quickAsk.cancel();localError="未授权读取，没有发送截图";refresh();return;}
        if(!quickAsk.permission(token,true))return;
        // Consent Activity must be gone, and the projection service may need a moment to start.
        handler.postDelayed(()->waitForQuickScreen(token,android.os.SystemClock.elapsedRealtime()+5000),250);
    }
    private void waitForQuickScreen(String token,long deadline){
        if(root==null||!quickAsk.pending(token))return;
        if(ScreenService.active){sendQuickScreen(token);return;}
        if(android.os.SystemClock.elapsedRealtime()>=deadline){quickAsk.cancel();localError="屏幕读取尚未就绪，请稍后再点问桌宠";Toast.makeText(context,localError,Toast.LENGTH_LONG).show();refresh();return;}
        handler.postDelayed(()->waitForQuickScreen(token,deadline),100);
    }
    private void sendQuickScreen(String token){
        if(root==null||!quickAsk.claim(token))return;
        draft=input==null?draft:input.getText().toString();waiting=true;localError="";lastPartial="";
        close(); // Save the typed draft and dismiss the keyboard before capturing the underlying app.
        Toast.makeText(context,"正在看当前画面…",Toast.LENGTH_SHORT).show();
        ai.commentScreen(context,(reply,error)->{waiting=false;localError=error;
            if(!error.isEmpty())PetService.timerNotice(error);
            else if(reply.isEmpty())PetService.timerNotice("这次没有收到评论，请重试");
            else PetService.chatFinal(reply,ai.replyProgress().optInt("streamToken"),true);
            if(root!=null)refresh();
        });
    }
    private void send() {
        if (input == null || waiting || ai.busy()&&!ai.snapshot().optBoolean("automaticBusy")) return;
        String prompt = input.getText().toString().trim();
        if(PhotoResultsWindow.handle(context,prompt)){input.setText("");draft="";close();return;}
        draft = input.getText().toString(); waiting = true; localError = "";
        lastPartial="";
        boolean phoneCommand=LocalCommand.classify(prompt)==LocalCommand.Kind.PHONE;
        boolean useScreen=attach.isChecked();
        // Release our focused overlay so accessibility can read the intended underlying app.
        if(phoneCommand)close();
        ChatRoot sentFrom=root;
        stopMessageSpeech();
        if(sentFrom!=null&&!prompt.isEmpty()&&VoiceAssistant.floatingAutomatic(context))
            VoiceAssistant.prepareChatRead(context);
        ChatReplySpeech speech=new ChatReplySpeech(()->sentFrom!=null&&root==sentFrom&&chatVisible()
            &&VoiceAssistant.floatingAutomatic(context)&&VoiceAssistant.unlockedInteractive(context)?messageVoice():null);
        activeReplySpeech=speech;
        ai.send(context, prompt, useScreen, speech.listener((reply, error) -> {
            waiting = false;
            localError = error;
            boolean streamed=speech.finish(reply,error);
            if(activeReplySpeech==speech)activeReplySpeech=null;
            String result=!error.isEmpty()?error:!reply.isEmpty()?reply:"这次没有收到可显示的回复，可以重试";
            if(speech.continuedInBubble())PetService.completeContinuedChatSpeech(speech,result);
            else if(root==null)PetService.chatFinal(result,ai.snapshot().optInt("streamToken"),error.isEmpty()&&!reply.isEmpty());
            if (error.isEmpty() && !reply.isEmpty()) {
                if (draft.trim().equals(prompt)) draft = "";
                if (input != null && input.getText().toString().trim().equals(prompt)) input.setText("");
                if(!streamed&&sentFrom!=null&&root==sentFrom)readReplyWhenVisible(sentFrom,reply,
                    android.os.SystemClock.uptimeMillis()+2000);
            } else if (error.isEmpty()) localError = result;
            if (root != null) refresh();
        }));
        if (root != null) { refresh(); scrollToBottom(); }
    }

    private void renderSuggestions(JSONObject snapshot,boolean busy){
        JSONArray offers=busy?new JSONArray():snapshot.optJSONArray("phoneSuggestions");if(offers==null)offers=new JSONArray();String signature=offers.toString();
        if(signature.equals(offerSignature)||suggestionRows==null)return;offerSignature=signature;suggestionRows.removeAllViews();
        for(int i=0;i<Math.min(2,offers.length());i++){JSONObject offer=offers.optJSONObject(i);if(offer==null)continue;final String token=offer.optString("id");
            Button action=button(offer.optString("label"));action.setBackground(background(PetTheme.SOFT,10));
            action.setOnClickListener(view->ai.acceptPhoneSuggestion(context,token,(reply,error)->{localError=error;if(error.isEmpty())close();else if(root!=null)refresh();}));
            suggestionRows.addView(action,new LinearLayout.LayoutParams(-1,dp(44)));
        }
    }
    private void refresh() {
        if (root == null) return;
        ai.userActive();
        JSONObject snapshot = ai.snapshot(); boolean busy = snapshot.optBoolean("busy");
        if(quickAsk.pending()&&android.os.SystemClock.elapsedRealtime()>=quickDeadline){quickAsk.cancel();localError="授权等待已结束，没有发送截图；可重新点击问桌宠";}
        ai.inputActive("floating",input!=null&&input.hasFocus()&&!waiting);
        String partial=snapshot.optString("partialReply"),phase=snapshot.optString("requestPhase");
        String preview=partial.isEmpty()?phase:partial;
        if(waiting&&!preview.isEmpty()&&!preview.equals(lastPartial))lastPartial=preview;
        if (waiting && !busy) { waiting = false; localError = "本次请求已结束，未收到回复；可以重试"; }
        renderHistory(snapshot,busy);renderSuggestions(snapshot,busy);
        askScreen.setEnabled((!busy||snapshot.optBoolean("automaticBusy"))&&!waiting&&!quickAsk.pending());
        send.setEnabled((!busy||snapshot.optBoolean("automaticBusy")) && !waiting&&!quickAsk.pending()); send.setText(busy ? "等待" : "发送"); input.setEnabled(!waiting);paste.setEnabled(!waiting&&!quickAsk.pending());
        boolean screenReady = snapshot.optBoolean("screenAttachSelectable");
        updateComposerStatus(snapshot);
        if (!screenReady) attach.setChecked(false);
        attach.setEnabled(screenReady && !waiting&&!quickAsk.pending());
        boolean mode=ai.togetherActive();
        if(mode!=lastTogether){lastTogether=mode;attach.setChecked(mode&&screenReady);}
    }

    private void updateComposerStatus(JSONObject snapshot){
        String reason;
        if(quickAsk.pending())reason="等待系统画面共享授权，确认后截取当前屏幕…";
        else if(waiting)reason=snapshot.optString("requestPhase","正在等待回复…");
        else if(!localError.isEmpty())reason=localError;
        else if(!readStatus.isEmpty())reason=readStatus;
        else reason=snapshot.optString("screenAttachReason");
        attachReason.setText(reason);attachReason.setVisibility(reason.isEmpty()?View.GONE:View.VISIBLE);
        attach.setTooltipText(reason);
    }

    private boolean isSelectingMessage(){
        if(liveReply!=null&&liveReply.hasFocus()&&liveReply.hasSelection())return true;
        if(historyRows!=null)for(int i=0;i<historyRows.getChildCount();i++){
            LinearLayout row=(LinearLayout)historyRows.getChildAt(i);
            for(int j=0;j<row.getChildCount();j++){View child=row.getChildAt(j);if(child instanceof TextView&&child.hasFocus()&&((TextView)child).hasSelection())return true;}
        }
        return false;
    }
    private boolean nearHistoryBottom(){return !historyTouching&&(scroll==null||scroll.getChildCount()==0||scroll.getScrollY()+scroll.getHeight()>=scroll.getChildAt(0).getHeight()-dp(36));}
    private void loadOlderHistory(){
        if(root==null||loadingOlderHistory||!hasOlderHistory)return;
        String before=ChatHistoryPages.firstArchivedId(shownHistory);
        if(before.isEmpty())return;
        ChatRoot requesting=root;
        long version=historyVersion;
        expandedHistory=true;loadingOlderHistory=true;
        renderHistory(ai.snapshot(),ai.busy());
        ai.olderChat(before,version,(page,error)->{
            if(root!=requesting||historyVersion!=version)return;
            loadingOlderHistory=false;
            if(!error.isEmpty()){
                Toast.makeText(context,error,Toast.LENGTH_SHORT).show();
            }else{
                JSONArray earlier=page.optJSONArray("messages");
                if(earlier!=null)shownHistory=ChatHistoryPages.merge(earlier,shownHistory);
                hasOlderHistory=page.optBoolean("more");
            }
            renderHistory(ai.snapshot(),ai.busy());
        });
    }
    private void renderHistory(JSONObject snapshot,boolean busy){
        if(historyRows==null)return;boolean follow=nearHistoryBottom(),changed=false;
        final int oldY=scroll.getScrollY();String anchor="";int anchorOffset=0;
        if(!follow)for(int i=0;i<historyRows.getChildCount();i++){View row=historyRows.getChildAt(i);int top=historyRows.getTop()+row.getTop();if(top+row.getHeight()>oldY){anchor=String.valueOf(row.getTag());anchorOffset=oldY-top;break;}}
        final String savedAnchor=anchor;final int savedOffset=anchorOffset;
        JSONArray recent=snapshot.optJSONArray("messages");
        if(recent==null)recent=new JSONArray();
        long version=snapshot.optLong("chatHistoryVersion");
        if(historyVersion!=version){
            historyVersion=version;expandedHistory=false;loadingOlderHistory=false;
        }
        if(expandedHistory)shownHistory=ChatHistoryPages.merge(shownHistory,recent);
        else{shownHistory=recent;hasOlderHistory=snapshot.optBoolean("chatHasOlder");}
        olderHistory.setVisibility(hasOlderHistory&&!ChatHistoryPages.firstArchivedId(shownHistory).isEmpty()?View.VISIBLE:View.GONE);
        olderHistory.setEnabled(!loadingOlderHistory);
        olderHistory.setText(loadingOlderHistory?"正在加载…":"加载更早消息");
        JSONArray messages=shownHistory;
        String signature=java.time.ZoneId.systemDefault().getId()+"|"+messages.toString();
        boolean selecting=isSelectingMessage();
        if(!signature.equals(historySignature)&&!selecting){
            historySignature=signature;historyRows.removeAllViews();
            for(int i=0;i<messages.length();i++){
                JSONObject message=messages.optJSONObject(i);if(message==null)continue;
                boolean user="user".equals(message.optString("role"));String text=message.optString("content");
                if(text.isEmpty())continue;
                LinearLayout row=new LinearLayout(context);row.setOrientation(LinearLayout.VERTICAL);row.setPadding(dp(10),dp(8),dp(10),dp(8));row.setBackground(background(user?PetTheme.USER:PetTheme.SOFT,10));row.setTag(message.optString("sync_id",message.optString("role")+":"+text));
                TextView label=new TextView(context);label.setText((user?"你":PetRepository.get(context).petName())+" · "+ChatTimestamp.format(message.optLong("time",0),java.time.ZoneId.systemDefault()));label.setTextSize(13);label.setTextColor(PetTheme.MUTED);row.addView(label);
                TextView content=new TextView(context);content.setText(text);content.setTextSize(15);content.setTextColor(PetTheme.INK);content.setTextIsSelectable(true);enableMessageActions(content,message.optString("sync_id"));content.setPadding(0,dp(4),0,0);row.addView(content,new LinearLayout.LayoutParams(-1,-2));
                LinearLayout.LayoutParams bounds=new LinearLayout.LayoutParams(-1,-2);bounds.bottomMargin=dp(8);if(user)bounds.leftMargin=dp(18);else bounds.rightMargin=dp(18);historyRows.addView(row,bounds);
            }
            emptyHistory.setVisibility(historyRows.getChildCount()==0?View.VISIBLE:View.GONE);changed=true;
            if(!follow){ScrollView shown=scroll;LinearLayout rows=historyRows;shown.post(()->{if(scroll!=shown||historyTouching)return;int y=oldY;for(int j=0;j<rows.getChildCount();j++){View row=rows.getChildAt(j);if(!savedAnchor.isEmpty()&&savedAnchor.equals(row.getTag())){y=rows.getTop()+row.getTop()+savedOffset;break;}}shown.scrollTo(0,Math.max(0,y));});}
        }
        String partial=snapshot.optString("partialReply");boolean manualBusy=busy&&!snapshot.optBoolean("automaticBusy");
        String live=manualBusy?(partial.isEmpty()?snapshot.optString("requestPhase","正在回复…"):partial):"";
        if(liveReply.hasFocus()&&liveReply.hasSelection())live=liveReply.getText().toString();
        if(!live.equals(liveReply.getText().toString())){liveReply.setText(live);changed=true;}
        int visibility=live.isEmpty()?View.GONE:View.VISIBLE;if(liveReply.getVisibility()!=visibility){liveReply.setVisibility(visibility);changed=true;}
        if(changed&&follow&&!selecting)scrollToBottom();
    }

    private void scrollToBottom() {
        ScrollView shown = scroll;
        if (shown != null) shown.post(() -> {
            if (scroll == shown && !historyTouching && shown.getChildCount() > 0) shown.scrollTo(0, shown.getChildAt(0).getHeight());
        });
    }

    private boolean chatVisible(){
        return isShowing()&&root.isAttachedToWindow()&&root.getVisibility()==View.VISIBLE
            &&root.getWindowVisibility()==View.VISIBLE;
    }

    private void readReplyWhenVisible(ChatRoot origin,String reply,long deadline){
        pendingAutomaticRead=null;
        if(root!=origin||!VoiceAssistant.floatingAutomatic(context)||!VoiceAssistant.unlockedInteractive(context))return;
        readingText=reply;
        if(chatVisible()){
            messageVoice().speak(reply);
        }else if(android.os.SystemClock.uptimeMillis()<deadline){
            pendingAutomaticRead=()->readReplyWhenVisible(origin,reply,deadline);
            handler.postDelayed(pendingAutomaticRead,100);
        }
    }

    private VoiceAssistant messageVoice(){
        if(messageVoice==null)messageVoice=new VoiceAssistant(context,new VoiceAssistant.Listener(){
            @Override public void recognized(String text){}
            @Override public void changed(){
                if(root==null||messageVoice==null)return;
                readStatus=messageVoice.snapshot().optString("status");
                updateComposerStatus(ai.snapshot());
            }
        },true);
        return messageVoice;
    }

    private void enableMessageActions(TextView message,String id){
        message.setCustomSelectionActionModeCallback(new ActionMode.Callback(){
            private boolean add(Menu menu){
                boolean changed=false;
                if(menu.findItem(READ_MESSAGE_ACTION)==null){
                    menu.add(Menu.NONE,READ_MESSAGE_ACTION,80,"朗读").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
                    changed=true;
                }
                if(!id.isEmpty()&&menu.findItem(DELETE_MESSAGE_ACTION)==null){
                    menu.add(Menu.NONE,DELETE_MESSAGE_ACTION,100,"删除这条").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
                    changed=true;
                }
                return changed;
            }
            @Override public boolean onCreateActionMode(ActionMode mode,Menu menu){add(menu);return true;}
            @Override public boolean onPrepareActionMode(ActionMode mode,Menu menu){return add(menu);}
            @Override public boolean onActionItemClicked(ActionMode mode,MenuItem item){
                if(item.getItemId()==READ_MESSAGE_ACTION){
                    CharSequence text=message.getText();
                    int start=Math.min(message.getSelectionStart(),message.getSelectionEnd());
                    int end=Math.max(message.getSelectionStart(),message.getSelectionEnd());
                    String selected=start>=0&&end>start&&end<=text.length()?text.subSequence(start,end).toString():text.toString();
                    mode.finish();
                    if(chatVisible()&&VoiceAssistant.unlockedInteractive(context)){
                        stopMessageSpeech();
                        readingText=selected;
                        messageVoice().speak(selected);
                    }
                    return true;
                }
                if(item.getItemId()!=DELETE_MESSAGE_ACTION)return false;
                mode.finish();message.clearFocus();handler.post(()->confirmDelete(id));return true;
            }
            @Override public void onDestroyActionMode(ActionMode mode){}
        });
    }
    private void confirmDelete(String id){
        if(root==null||!added||deleteDialog!=null)return;
        deleteDialog=new AlertDialog.Builder(context,R.style.PetGreenConfirmTheme).setTitle("删除这条消息？")
            .setMessage("只删除这条消息，其他记录和已保存的长期记忆保留。")
            .setNegativeButton("取消",null).setPositiveButton("删除",(d,which)->{
                try{ai.deleteMessage(id);historySignature="";if(root!=null)refresh();Toast.makeText(context,"已删除这条消息",Toast.LENGTH_SHORT).show();}
                catch(RuntimeException failure){Toast.makeText(context,failure instanceof IllegalArgumentException?failure.getMessage():"删除失败，未能完成，请稍后再试",Toast.LENGTH_LONG).show();}
            }).create();
        AlertDialog shown=deleteDialog;shown.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
        shown.setOnDismissListener(d->{if(deleteDialog==shown)deleteDialog=null;});
        try{shown.show();}catch(RuntimeException failure){deleteDialog=null;Toast.makeText(context,"暂时无法打开删除确认",Toast.LENGTH_SHORT).show();}
    }
    void stopMessageSpeech(){
        if(pendingAutomaticRead!=null){handler.removeCallbacks(pendingAutomaticRead);pendingAutomaticRead=null;}
        readStatus="";
        readingText="";
        if(messageVoice!=null)messageVoice.stopSpeech();
    }

    private void closeAndContinueReading(){
        VoiceAssistant speaking=messageVoice!=null&&messageVoice.isSpeaking()?messageVoice:null;
        boolean waitingToRead=pendingAutomaticRead!=null;
        ChatReplySpeech stream=activeReplySpeech;
        String submitted=stream==null?"":stream.submittedBy(speaking);
        String text=readingText;
        if(!submitted.isEmpty()){
            String partial=ai.replyProgress().optString("partialReply");
            text=partial.startsWith(submitted)?partial:submitted;
        }else stream=null;

        if((speaking==null&&!waitingToRead)||text.isBlank()){
            close();
            return;
        }
        if(speaking!=null)messageVoice=null;
        close();
        if(!PetService.continueChatSpeech(text,speaking,stream)&&speaking!=null)speaking.destroy();
    }

    void close() {
        stopMessageSpeech();
        if(messageVoice!=null){messageVoice.destroy();messageVoice=null;}
        if(deleteDialog!=null){AlertDialog old=deleteDialog;deleteDialog=null;try{old.dismiss();}catch(RuntimeException ignored){}}

        quickAsk.cancel();pastePending=false;
        ai.inputActive("floating",false);
        handler.removeCallbacks(poll);
        ai.chatOpen(false);
        PetService.chatClosed();
        ChatRoot oldRoot = root;Dialog oldDialog=dialog;dialog=null;
        if (input != null) draft = input.getText().toString();
        root = null;
        if(oldDialog!=null&&!added)try{oldDialog.dismiss();}catch(RuntimeException ignored){}
        if (oldRoot != null && added) {
            try{((InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(oldRoot.getWindowToken(), 0);}catch(RuntimeException ignored){}
            try { if(oldDialog!=null)oldDialog.dismiss(); }
            catch (RuntimeException ignored) { /* Already removed by the system. */ }
        }
        added = false; params = null; input = null; scroll = null; composerScroll=null;historyRows=null;liveReply=null;emptyHistory=null;olderHistory=null;historySignature="";historyVersion=-1;shownHistory=new JSONArray();expandedHistory=false;hasOlderHistory=false;loadingOlderHistory=false;attach = null; attachReason=null; send = null;askScreen=null;paste=null;
    }

    private Button button(String value) {
        Button view = new Button(context); view.setText(value); view.setTextSize(14); view.setTextColor(PetTheme.ACCENT);view.setMinWidth(0);view.setMinimumWidth(0);view.setPadding(dp(6),0,dp(6),0); return view;
    }
    private GradientDrawable background(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable(); drawable.setColor(color); drawable.setCornerRadius(dp(radius));
        drawable.setStroke(dp(1), PetTheme.LINE); return drawable;
    }
    private int dp(float value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }

    private final class ChatRoot extends LinearLayout {
        ChatRoot() { super(FloatingChatWindow.this.context); }
        // Let DecorView and Android text editors handle selection, keyboard and Back first.
    }
}

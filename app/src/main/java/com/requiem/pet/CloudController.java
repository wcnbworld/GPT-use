package com.requiem.pet;

import android.accounts.Account;
import android.app.Activity;
import android.content.*;
import android.os.*;
import androidx.credentials.*;
import androidx.credentials.exceptions.*;
import com.google.android.libraries.identity.googleid.*;
import com.google.android.gms.auth.api.identity.*;
import com.google.android.gms.common.*;
import com.google.android.gms.common.api.*;
import org.json.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/** Activity-scoped official Google identity UI and cancellable manual Drive operations. */
final class CloudController {
    static final String PROJECT="project-a8a4735f-ff9f-4feb-af6";
    static final String DESKTOP_CLIENT="1096646119049-4ek1h2meafi2tfg2relkdqo6tb2490g8.apps.googleusercontent.com";
    private final Activity activity;private final AiController ai;private final Runnable changed;
    private final SharedPreferences prefs;private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();private final DriveApi drive=new DriveApi();
    private final CredentialManager credentials;
    private final CloudSession session;private int pendingSessionEpoch;private String pendingAccount="";
    private String pendingFolder="";
    private volatile String status="尚未登录 Google；本地功能不受影响",operation="";private String previewFingerprint="",previewId="";
    private volatile JSONArray files=new JSONArray();private JSONObject remote;private volatile JSONObject preview;private volatile JSONObject archiveOverview=new JSONObject();
    private final Object notesLock=new Object();private volatile String notesStatus="笔记仅保存在本机；点击同步才读写云端",notesLast="",storyStatus="";
    private CancellationSignal cancellation;private volatile int generation;private int pendingResolution=-1;private String pendingAction="";
    private volatile boolean busy,closed,restoring;private Runnable timeout;
    CloudController(Activity activity,AiController ai,Runnable changed){this.activity=activity;this.ai=ai;this.changed=changed;prefs=activity.getSharedPreferences("google-account",Context.MODE_PRIVATE);session=new CloudSession(prefs.getString("email",""));CredentialManager manager=null;try{manager=CredentialManager.create(activity);}catch(RuntimeException ignored){}credentials=manager;if(!email().isEmpty())status="已保存账号；Drive权限尚未确认，手动操作时重新授权";refreshOverview();}
    private void refreshOverview(){worker.execute(()->{try{JSONObject overview=ai.cloudOverview();main.post(()->{if(!closed){archiveOverview=overview;changed.run();}});}catch(Exception ignored){}});}
    private String email(){return session.account();}
    private String client(){return prefs.getString("webClientId",activity.getString(R.string.google_web_client_id));}
    JSONObject snapshot(){JSONObject currentPreview=preview;return JsonData.object("email",email(),"signedIn",!email().isEmpty(),"driveAuthorized",session.authorized(),"busy",busy,"restoring",restoring,"status",status,"operation",operation,"files",files,"preview",currentPreview==null?JSONObject.NULL:currentPreview,"webClientId",client(),"project",PROJECT,"archive",archiveOverview,"notesStatus",notesStatus,"notesLast",notesLast,"storyStatus",storyStatus,"notesFolder",noteFolder(),"notesDriveAuthorized",session.authorized(NoteFolder.SCOPE));}
    private JSONObject noteFolder(){boolean connected=!email().isEmpty()&&email().equalsIgnoreCase(prefs.getString("notesFolderAccount",""))&&!prefs.getString("notesFolderId","").isEmpty();return JsonData.object("connected",connected,"id",connected?prefs.getString("notesFolderId",""):"","name",connected?prefs.getString("notesFolderName",""):"","mode",connected?"folder":"appDataFolder");}
    private void clearFolder(){prefs.edit().remove("notesFolderAccount").remove("notesFolderId").remove("notesFolderName").apply();pendingFolder="";}
    void configure(String client){
        if(busy){notice("正在处理，请完成或取消后再修改OAuth配置");return;}
        client=client.trim();
        if(!client.matches("1096646119049-[a-zA-Z0-9_-]+\\.apps\\.googleusercontent\\.com")||client.equals(DESKTOP_CLIENT)){notice("需要同项目的 Web 应用 OAuth Client ID，不能使用已提供的桌面客户端 ID");return;}
        prefs.edit().putString("webClientId",client).apply();clearToken();clearCache();notice("Web Client ID 已保存；请确认客户端类型为Web且属于电脑版同一项目");
    }
    private void notice(String value){status=value;if(!closed)changed.run();}
    private void clearCache(){notesStatus="笔记仅保存在本机；点击同步才读写云端";notesLast="";files=new JSONArray();remote=null;preview=null;previewId="";previewFingerprint="";}
    private void clearToken(){String token=session.token();session.clearGrant();if(!token.isEmpty())try{Identity.getAuthorizationClient(activity).clearToken(ClearTokenRequest.builder().setToken(token).build());}catch(RuntimeException ignored){}}
    private boolean available(){if(credentials==null){notice("Google登录组件不可用；本地功能不受影响");return false;}int code=GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(activity);if(code!=ConnectionResult.SUCCESS){notice("缺少、未启用或需要更新 Google Play 服务（状态"+code+"）；本地桌宠和聊天仍可使用");return false;}return true;}
    private int begin(String action){if(busy){notice("正在处理，请等待完成或取消");return -1;}busy=true;operation=action;int ticket=++generation;timeout=()->{if(ticket!=generation||restoring)return;cancel();notice("Google 登录或网络操作超时，请检查网络与Google Play服务后重试");};main.postDelayed(timeout,action.equals("选择笔记云端文件夹")?180000:90000);notice("正在处理："+action);return ticket;}
    private boolean current(int ticket){return !closed&&ticket==generation;}
    private void done(String message){String currentNotesStatus=notesStatus;if("双向同步笔记".equals(operation)&&!message.equals(currentNotesStatus)&&!currentNotesStatus.startsWith("笔记同步未完成"))notesStatus=message;ai.cloudAuthUi(false);busy=false;operation="";pendingAction="";pendingResolution=-1;if(timeout!=null)main.removeCallbacks(timeout);notice(message);}
    void login(){
        if(busy){notice("正在处理，请先取消当前操作");return;}
        if(client().isEmpty()||client().equals(DESKTOP_CLIENT)){notice("尚未配置同项目的Web OAuth Client ID；请先按一次性配置说明创建Android和Web客户端");return;}
        if(!available())return;
        clearToken();clearCache();int ticket=begin("Google账号登录");if(ticket<0)return;
        ai.cloudAuthUi(true);cancellation=new CancellationSignal();String nonce=CloudProtocol.id();
        try{
            GetSignInWithGoogleOption option=new GetSignInWithGoogleOption.Builder(client()).setNonce(nonce).build();
            GetCredentialRequest request=new GetCredentialRequest.Builder().addCredentialOption(option).build();
            credentials.getCredentialAsync(activity,request,cancellation,command->main.post(command),new CredentialManagerCallback<GetCredentialResponse,GetCredentialException>(){
                @Override public void onResult(GetCredentialResponse response){if(!current(ticket))return;try{
                    Credential credential=response.getCredential();
                    if(!(credential instanceof CustomCredential)||!(GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())||GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL.equals(credential.getType())))throw new IllegalArgumentException("Google未返回有效身份凭证");
                    GoogleIdTokenCredential google=GoogleIdTokenCredential.createFrom(credential.getData());String address=google.getId();
                    String[] parts=google.getIdToken().split("\\.");if(parts.length!=3)throw new IllegalArgumentException("Google身份凭证格式不符");
                    JSONObject claims=new JSONObject(new String(android.util.Base64.decode(parts[1],android.util.Base64.URL_SAFE|android.util.Base64.NO_PADDING|android.util.Base64.NO_WRAP),StandardCharsets.UTF_8));
                    if(!client().equals(claims.optString("aud"))||!nonce.equals(claims.optString("nonce"))||claims.optLong("exp")<System.currentTimeMillis()/1000||!address.equalsIgnoreCase(claims.optString("email"))||!claims.optBoolean("email_verified")||!(claims.optString("iss").equals("accounts.google.com")||claims.optString("iss").equals("https://accounts.google.com")))throw new IllegalArgumentException("Google身份凭证与本次登录不匹配");
                    if(address.length()>320||!address.contains("@"))throw new IllegalArgumentException("Google账号邮箱无效");
                    // ID token is discarded here; it is never a Drive bearer token or persisted.
                    clearToken();clearCache();if(!address.equalsIgnoreCase(email()))clearFolder();session.login(address);prefs.edit().putString("email",address).apply();done("Google账号登录成功；尚未请求Drive应用数据权限，不会自动上传");
                }catch(Exception invalid){done("Google登录身份校验失败；请检查Web客户端、包名与签名配置");}}
                @Override public void onError(GetCredentialException error){if(!current(ticket))return;String reason=error instanceof GetCredentialCancellationException?"用户取消Google登录":error instanceof NoCredentialException?"没有可用Google账号或凭证，请检查Google账号与Play服务":error instanceof GetCredentialProviderConfigurationException?"Google凭证提供程序不可用，请检查Play服务和OAuth配置":"Google登录失败，请检查网络、同项目Web客户端、签名和测试账号";done(reason);}
            });
        }catch(RuntimeException failure){done("无法启动Google登录；请检查Google Play服务与OAuth配置");}
    }
    void logout(){
        if(restoring){notice("正在安全恢复，请完成后退出本机账号");return;}
        cancel();clearToken();clearCache();session.logout();clearFolder();prefs.edit().remove("email").apply();
        try{credentials.clearCredentialStateAsync(new ClearCredentialStateRequest(),null,command->main.post(command),new CredentialManagerCallback<Void,ClearCredentialException>(){public void onResult(Void result){}public void onError(ClearCredentialException error){}});}catch(RuntimeException ignored){}
        notice("已退出本机Google登录；本地聊天及云端备份保留，其他设备授权未撤销");
    }
    void cancel(){
        if(restoring){notice("恢复已经开始安全提交，不能中途取消；正在完成");return;}
        ai.cloudAuthUi(false);synchronized(notesLock){generation++;if("双向同步笔记".equals(operation))notesStatus="笔记同步已取消；已保存或合并的本机内容保留，上传如已完成可再次同步检查";}session.begin();if(cancellation!=null)cancellation.cancel();cancellation=null;
        if(pendingResolution>=0)try{activity.finishActivity(pendingResolution);}catch(RuntimeException ignored){}
        pendingResolution=-1;pendingAction="";drive.cancel();busy=false;operation="";
        if(timeout!=null)main.removeCallbacks(timeout);notice("操作已取消；如果上传已经到达服务器，刷新列表检查结果");
    }
    void action(String action,String file){
        if(action.equals("notes-folder-unlink")){if(busy){notice("请完成或取消当前操作后再断开文件夹");return;}clearFolder();notesStatus="已断开文件夹，云端文件保留；下次手动同步使用原隐藏应用数据区";notice(notesStatus);return;}
        if(busy){notice("正在处理，请等待完成或取消");return;}
        if(action.equals("preview")){boolean listed=false;for(int i=0;i<files.length();i++)if(file.equals(files.optJSONObject(i).optString("id")))listed=true;if(!listed){notice("请从当前账号的云端列表选择备份");return;}}
        if(!Arrays.asList("list","backup","preview","notes","notes-folder-pick","story","story-replace").contains(action)){notice("不支持的云端操作");return;}
        if(email().isEmpty()){if(action.equals("notes"))notesStatus="请先登录Google账号";notice("请先登录Google账号");return;}if(!available()){if(action.equals("notes")){notesStatus=status;notice(status);}return;}
        pendingFolder=action.equals("notes")?noteFolder().optString("id"):"";
        try{if(!pendingFolder.isEmpty())NoteFolder.id(pendingFolder);}catch(IllegalArgumentException invalid){notice("文件夹连接无效，请重新选择文件夹；未开始同步");return;}
        int ticket=begin(action.equals("notes-folder-pick")?"选择笔记云端文件夹":action.equals("notes")?"双向同步笔记":action.equals("list")?"读取最近20份云端备份":action.equals("story")?"同步角色故事":action.equals("story-replace")?"从云端覆盖角色故事":action.equals("backup")?"备份到Google Drive":"下载并预览备份");if(ticket<0)return;
        pendingAction=action+":"+file;authorize(ticket);
    }
    private void authorize(int ticket){
        ai.cloudAuthUi(true);session.clearGrant();pendingSessionEpoch=session.begin();pendingAccount=email();
        try{boolean folderAccess=pendingAction.startsWith("notes-folder-pick:")||pendingAction.startsWith("notes:")&&!pendingFolder.isEmpty();
            boolean markdownAccess=pendingAction.startsWith("notes:")&&!pendingFolder.isEmpty();
            java.util.List<Scope> scopes=markdownAccess?Arrays.asList(new Scope(NoteFolder.SCOPE),new Scope(DriveMarkdown.READ_SCOPE)):Collections.singletonList(new Scope(folderAccess?NoteFolder.SCOPE:DriveApi.SCOPE));
            AuthorizationRequest.Builder builder=AuthorizationRequest.builder().setAccount(new Account(email(),"com.google")).setRequestedScopes(scopes).setOptOutIncludingGrantedScopes(true);
            if(pendingAction.startsWith("notes-folder-pick:"))builder.setPrompt(AuthorizationRequest.Prompt.CONSENT).addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_OAUTH_TRIGGER,"true").addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_ALLOW_MULTIPLE,"false").addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_MIMETYPES,NoteFolder.MIME).addResourceParameter(AuthorizationRequest.ResourceParameter.PICKER_ALLOW_FOLDER_SELECTION,"true");
            AuthorizationRequest request=builder.build();
            Identity.getAuthorizationClient(activity).authorize(request).addOnSuccessListener(result->{if(!current(ticket))return;if(result.hasResolution()){
                pendingResolution=9000+ticket%10000;
                try{activity.startIntentSenderForResult(result.getPendingIntent().getIntentSender(),pendingResolution,null,0,0,0);}catch(Exception failure){done("无法打开Google Drive授权页面，请重试");}
            }else authorized(ticket,result);}).addOnFailureListener(error->{if(current(ticket))done(authError(error));});
        }catch(RuntimeException failure){done("Google Drive授权启动失败，请检查Play服务和OAuth配置");}
    }
    private String authError(Exception error){int code=error instanceof ApiException?((ApiException)error).getStatusCode():-1;if(code==7)return "Google授权网络异常，请检查连接后重试";if(code==16||code==12501)return "用户取消Google Drive授权";if(code==10)return "Google OAuth配置不匹配：请核对同项目Android客户端、包名和签名SHA-1";return pendingAction.startsWith("notes-folder-pick:")?"Google文件夹选择失败（状态"+code+"），请检查网络、更新Play服务并确认同项目已启用Google Picker API":"Google Drive授权失败（状态"+code+"），请检查账号、当前操作权限和OAuth配置";}
    boolean activityResult(int request,int result,Intent data){if(request<9000||request>=19000)return false;if(request!=pendingResolution)return true;int ticket=generation;pendingResolution=-1;if(result!=Activity.RESULT_OK||data==null){done("用户取消Google Drive授权；账号登录保留");return true;}try{authorized(ticket,Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data));}catch(Exception failure){done(authError(failure));}return true;}
    private void authorized(int ticket,AuthorizationResult result){
        if(!current(ticket))return;
        boolean markdownAccess=pendingAction.startsWith("notes:")&&!pendingFolder.isEmpty();
        String required=markdownAccess?DriveMarkdown.READ_SCOPE:pendingAction.startsWith("notes-folder-pick:")?NoteFolder.SCOPE:DriveApi.SCOPE;
        if(markdownAccess&&(result.getGrantedScopes()==null||!result.getGrantedScopes().contains(NoteFolder.SCOPE))){done("尚未获得笔记快照写入权限，未开始同步，请重新授权");return;}
        com.google.android.gms.auth.api.signin.GoogleSignInAccount grantedAccount=result.toGoogleSignInAccount();if(grantedAccount!=null&&grantedAccount.getEmail()!=null&&!email().equalsIgnoreCase(grantedAccount.getEmail())){done("Google返回了其他账号，原文件夹连接保留，请重新选择登录账号");return;}
        if(!session.grant(pendingSessionEpoch,pendingAccount,result.getAccessToken(),result.getGrantedScopes(),required)){done("账号已登录，但未获得本次操作需要的Drive权限；本地功能可继续使用");return;}
        String picked="";if(pendingAction.startsWith("notes-folder-pick:")){try{android.os.Bundle extra=result.getTokenResponseParams();picked=NoteFolder.picked(extra==null?null:extra.getString("picked_file_ids"));}catch(IllegalArgumentException invalid){done("Google未返回所选文件夹；原连接保留，请更新Play服务并确认同项目已启用Google Picker API后重试");return;}}
        final String pickedId=picked;final String folderId=pendingFolder;
        ai.cloudAuthUi(false);String account=email();String token=session.token(),action=pendingAction;drive.reset();notice((required.equals(NoteFolder.SCOPE)||markdownAccess)?"Drive文件授权成功，正在执行手动操作":"Drive应用数据授权成功，正在执行手动操作");
        worker.execute(()->{try{
            Object answer;
            if(action.startsWith("notes:")){synchronizeNotes(ticket,account,token,folderId);return;}
            if(action.startsWith("story:")){synchronizeStory(ticket,account,token);return;}
            if(action.startsWith("story-replace:")){replaceStoryFromCloud(ticket,account,token);return;}
            if(action.startsWith("notes-folder-pick:"))answer=drive.noteFolder(token,pickedId);
            else
            if(action.startsWith("list:"))answer=drive.list(token);
            else if(action.startsWith("backup:")){JSONObject document=ai.cloudExport();ai.validateCloudUpload(document);if(document.toString().contains(token))throw new IllegalArgumentException("备份文本含当前Google访问令牌，未上传，请先清理文字内容");answer=drive.upload(token,document);}
            else{JSONObject document=drive.download(token,action.substring("preview:".length()));JSONObject local=ai.cloudExport();JSONObject information=CloudProtocol.merge(local,document);answer=JsonData.object("remote",document,"preview",information,"fingerprint",fingerprint(local));}
            main.post(()->{if(!current(ticket)||!account.equals(email()))return;
                if(action.startsWith("notes-folder-pick:")){JSONObject folder=(JSONObject)answer;
                    String oldAccount=prefs.getString("notesFolderAccount",""),oldId=prefs.getString("notesFolderId",""),oldName=prefs.getString("notesFolderName","");
                    if(!prefs.edit().putString("notesFolderAccount",account).putString("notesFolderId",folder.optString("id")).putString("notesFolderName",folder.optString("name")).commit()){prefs.edit().putString("notesFolderAccount",oldAccount).putString("notesFolderId",oldId).putString("notesFolderName",oldName).apply();done("文件夹连接保存失败，原连接保留");return;}
                    notesStatus="已连接文件夹“"+folder.optString("name")+"”，尚未上传；点击同步笔记时再合并";done(notesStatus);}
                else if(action.startsWith("list:")){files=(JSONArray)answer;remote=null;preview=null;done("已读取当前账号最近"+files.length()+"份备份（包含电脑和安卓设备）");}
                else if(action.startsWith("backup:")){clearCache();done("备份成功，已创建独立文件；点击读取列表查看");refreshOverview();}
                else{JSONObject bundle=(JSONObject)answer;remote=bundle.optJSONObject("remote");JSONObject info=bundle.optJSONObject("preview");previewId=CloudProtocol.id();previewFingerprint=bundle.optString("fingerprint");
                    JSONObject cloudSettings=remote.optJSONObject("settings");preview=JsonData.object("id",previewId,"created_at",info.optString("created_at"),"device",info.optString("device"),"added",info.optInt("added"),"total",info.optInt("total"),"pins",info.optInt("pins"),"persona",cloudSettings.optString("persona"),"proactive_enabled",cloudSettings.optBoolean("proactive_enabled"),"idle_seconds",cloudSettings.optLong("idle_seconds"),"cooldown_seconds",cloudSettings.optLong("cooldown_seconds"),"summary",remote.optJSONObject("memory").optString("summary"));done("预览完成；确认后才合并，不覆盖本地已有消息");}
            });
        }catch(Exception|OutOfMemoryError failure){main.post(()->{if(!current(ticket)||!account.equals(email()))return;if(failure instanceof DriveApi.Failure&&((DriveApi.Failure)failure).expired)clearToken();if(action.startsWith("notes:"))notesStatus="笔记同步未完成："+error(failure)+"；已保存的本机笔记不受影响";if(action.startsWith("story:")||action.startsWith("story-replace:"))storyStatus="角色故事云同步未完成："+error(failure);done(error(failure));});}});
    }
    private void replaceStoryFromCloud(int ticket,String account,String token)throws Exception{
        JSONArray snapshots=drive.listStories(token);
        if(snapshots.length()==0)throw new IllegalArgumentException("Google Drive 上还没有角色故事文件");
        if(!current(ticket))return;
        JSONObject remoteDoc=drive.downloadStory(token,snapshots.getJSONObject(0).getString("id"));
        JSONObject replaceResult=ai.storyCloudReplace(remoteDoc);
        final int totalCount=replaceResult.optInt("total",0);
        main.post(()->{if(!current(ticket)||!account.equals(email()))return;storyStatus="已从 Google Drive 覆盖本机故事（共"+totalCount+"章）";done(storyStatus);});
    }
    private void synchronizeStory(int ticket,String account,String token)throws Exception{
        JSONArray snapshots=drive.listStories(token);int added=0;
        if(snapshots.length()>0){
            if(!current(ticket))return;
            JSONObject remoteDoc=drive.downloadStory(token,snapshots.getJSONObject(0).getString("id"));
            JSONObject mergeResult=ai.storyCloudMerge(remoteDoc);
            added=mergeResult.optInt("added",0);
        }
        if(!current(ticket))return;
        JSONObject merged=ai.storyCloudExport();
        CloudPrivacy.check(merged.toString());if(merged.toString().contains(token))throw new IllegalArgumentException("故事文本包含当前Google令牌，未上传");
        drive.uploadStory(token,merged);
        final int addedCount=added;final int totalCount=merged.optJSONArray("chapters")!=null?merged.optJSONArray("chapters").length():0;
        main.post(()->{if(!current(ticket)||!account.equals(email()))return;storyStatus="角色故事已同步到Google Drive（合并新增"+addedCount+"章，共"+totalCount+"章）";done(storyStatus);});
    }
    private void synchronizeNotes(int ticket,String account,String token,String folderId)throws Exception{
        if(!folderId.isEmpty())drive.noteFolder(token,folderId);
        JSONArray snapshots=drive.listNotes(token,folderId);JSONObject merged=NoteProtocol.document(new JSONArray());int conflicts=0;
        for(int i=snapshots.length()-1;i>=0;i--){if(!current(ticket))return;JSONObject document=drive.downloadNotes(token,snapshots.getJSONObject(i).getString("id"));merged=NoteProtocol.merge(merged,document);conflicts+=merged.optInt("conflicts");}
        int markdownCount=0;if(!folderId.isEmpty()){JSONObject localNotes;synchronized(notesLock){if(!current(ticket))return;localNotes=ReminderStore.exportNotes(activity);}JSONObject previous=NoteProtocol.merge(merged,localNotes);JSONObject markdown=drive.markdownNotes(token,folderId,previous);JSONArray imported=markdown.getJSONArray("notes");for(int m=0;m<imported.length();m++)if(!imported.getJSONObject(m).getBoolean("deleted"))markdownCount++;merged=NoteProtocol.merge(merged,markdown);conflicts+=merged.optInt("conflicts");}
        synchronized(notesLock){if(!current(ticket))return;merged=ReminderStore.mergeNotes(activity,merged);conflicts+=merged.optInt("conflicts");notesStatus="云端笔记已合并到本机，正在上传；同步前副本已保留";}
        CloudPrivacy.check(merged.toString());if(merged.toString().contains(token))throw new IllegalArgumentException("笔记包含当前Google令牌，未上传");
        if(!current(ticket))return;drive.uploadNotes(token,merged,folderId);final int copies=conflicts;final int mdCount=markdownCount;
        main.post(()->{if(!current(ticket)||!account.equals(email()))return;notesLast=java.time.Instant.now().toString();notesStatus="笔记双向同步完成"+(folderId.isEmpty()?"":"；已读取"+mdCount+"篇笔记（含长文分篇）")+(copies>0?"；保留了"+copies+"份冲突副本":"")+"；同步期间的新修改可再次同步";done(notesStatus);});
    }
    void restore(String id,boolean settings){
        if(busy){notice("正在处理，请稍后恢复");return;}
        if(remote==null||preview==null||!previewId.equals(id)){notice("预览已失效，请重新读取并选择备份");return;}
        if(ai.busy()){notice("聊天或图片分析正在处理，请结束后重新预览恢复");return;}
        int ticket=begin("合并恢复");if(ticket<0)return;restoring=true;JSONObject document=remote;String fingerprint=previewFingerprint;
        worker.execute(()->{try{String result=ai.cloudRestore(document,settings,fingerprint);main.post(()->{if(!current(ticket))return;restoring=false;remote=null;preview=null;done(result);refreshOverview();});}
            catch(Exception|OutOfMemoryError failure){main.post(()->{if(!current(ticket))return;restoring=false;remote=null;preview=null;done(error(failure));});}});
    }
    static String fingerprint(JSONObject document)throws Exception{JSONObject copy=new JSONObject(document.toString());copy.remove("created_at");byte[] hash=MessageDigest.getInstance("SHA-256").digest(copy.toString().getBytes(StandardCharsets.UTF_8));StringBuilder out=new StringBuilder();for(byte b:hash)out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();}
    private String error(Throwable failure){if(failure instanceof OutOfMemoryError)return "当前设备内存不足以处理这份备份，原数据保留；请关闭其他应用后重试或在电脑端拆分备份";if(failure instanceof DriveApi.Failure||failure instanceof IllegalArgumentException)return failure.getMessage();if(failure instanceof java.net.SocketTimeoutException)return "网络请求超时，本地原数据保留，请重试";if(failure instanceof java.net.UnknownHostException||failure instanceof java.net.ConnectException||failure instanceof javax.net.ssl.SSLException)return "无法连接Google Drive，请检查网络、代理和系统时间；本地原数据保留";if(failure instanceof org.json.JSONException||failure instanceof java.nio.charset.CharacterCodingException)return "备份JSON字段、类型或编码不符，未恢复数据";if(failure instanceof java.io.IOException)return "网络或本机存储异常，请检查连接和空间；本地原数据保留";return "操作失败，本地原数据保留；请检查OAuth配置或备份格式";}
    void destroy(){if(restoring){closed=true;worker.shutdown();return;}cancel();closed=true;clearToken();worker.shutdown();}
}

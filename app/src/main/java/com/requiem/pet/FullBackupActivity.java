package com.requiem.pet;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Local document picker flow; archive work stays off the UI thread. */
public final class FullBackupActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private TextView status;private LinearLayout content;private volatile boolean running,restoreScheduled,destroyed;private AlertDialog confirmDialog;private Button chooser;private String mode;private Uri source;private char[] password;private File stage;private JSONObject info;private long progressAt;
    private static String date(long time){return time<=0?"暂无":new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.CHINA).format(new Date(time));}
    @Override public void onCreate(Bundle saved){super.onCreate(saved);mode=getIntent().getStringExtra("mode");getWindow().setStatusBarColor(PetTheme.PAPER);getWindow().setNavigationBarColor(PetTheme.PAPER);
        ScrollView scroll=new ScrollView(this);content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);int p=(int)(20*getResources().getDisplayMetrics().density);content.setPadding(p,p,p,p);content.setBackgroundColor(PetTheme.PAPER);scroll.addView(content);setContentView(scroll);
        text("import".equals(mode)?"导入完整备份":"完整备份",21);status=text("",15);JSONObject h=FullBackup.status(this);text("上次备份："+date(h.optLong("exportedAt"))+"\n上次导入："+date(h.optLong("importedAt"))+"\n导入来源日期："+date(h.optLong("sourceCreatedAt")),15);
        if("import".equals(mode)){chooser=button("选择备份文件",()->{Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);try{startActivityForResult(intent,2);}catch(Exception failure){status.setText("系统文件选择器不可用");}});}else passwordForm(false);
        button("返回设置",()->{if(!running)finish();});
    }
    private TextView text(String value,int size){TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(0xff294735);v.setPadding(0,10,0,10);content.addView(v);return v;}
    private Button button(String title,Runnable action){Button b=new Button(this);b.setText(title);b.setTextSize(15);b.setTextColor(0xff315c40);b.setAllCaps(false);b.setMinHeight((int)(48*getResources().getDisplayMetrics().density));content.addView(b,new LinearLayout.LayoutParams(-1,-2));b.setOnClickListener(v->{if(!running)action.run();});return b;}
    private EditText passwordField(String hint){EditText e=new EditText(this);e.setHint(hint);e.setTextSize(16);e.setSingleLine();e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);e.setSaveEnabled(false);content.addView(e);return e;}
    private void passwordForm(boolean importing){text(importing?"输入备份密码":"设置备份密码（至少6位）",16);text("备份包含素材、聊天、记忆、设置和接口密钥。密码不会保存，遗忘后无法解密。",15);EditText first=passwordField("备份密码"),second=importing?null:passwordField("再次输入密码");
        Button action=button(importing?"读取备份日期":"选择保存位置并备份",()->{char[] value=first.getText().toString().toCharArray();try{FullBackupArchive.password(value);if(second!=null&&!Arrays.equals(value,second.getText().toString().toCharArray()))throw new IllegalArgumentException("两次密码不一致");password=value;first.setText("");if(second!=null)second.setText("");if(importing)inspect();else{Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"桌宠完整备份-"+new java.text.SimpleDateFormat("yyyy-MM-dd-HHmmss",Locale.ROOT).format(new Date())+".rqbackup");startActivityForResult(intent,1);}}catch(Exception e){Arrays.fill(value,'\0');status.setText(e.getMessage()==null?"无法打开文件选择器":e.getMessage());}});
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null){clearPassword();status.setText("已取消，当前数据未改变");return;}if(request==1)export(data.getData());else if(request==2){source=data.getData();chooser.setEnabled(false);passwordForm(true);}}
    private void progress(long bytes){long now=SystemClock.elapsedRealtime();if(now-progressAt<250)return;progressAt=now;show("正在处理 "+(bytes/1048576)+" MB，请保持此页面打开");}
    private void show(String value){runOnUiThread(()->{if(!isDestroyed())status.setText(value);});}
    private void clearPassword(){if(password!=null){Arrays.fill(password,'\0');password=null;}}
    private void export(Uri target){if(password==null){status.setText("请重新输入密码");return;}running=true;status.setText("正在准备完整备份…");worker.execute(()->{File snapshot=new File(FullBackup.work(this),"export-"+UUID.randomUUID()),archive=new File(FullBackup.work(this),"export-"+UUID.randomUUID()+".rqbackup");AiController ai=AiController.get(this);boolean locked=false;try{
            ai.beginFullBackup();locked=true;JSONObject meta=FullBackup.snapshot(this,snapshot);ai.endFullBackup();locked=false;
            try(OutputStream out=new FileOutputStream(archive)){FullBackupArchive.pack(snapshot,out,password,meta,this::progress);}try(InputStream in=new FileInputStream(archive);OutputStream out=getContentResolver().openOutputStream(target,"wt")){if(out==null)throw new IOException("保存位置不可写");byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
            FullBackup.recorded(this,"exportedAt",meta.getLong("createdAt"));show("完整备份已保存\n备份日期："+date(meta.getLong("createdAt")));
        }catch(Exception e){show("备份未完成，当前数据保留。"+(e.getMessage()==null?"请重试":e.getMessage()));try{android.provider.DocumentsContract.deleteDocument(getContentResolver(),target);}catch(Exception ignored){}}
        finally{if(locked)ai.endFullBackup();clearPassword();try{FullBackup.remove(snapshot);FullBackup.remove(archive);}catch(Exception ignored){}running=false;}});}
    private void inspect(){if(password==null)return;running=true;status.setText("正在解密并校验完整备份…");File previous=stage;stage=new File(FullBackup.work(this),"restore-"+UUID.randomUUID());File selected=stage;worker.execute(()->{try{
            if(previous!=null)FullBackup.remove(previous);
            if(!selected.mkdirs())throw new IOException("无法创建恢复临时目录");try(InputStream in=getContentResolver().openInputStream(source)){if(in==null)throw new IOException("备份文件无法读取");info=FullBackupArchive.unpack(in,selected,password,this::progress);}FullBackup.prepareRestore(this,selected,info);
            runOnUiThread(()->{if(isDestroyed())return;status.setText("校验通过\n备份日期："+date(info.optLong("createdAt"))+"\n版本："+info.optString("versionName")+"\n文件数："+info.optJSONArray("entries").length());button("导入这份备份",this::confirmRestore);});
        }catch(Exception e){show("未导入，当前数据保留。"+(e.getMessage()==null?"密码错误或文件损坏":e.getMessage()));try{FullBackup.remove(selected);}catch(Exception ignored){}}
        finally{clearPassword();running=false;if((isFinishing()||isDestroyed()||destroyed)&&!restoreScheduled)try{FullBackup.remove(selected);}catch(Exception ignored){}}});}
    private void confirmRestore(){if(running||restoreScheduled||confirmDialog!=null||isFinishing()||isDestroyed())return;AlertDialog dialog=new AlertDialog.Builder(this).setTitle("导入完整备份").setMessage("备份日期："+date(info.optLong("createdAt"))+"\n\n将替换当前全部素材、聊天、记忆和设置，并重新打开应用。系统权限与 Google 登录需重新确认。").setNegativeButton("取消",null).setPositiveButton("替换并导入",(d,w)->{if(running||restoreScheduled)return;try{FullBackup.scheduleRestore(this,stage,info);restoreScheduled=true;running=true;startActivity(new Intent(this,FullBackupRestartActivity.class).putExtra("pid",android.os.Process.myPid()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}catch(Exception e){restoreScheduled=false;running=false;try{FullBackup.remove(new File(FullBackup.work(this),"restore.json"));}catch(Exception ignored){}status.setText("未导入：无法准备重启，请重试");}}).create();confirmDialog=dialog;dialog.setOnDismissListener(d->{if(confirmDialog==dialog)confirmDialog=null;});dialog.show();}
    @Override public void onBackPressed(){if(!running)super.onBackPressed();}
    @Override protected void onDestroy(){super.onDestroy();destroyed=true;if(confirmDialog!=null){confirmDialog.dismiss();confirmDialog=null;}if(!running){clearPassword();if(stage!=null&&!restoreScheduled&&!worker.isShutdown())try{File toRemove=stage;worker.execute(()->{try{FullBackup.remove(toRemove);}catch(Exception ignored){}});}catch(RejectedExecutionException ignored){}}worker.shutdown();}
}

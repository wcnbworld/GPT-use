package com.requiem.pet;
import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.TextView;
/** Separate, short-lived process so restored preferences are never overwritten by old caches. */
public final class FullBackupRestartActivity extends Activity {
 @Override public void onCreate(Bundle state){super.onCreate(state);TextView text=new TextView(this);text.setText("正在导入完整备份并重新打开桌宠…");text.setTextSize(17);text.setPadding(30,50,30,30);setContentView(text);int pid=getIntent().getIntExtra("pid",-1);
  new Handler(Looper.getMainLooper()).postDelayed(()->{if(pid>0&&pid!=android.os.Process.myPid())android.os.Process.killProcess(pid);new Handler(Looper.getMainLooper()).postDelayed(()->{startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));finish();},700);},300);
 }
}

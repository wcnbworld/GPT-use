package com.requiem.pet;
import android.app.Application;
public final class PetApplication extends Application {
 @Override public void onCreate(){super.onCreate();
  if(android.os.Build.VERSION.SDK_INT>=28&&android.app.Application.getProcessName().endsWith(":backup_restart"))return;
  android.app.ActivityManager manager=getSystemService(android.app.ActivityManager.class);
  java.util.List<android.app.ActivityManager.RunningAppProcessInfo> processes=manager.getRunningAppProcesses();
  if(processes!=null)for(android.app.ActivityManager.RunningAppProcessInfo process:processes)if(process.pid==android.os.Process.myPid()&&process.processName.endsWith(":backup_restart"))return;
  try{FullBackup.recover(this);}catch(Exception failed){throw new IllegalStateException("完整备份恢复未完成，原数据保留，请检查可用空间后重启",failed);}
Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();Thread.setDefaultUncaughtExceptionHandler((thread,failure)->{
  try{getSharedPreferences("crash_diagnostics",0).edit().putString("lastCrash",JsonData.object("at",System.currentTimeMillis(),"threadId",thread.getId(),"crash",CrashRecord.describe(failure)).toString()).commit();}catch(Throwable ignored){}
  if(previous!=null)previous.uncaughtException(thread,failure);else{android.os.Process.killProcess(android.os.Process.myPid());System.exit(10);}
 });PetTimer.restore(this);if(FullBackup.restoredThisStart)ReminderStore.restore(this);}
}

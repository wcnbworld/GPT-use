package com.requiem.pet;
import android.app.*;
import android.content.Context;
import android.os.Build;
import org.json.*;
final class ProcessDiagnostics {
 static JSONObject snapshot(Context c){JSONObject crash;try{crash=new JSONObject(c.getSharedPreferences("crash_diagnostics",0).getString("lastCrash","{}"));}catch(Exception ignored){crash=new JSONObject();}
  JSONArray exits=new JSONArray();if(Build.VERSION.SDK_INT>=30)try{for(ApplicationExitInfo info:c.getSystemService(ActivityManager.class).getHistoricalProcessExitReasons(c.getPackageName(),0,8))exits.put(JsonData.object("at",info.getTimestamp(),"reason",info.getReason(),"reasonLabel",label(info.getReason()),"status",info.getStatus(),"importance",info.getImportance(),"pssKb",info.getPss()));}catch(RuntimeException ignored){}
  return JsonData.object("lastCrash",crash,"recentExits",exits);
 }
 private static String label(int reason){switch(reason){case 1:return "进程自行结束";case 2:return "进程被信号终止";case 3:return "内存不足被回收";case 4:return "Java崩溃";case 5:return "原生崩溃";case 6:return "应用无响应";case 8:return "权限变化导致结束";case 9:return "资源使用超限";case 10:return "用户或系统请求停止";case 11:return "用户停止";case 15:return "应用状态变化";case 16:return "覆盖升级";default:return "其他系统退出原因";}}
}

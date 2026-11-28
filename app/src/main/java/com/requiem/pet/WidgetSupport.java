package com.requiem.pet;
import android.appwidget.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import org.json.JSONObject;
/** Read-only launcher diagnostics, cached to avoid polling system services each UI tick. */
final class WidgetSupport {
 private static JSONObject cached;private static long checked;
 static synchronized void invalidate(){cached=null;}
 static String version(Context c){try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(PackageManager.NameNotFoundException e){return "未知版本";}}
 static void recheck(Context c){c.getPackageManager().setComponentEnabledSetting(new ComponentName(c,PetWidgetProvider.class),PackageManager.COMPONENT_ENABLED_STATE_ENABLED,PackageManager.DONT_KILL_APP);invalidate();PetWidgetProvider.refresh(c);}
 static synchronized JSONObject snapshot(Context c){
  long now=SystemClock.elapsedRealtime();if(cached!=null&&now-checked<15000)return cached;
  PackageManager pm=c.getPackageManager();boolean feature=pm.hasSystemFeature(PackageManager.FEATURE_APP_WIDGETS),external=(c.getApplicationInfo().flags&ApplicationInfo.FLAG_EXTERNAL_STORAGE)!=0,enabled=false,registered=false,pin=false;String launcher="未识别桌面",failure="";
  try{ComponentName component=new ComponentName(c,PetWidgetProvider.class);ActivityInfo receiver=pm.getReceiverInfo(component,PackageManager.GET_META_DATA);int state=pm.getComponentEnabledSetting(component);enabled=state==PackageManager.COMPONENT_ENABLED_STATE_ENABLED||state==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT&&receiver.enabled;
   AppWidgetManager manager=AppWidgetManager.getInstance(c);for(AppWidgetProviderInfo info:manager.getInstalledProvidersForPackage(c.getPackageName(),android.os.Process.myUserHandle()))if(component.equals(info.provider)){registered=true;break;}
   pin=manager.isRequestPinAppWidgetSupported();ResolveInfo home=pm.resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),PackageManager.MATCH_DEFAULT_ONLY);if(home!=null&&home.activityInfo!=null)launcher=home.loadLabel(pm)+"（"+home.activityInfo.packageName+"）";
  }catch(RuntimeException|PackageManager.NameNotFoundException e){failure="系统小部件检测未完成";}
  String status=failure.isEmpty()?WidgetModel.supportStatus(feature,external,enabled,registered,pin):failure;
  cached=JsonData.object("version",version(c),"miui",launcher.toLowerCase(java.util.Locale.ROOT).contains("miui")||"xiaomi".equalsIgnoreCase(Build.MANUFACTURER)||"redmi".equalsIgnoreCase(Build.MANUFACTURER),"launcher",launcher,"feature",feature,"external",external,"enabled",enabled,"registered",registered,"pinSupported",pin,"status",status);checked=now;return cached;
 }
}

package com.requiem.pet;

import android.content.Context;
import android.app.Activity;
import android.content.ComponentName;
import android.provider.Settings;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.SystemClock;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** App lookup is local; only launcher-visible packages are queried. */
final class PhoneOperations {
    static final class App extends AppAlias.Entry {App(String label,String packageName){super(label,packageName);}}
    static final class Plan {final PhoneCommand command;final String packageName,targetPackage,description;String receipt="";Plan(PhoneCommand command,String packageName,String target,String description){this.command=command;this.packageName=packageName;this.targetPackage=target;this.description=description;}}
    private static long appsAt;
    private static List<App> cached=new ArrayList<>();
    static synchronized List<App> apps(Context context){
        if(appsAt==0||SystemClock.uptimeMillis()-appsAt>60000){
            LinkedHashMap<String,App> map=new LinkedHashMap<>();
            Intent launch=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            for(ResolveInfo info:context.getPackageManager().queryIntentActivities(launch,0)){
                String pkg=info.activityInfo.packageName;if(pkg.equals(context.getPackageName()))continue;
                map.put(pkg,new App(info.loadLabel(context.getPackageManager()).toString(),pkg));
            }
            cached=new ArrayList<>(map.values());cached.sort((a,b)->a.label.compareToIgnoreCase(b.label));appsAt=SystemClock.uptimeMillis();
        }
        return new ArrayList<>(cached);
    }
    static JSONObject snapshot(Context context){
        JSONArray choices=new JSONArray();for(App app:apps(context))choices.put(JsonData.object("label",app.label,"package",app.packageName));
        boolean authorized=authorized(context);
        String status=PhoneControlService.available()?PhoneControlService.status():authorized?"无障碍授权仍在，服务暂未连接；先等待系统恢复，持续未连接时再到设置重连，并检查后台省电与自启动":"尚未授予无障碍权限；卸载重装后需重新手动开启，覆盖安装通常可保留";
        return JsonData.object("enabled",PhoneControlService.available(),"authorized",authorized,"oneShotScreenshot",OneShotScreenCapture.available(),"status",status,"apps",choices,"context",PhoneControlService.observedForeground(context).json());
    }
    static boolean authorized(Context context){
        String enabled=Settings.Secure.getString(context.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if(enabled==null)return false;
        ComponentName wanted=new ComponentName(context,PhoneControlService.class);
        for(String entry:enabled.split(":"))if(wanted.equals(ComponentName.unflattenFromString(entry)))return true;
        return false;
    }
    static String execute(Context caller,Plan plan,boolean closeWindow){
        Activity activity=caller instanceof Activity?(Activity)caller:null;
        if(PhoneSettings.handles(plan.command)){try{plan.receipt=PhoneSettings.execute(caller,plan.command,plan.packageName);return "";}catch(RuntimeException failure){return "系统未接受此操作，请在手机设置中手动调整";}}
        if(!"open".equals(plan.command.kind)&&!PhoneControlService.available())return "操作服务未连接，请在系统无障碍设置重新开启";
        if(PhoneControlService.busy())return "上一个操作尚未结束，请稍后重试";
        if("open".equals(plan.command.kind)){
            // Start while the calling Activity is still foreground; OEMs may block a background launch.
            Intent intent=caller.getPackageManager().getLaunchIntentForPackage(plan.packageName);
            if(intent==null)return "应用启动入口不可用，请重新选择";
            try{if(activity==null)intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);caller.startActivity(intent);PhoneControlService.noteOpenRequested();if(closeWindow&&activity!=null)activity.finish();return "";}
            catch(RuntimeException failure){return "应用启动失败，请检查系统启动限制";}
        }
        if(closeWindow&&activity!=null)activity.finish();
        else if(activity!=null&&!activity.moveTaskToBack(true))return "无法退到后台，操作未执行";
        PhoneControlService.execute(plan);return "";
    }
    private static App resolve(Context context,String query){
        List<App> matches=AppAlias.matches(apps(context),query);
        if(matches.isEmpty())throw new IllegalArgumentException("没有找到「"+query+"」对应的已安装应用，请确认应用名称或从列表选择");
        if(matches.size()>1){StringBuilder names=new StringBuilder();for(App app:matches){if(names.length()>0)names.append("、");names.append(app.label);}throw new IllegalArgumentException("匹配到多个应用："+names+"。请从应用列表选择对应项，或使用完整包名");}
        return matches.get(0);
    }
    static Plan prepare(Context context,String raw){
        PhoneCommand command=PhoneCommand.parse(raw);
        if(PhoneSettings.handles(command)){
            if(!command.appName.isEmpty()){
                App app=AppAlias.self(command.appName)?new App("桌宠软件",context.getPackageName()):resolve(context,command.appName);
                return new Plan(command,app.packageName,"",command.description+"\n目标应用："+app.label);
            }
            return new Plan(command,"","",command.description);
        }
        if(!"open".equals(command.kind)&&!PhoneControlService.available())throw new IllegalArgumentException("请先在系统设置开启桌宠软件的无障碍服务");
        if("open".equals(command.kind)||("remove_task".equals(command.kind)&&!command.argument.isEmpty())){
            App app=resolve(context,command.argument);return new Plan(command,app.packageName,"remove_task".equals(command.kind)?app.packageName:"",command.description+"\n应用包名："+app.packageName);
        }
        if("home".equals(command.kind)||"recents".equals(command.kind))return new Plan(command,"","",command.description);
        String target=PhoneControlService.targetPackage();
        if(target.isEmpty())throw new IllegalArgumentException("请先打开要操作的应用，再通过宠物进入本软件准备指令");
        String label=target;try{label=context.getPackageManager().getApplicationLabel(context.getPackageManager().getApplicationInfo(target,0)).toString();}catch(Exception ignored){}
        return new Plan(command,"",target,command.description+"\n目标应用："+label+"\n执行时桌宠软件会退到后台，对该应用操作一次。");
    }
}

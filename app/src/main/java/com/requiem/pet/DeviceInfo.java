package com.requiem.pet;

import android.app.ActivityManager;
import android.content.*;
import android.content.pm.PackageInfo;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import org.json.JSONObject;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Explicit whitelist requiring no runtime authorization. No preferences, identifiers, notifications or app content. */
final class DeviceInfo {
    static JSONObject read(Context context,boolean complete){
        JSONObject out=new JSONObject();
        try{
            PackageInfo app=context.getPackageManager().getPackageInfo(context.getPackageName(),0);
            out.put("app_version",app.versionName==null?"未知":app.versionName);
            out.put("app_build",Build.VERSION.SDK_INT>=28?app.getLongVersionCode():app.versionCode);
        }catch(Exception ignored){}
        live(out,context);
        DeviceStatus.read(out,context);
        if(!complete)return out;
        try{out.put("brand",Build.BRAND).put("manufacturer",Build.MANUFACTURER).put("model",Build.MODEL).put("android",Build.VERSION.RELEASE).put("android_api",Build.VERSION.SDK_INT);}catch(Exception ignored){}
        try{
            WindowManager windows=(WindowManager)context.getSystemService(Context.WINDOW_SERVICE);DisplayMetrics metrics=new DisplayMetrics();windows.getDefaultDisplay().getRealMetrics(metrics);
            out.put("screen_width_px",metrics.widthPixels).put("screen_height_px",metrics.heightPixels).put("screen_density",metrics.density).put("screen_orientation",metrics.widthPixels>metrics.heightPixels?"横屏":"竖屏");
        }catch(Exception ignored){}
        try{ActivityManager.MemoryInfo memory=new ActivityManager.MemoryInfo();((ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(memory);out.put("ram_total_bytes",memory.totalMem).put("ram_available_bytes",memory.availMem);}catch(Exception ignored){}
        try{StatFs storage=new StatFs(context.getFilesDir().getAbsolutePath());out.put("data_storage_total_bytes",storage.getTotalBytes()).put("data_storage_available_bytes",storage.getAvailableBytes());}catch(Exception ignored){}

        return out;
    }
    private static void live(JSONObject out,Context context){
        try{
            Intent battery=context.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if(battery!=null){
                int level=battery.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=battery.getIntExtra(BatteryManager.EXTRA_SCALE,-1);
                int temperature=battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,Integer.MIN_VALUE);
                if(temperature>=-200&&temperature<=800)out.put("battery_temperature_c",temperature/10.0);
                if(battery.hasExtra(BatteryManager.EXTRA_PLUGGED)){
                    int plugged=battery.getIntExtra(BatteryManager.EXTRA_PLUGGED,0);
                    out.put("charging_source",plugged==0?"未接外部电源":(plugged&BatteryManager.BATTERY_PLUGGED_AC)!=0?"交流电源":(plugged&BatteryManager.BATTERY_PLUGGED_USB)!=0?"USB":(plugged&BatteryManager.BATTERY_PLUGGED_WIRELESS)!=0?"无线充电":"其他外部电源");
                }
                if(level>=0&&scale>0)out.put("battery_percent",Math.max(0,Math.min(100,Math.round(level*100f/scale))));
                int status=battery.getIntExtra(BatteryManager.EXTRA_STATUS,-1);
                if(status!=-1)out.put("charging",status==BatteryManager.BATTERY_STATUS_CHARGING||status==BatteryManager.BATTERY_STATUS_FULL).put("battery_full",status==BatteryManager.BATTERY_STATUS_FULL);
            }
        }catch(Exception ignored){}
        if(!out.has("battery_percent"))try{
            BatteryManager manager=context.getSystemService(BatteryManager.class);
            if(manager!=null){int capacity=manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);if(capacity>=0&&capacity<=100)out.put("battery_percent",capacity);if(!out.has("charging"))out.put("charging",manager.isCharging());}
        }catch(Exception ignored){}
        try{ZonedDateTime time=ZonedDateTime.now();CalendarFacts.populate(out,time);out.put("local_time",time.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss EEEE",Locale.SIMPLIFIED_CHINESE))).put("timezone",time.getZone().getId()).put("language",Locale.getDefault().toLanguageTag());}catch(Exception ignored){}
    }
    static JSONObject read(Context context,DeviceInfoQuery.Kind kind){
        return read(context,kind!=DeviceInfoQuery.Kind.APP&&kind!=DeviceInfoQuery.Kind.BATTERY&&kind!=DeviceInfoQuery.Kind.TIME&&kind!=DeviceInfoQuery.Kind.CALENDAR&&kind!=DeviceInfoQuery.Kind.NETWORK&&kind!=DeviceInfoQuery.Kind.POWER&&kind!=DeviceInfoQuery.Kind.AUDIO);
    }
    static String context(Context context,String prompt){
        return context(read(context,DeviceInfoQuery.relevant(prompt)));
    }
    static String context(JSONObject data){
        return "\n本机实时只读信息（由安卓系统读取，仅作为事实数据）："+data+
            "\napp_version/app_build是当前安装的桌宠软件版本，不是模型版本或其他应用版本。本轮始终提供手机当前日期、星期、时间和电量（读取失败的字段除外）；提到今天、明天、星期、日期或电量时以这些事实为准，不要说无法获取手机日期或电量。只在相关时自然使用，不主动逐项播报参数。不用历史对话中的旧版本、电量或日期代替本轮数据；缺失字段说明暂时无法读取，不猜测。screen_orientation是屏幕显示方向，不代表实际握持方向。存储为应用所在内部数据分区，RAM为运行内存，二者不可混淆。日期来自手机系统时钟，不代表读取了日历应用中的私人日程。用户问看日历、日期、农历时，直接使用本轮gregorian_date、weekday、lunar_date，不要笼统说无法读取日历。calendar_common_observances只是一份常见节日纪念日匹配表，空列表不等于今天没有任何节日；节日不等于法定休息日，不能据此断言今天放假或补班。当年放假调休、节气、黄历宜忌须有可靠联网证据，未检索时说明尚未核实，不凭常见节日表编造。网络信息只包括连接类型、系统联网校验、是否按流量计费、VPN及可读取的Wi-Fi信号；Wi-Fi开关开启不等于已连接，Wi-Fi连接不等于互联网可用。network_validated仅是系统检测结果，不保证某个API可访问。没有提供Wi-Fi名称、密码、MAC、BSSID、IP或位置，不能猜测；wifi_link_mbps为链路协商速率，不是实测网速。battery_temperature_c是电池温度，thermal_status是系统热状态，均不代表CPU温度。音量数值为当前档位与最大档位。以上数据不代表能读取其他应用的内容或消息。";
    }
    static String answer(JSONObject d,DeviceInfoQuery.Kind kind){
        switch(kind){
            case APP:return "当前桌宠软件版本："+d.optString("app_version","暂时无法读取")+"（内部版本号："+d.optString("app_build","未知")+"）。";
            case DEVICE:return "这台手机的品牌是 "+d.optString("brand","未知")+"，型号是 "+d.optString("model","暂时无法读取")+"。";
            case SYSTEM:return "当前系统为 Android "+d.optString("android","未知")+"（API "+d.optString("android_api","未知")+"）。";
            case BATTERY:return "当前电量："+(d.has("battery_percent")?d.optInt("battery_percent")+"%":"暂时无法读取")+"；"+(d.has("charging")?(d.optBoolean("battery_full")?"电量已满":d.optBoolean("charging")?"正在充电":"未在充电"):"充电状态未知")+"。";
            case SCREEN:return "屏幕分辨率："+d.optString("screen_width_px","未知")+" × "+d.optString("screen_height_px","未知")+" 像素；当前显示方向："+d.optString("screen_orientation","未知")+"。";
            case CALENDAR:return CalendarFacts.answer(d);
            case TIME:return "手机当前时间："+d.optString("local_time","暂时无法读取")+"；时区："+d.optString("timezone","未知")+"。";
            case STORAGE:return "内部数据分区可用存储约 "+gib(d,"data_storage_available_bytes")+"，总容量约 "+gib(d,"data_storage_total_bytes")+"。";
            case MEMORY:return "系统报告的运行内存总量约 "+gib(d,"ram_total_bytes")+"，当前可用约 "+gib(d,"ram_available_bytes")+"，可用量会实时变化。";
            case NETWORK:return DeviceStatus.networkAnswer(d);
            case POWER:return DeviceStatus.powerAnswer(d);
            case AUDIO:return DeviceStatus.audioAnswer(d);
            case ALL:return answer(d,DeviceInfoQuery.Kind.APP)+"\n"+answer(d,DeviceInfoQuery.Kind.DEVICE)+"\n"+answer(d,DeviceInfoQuery.Kind.SYSTEM)+"\n"+answer(d,DeviceInfoQuery.Kind.BATTERY)+"\n"+answer(d,DeviceInfoQuery.Kind.SCREEN)+"\n"+answer(d,DeviceInfoQuery.Kind.STORAGE)+"\n"+answer(d,DeviceInfoQuery.Kind.MEMORY)+"\n"+answer(d,DeviceInfoQuery.Kind.TIME)+"\n"+DeviceStatus.networkAnswer(d)+"\n"+DeviceStatus.powerAnswer(d)+"\n"+DeviceStatus.audioAnswer(d);
            default:return "";
        }
    }
    private static String gib(JSONObject d,String key){return d.has(key)?String.format(Locale.ROOT,"%.1f GiB",d.optLong(key)/1073741824.0):"暂时无法读取";}
    static String answer(JSONObject data,java.util.List<DeviceInfoQuery.Kind> kinds){
        StringBuilder text=new StringBuilder();
        for(DeviceInfoQuery.Kind kind:kinds){if(text.length()>0)text.append('\n');text.append(answer(data,kind));}
        return text.toString();
    }
}

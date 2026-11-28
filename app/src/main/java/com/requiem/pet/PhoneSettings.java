package com.requiem.pet;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.provider.Settings;

/** Explicit user commands only; no accessibility required for audio or settings intents. */
final class PhoneSettings {
    static boolean handles(PhoneCommand c){return c.kind.equals("ringer")||c.kind.equals("volume")||c.kind.equals("settings")||c.kind.equals("torch")||c.kind.equals("rotation");}
    static String execute(Context context,PhoneCommand command,String packageName){
        if(command.kind.equals("torch"))return TorchControl.execute(context,command.argument.equals("on"));
        if(command.kind.equals("rotation"))return RotationControl.execute(context,command.argument);
        if(command.kind.equals("settings")){
            java.util.List<PhoneSettingsNavigation.Destination> destinations=PhoneSettingsNavigation.destinations(command.argument,packageName);
            for(int i=0;i<destinations.size();i++){
                PhoneSettingsNavigation.Destination page=destinations.get(i);
                Intent intent=new Intent(page.action);
                if(!page.uriPackage.isEmpty())intent.setData(Uri.fromParts("package",page.uriPackage,null));
                if(!page.extraPackage.isEmpty())intent.putExtra(Settings.EXTRA_APP_PACKAGE,page.extraPackage);
                try{
                    open(context,intent);
                    String target=command.appName.isEmpty()?"":"「"+command.appName+"」的";
                    String note=i>0?"该手机未提供直达入口，请在此进入所需项目。":"请在页面中手动调整。";
                    if(command.argument.equals("app_info"))note="请在应用详情中选择权限等所需项目。";
                    if(command.argument.equals("app_battery"))note+="自启动等选项的位置由手机系统决定。";
                    if(i>0&&page.title.equals("系统设置"))target="";
                    return "已请求打开"+target+page.title+"。"+note;
                }catch(android.content.ActivityNotFoundException|SecurityException unavailable){/* Try the next allowlisted parent page. */}
            }
            return "系统未接受设置页面跳转，请手动打开手机设置；尚未修改任何设置。";
        }
        AudioManager audio=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
        if(audio==null)return "当前设备没有可用的音频设置服务。";
        if(command.kind.equals("volume")){
            VolumeCommand volume=VolumeCommand.decode(command.argument);
            try{return VolumeControl.apply(volume,new VolumeControl.Audio(){
                private int stream(String s){return s.equals("ring")?AudioManager.STREAM_RING:s.equals("notification")?AudioManager.STREAM_NOTIFICATION:s.equals("alarm")?AudioManager.STREAM_ALARM:AudioManager.STREAM_MUSIC;}
                public int min(String s){return android.os.Build.VERSION.SDK_INT>=28?audio.getStreamMinVolume(stream(s)):0;}
                public int max(String s){return audio.getStreamMaxVolume(stream(s));}
                public int get(String s){return audio.getStreamVolume(stream(s));}
                public boolean fixed(){return audio.isVolumeFixed();}
                public void set(String s,int value){audio.setStreamVolume(stream(s),value,AudioManager.FLAG_SHOW_UI);}
            });}catch(SecurityException denied){
                if(volume.stream.equals("ring")||volume.stream.equals("notification")){
                    try{open(context,new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));return "未修改"+volume.label()+"音量。请在系统允许桌宠的勿扰模式访问权限后重试。";}catch(RuntimeException unavailable){return "系统拒绝调整"+volume.label()+"音量，请检查勿扰模式访问权限。";}
                }
                return "系统拒绝调整"+volume.label()+"音量，请检查声音设置或输出设备限制。";
            }
        }
        int mode=command.argument.equals("silent")?AudioManager.RINGER_MODE_SILENT:command.argument.equals("vibrate")?AudioManager.RINGER_MODE_VIBRATE:AudioManager.RINGER_MODE_NORMAL;
        try{audio.setRingerMode(mode);}catch(SecurityException denied){
            NotificationManager manager=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
            if(manager!=null&&!manager.isNotificationPolicyAccessGranted()){
                try{open(context,new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));return "尚未修改声音模式。请在打开的页面允许桌宠的“勿扰模式访问权限”，然后再说一次指令。";}
                catch(RuntimeException unavailable){return "尚未修改声音模式。请到系统设置 → 特殊应用权限 → 勿扰模式访问权限，允许桌宠后再试。";}
            }
            return "系统拒绝修改声音模式，请在声音设置中手动调整。";
        }
        if(audio.getRingerMode()!=mode)return "系统未切换到指定声音模式，请检查手机声音设置。";
        return mode==AudioManager.RINGER_MODE_SILENT?"已设置铃声和通知静音，媒体音量不变。":mode==AudioManager.RINGER_MODE_VIBRATE?"已设置振动模式，媒体音量不变。":"已恢复响铃模式，媒体音量不变。";
    }
    private static void open(Context context,Intent intent){if(!(context instanceof Activity))intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);context.startActivity(intent);}
}

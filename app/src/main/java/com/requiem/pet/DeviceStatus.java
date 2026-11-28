package com.requiem.pet;

import android.content.Context;
import android.media.AudioManager;
import android.net.*;
import android.net.wifi.*;
import android.os.Build;
import android.os.PowerManager;
import org.json.JSONObject;

/** Small status whitelist. Never serializes Network/WifiInfo or reads network identifiers. */
final class DeviceStatus {
    static void read(JSONObject out,Context context){
        try{
            ConnectivityManager manager=context.getSystemService(ConnectivityManager.class);
            if(manager!=null){
                Network active=manager.getActiveNetwork();
                if(active==null)out.put("network_active",false);
                else {
                    NetworkCapabilities caps=manager.getNetworkCapabilities(active);
                    if(caps!=null){
                        boolean wifi=caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),cell=caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR),vpn=caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
                        String type=wifi?"Wi-Fi":cell?"移动网络":caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)?"以太网":"其他网络";
                        if(vpn)type=wifi?"VPN（底层 Wi-Fi）":cell?"VPN（底层移动网络）":"VPN（底层连接类型未知）";
                        out.put("network_active",true).put("network_type",type).put("network_vpn",vpn)
                            .put("network_validated",caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
                            .put("network_captive_portal",caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL))
                            .put("network_metered",manager.isActiveNetworkMetered());
                        if(wifi){
                            WifiInfo info=null;
                            if(Build.VERSION.SDK_INT>=29&&caps.getTransportInfo() instanceof WifiInfo)info=(WifiInfo)caps.getTransportInfo();
                            if(info==null){WifiManager wm=context.getApplicationContext().getSystemService(WifiManager.class);if(wm!=null)info=wm.getConnectionInfo();}
                            if(info!=null){
                                int rssi=info.getRssi();
                                if(rssi>=-126&&rssi<0)out.put("wifi_rssi_dbm",rssi).put("wifi_signal_level",WifiManager.calculateSignalLevel(rssi,5));
                                if(info.getLinkSpeed()>0)out.put("wifi_link_mbps",info.getLinkSpeed());
                                if(info.getFrequency()>0)out.put("wifi_frequency_mhz",info.getFrequency());
                            }
                        }
                    }
                }
            }
        }catch(RuntimeException|org.json.JSONException ignored){}
        try{WifiManager manager=context.getApplicationContext().getSystemService(WifiManager.class);if(manager!=null)out.put("wifi_enabled",manager.isWifiEnabled());}catch(RuntimeException|org.json.JSONException ignored){}
        try{
            PowerManager power=context.getSystemService(PowerManager.class);
            if(power!=null){out.put("power_saver",power.isPowerSaveMode()).put("screen_interactive",power.isInteractive());if(Build.VERSION.SDK_INT>=29)out.put("thermal_status",power.getCurrentThermalStatus());}
        }catch(RuntimeException|org.json.JSONException ignored){}
        try{
            AudioManager audio=context.getSystemService(AudioManager.class);
            if(audio!=null)out.put("ringer_mode",audio.getRingerMode()).put("media_volume",audio.getStreamVolume(AudioManager.STREAM_MUSIC))
                .put("media_volume_max",audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).put("ring_volume",audio.getStreamVolume(AudioManager.STREAM_RING)).put("ring_volume_max",audio.getStreamMaxVolume(AudioManager.STREAM_RING));
        }catch(RuntimeException|org.json.JSONException ignored){}
    }
    static String networkAnswer(JSONObject data){
        StringBuilder text=new StringBuilder("当前网络：");
        if(!data.has("network_active"))text.append("暂时无法读取");
        else if(!data.optBoolean("network_active"))text.append("没有默认网络连接");
        else {
            text.append(data.optString("network_type","类型未知"));
            if(data.optBoolean("network_captive_portal"))text.append("；系统提示可能需网页登录认证");
            else if(data.has("network_validated"))text.append(data.optBoolean("network_validated")?"；系统已确认可访问互联网":"；系统尚未确认互联网可用");
            if(data.has("network_metered"))text.append(data.optBoolean("network_metered")?"；系统标记为按流量计费":"；系统未标记为按流量计费");
        }
        if(data.has("wifi_enabled"))text.append(data.optBoolean("wifi_enabled")?"。Wi-Fi 开关已开启":"。Wi-Fi 开关已关闭");
        if(data.has("wifi_signal_level"))text.append("；Wi-Fi 信号 ").append(data.optInt("wifi_signal_level")).append("/4");
        if(data.has("wifi_rssi_dbm"))text.append("（").append(data.optInt("wifi_rssi_dbm")).append(" dBm）");
        if(data.has("wifi_link_mbps"))text.append("；链路协商速率 ").append(data.optInt("wifi_link_mbps")).append(" Mbps，并非实测网速");
        return text.append("。未读取 Wi-Fi 名称、密码或位置。").toString();
    }
    static String powerAnswer(JSONObject data){
        String saver=!data.has("power_saver")?"未知":data.optBoolean("power_saver")?"开启":"关闭";
        String display=!data.has("screen_interactive")?"未知":data.optBoolean("screen_interactive")?"可交互":"不可交互";
        int heat=data.optInt("thermal_status",-1);
        String[] levels={"正常","轻度","中度","重度","严重","紧急","关机级别"};
        return "省电模式："+saver+"；屏幕交互状态："+display+"；系统热状态："+(heat>=0&&heat<levels.length?levels[heat]:"未知")+"。"
            +(data.has("battery_temperature_c")?"电池温度："+data.optDouble("battery_temperature_c")+"℃（不是 CPU 温度）。":"")
            +(data.has("charging_source")?"电源连接："+data.optString("charging_source")+"。":"");
    }
    static String audioAnswer(JSONObject data){
        int mode=data.optInt("ringer_mode",-1);
        String name=mode==0?"静音":mode==1?"振动":mode==2?"响铃":"未知";
        return "铃声模式："+name+"；媒体音量："+volume(data,"media_volume")+"；铃声音量："+volume(data,"ring_volume")+"。";
    }
    private static String volume(JSONObject data,String key){return data.has(key)&&data.has(key+"_max")?data.optInt(key)+"/"+data.optInt(key+"_max"):"未知";}
}

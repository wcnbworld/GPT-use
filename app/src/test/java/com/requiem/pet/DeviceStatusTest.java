package com.requiem.pet;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class DeviceStatusTest {
    @Test public void enabledWifiDoesNotPretendInternetIsConnected(){
        String answer=DeviceStatus.networkAnswer(JsonData.object("network_active",false,"wifi_enabled",true));
        assertTrue(answer.contains("没有默认网络连接"));assertTrue(answer.contains("开关已开启"));
        assertFalse(answer.contains("已确认可访问互联网"));assertFalse(answer.contains("信号 0/4"));
    }
    @Test public void distinguishesCellularMeteringFromWifiAndActualSpeed(){
        String cell=DeviceStatus.networkAnswer(JsonData.object("network_active",true,"network_type","移动网络","network_validated",true,"network_metered",true,"wifi_enabled",false));
        assertTrue(cell.contains("移动网络"));assertTrue(cell.contains("系统标记为按流量计费"));assertTrue(cell.contains("开关已关闭"));
        String wifi=DeviceStatus.networkAnswer(JsonData.object("network_active",true,"network_type","Wi-Fi","network_validated",false,"wifi_signal_level",3,"wifi_rssi_dbm",-65,"wifi_link_mbps",433));
        assertTrue(wifi.contains("尚未确认互联网可用"));assertTrue(wifi.contains("3/4"));assertTrue(wifi.contains("-65 dBm"));assertTrue(wifi.contains("并非实测网速"));
    }
    @Test public void missingStatesStayUnknownAndIdentifiersAreNotIncluded(){
        JSONObject data=JsonData.object("ssid","private-router","bssid","private-mac","ip","private-ip","password","private-secret");
        String answer=DeviceStatus.networkAnswer(data);
        assertTrue(answer.contains("暂时无法读取"));assertFalse(answer.contains("private"));
        assertTrue(DeviceStatus.audioAnswer(data).contains("媒体音量：未知"));
        assertTrue(DeviceStatus.powerAnswer(data).contains("省电模式：未知"));
    }
    @Test public void systemHeatAndBatteryTemperatureAreDifferentFromCpu(){
        String answer=DeviceStatus.powerAnswer(JsonData.object("power_saver",true,"screen_interactive",true,"thermal_status",2,"battery_temperature_c",36.5,"charging_source","USB"));
        assertTrue(answer.contains("中度"));assertTrue(answer.contains("36.5℃"));assertTrue(answer.contains("不是 CPU 温度"));assertTrue(answer.contains("USB"));
        assertTrue(DeviceStatus.audioAnswer(JsonData.object("ringer_mode",1,"media_volume",3,"media_volume_max",15,"ring_volume",0,"ring_volume_max",7)).contains("振动；媒体音量：3/15"));
    }
    @Test public void captivePortalIsNotReportedAsWorkingInternet(){
        String answer=DeviceStatus.networkAnswer(JsonData.object("network_active",true,"network_type","Wi-Fi","network_captive_portal",true,"network_validated",false));
        assertTrue(answer.contains("网页登录认证"));assertFalse(answer.contains("已确认可访问互联网"));
    }
}

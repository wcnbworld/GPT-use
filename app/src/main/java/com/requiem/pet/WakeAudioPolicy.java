package com.requiem.pet;
import java.util.*;
/** Pure route decisions: output-only Bluetooth audio never counts as a microphone. */
final class WakeAudioPolicy {
    static final String AUTO="auto",PHONE="phone";
    static String input(String value){if(!AUTO.equals(value)&&!PHONE.equals(value))throw new IllegalArgumentException("唤醒收音选项无效");return value;}
    static boolean bluetooth(int type){return type==7||type==26;} // SCO / BLE_HEADSET, not A2DP or BLE_SPEAKER
    static boolean allowedMode(int mode,boolean owned){return mode==0||owned&&mode==3;}
    static final class Device {final int id,type;final boolean source;Device(int id,int type,boolean source){this.id=id;this.type=type;this.source=source;}}
    static int choose(List<Device> devices,int current){for(Device d:devices)if(!d.source&&bluetooth(d.type)&&d.id==current)return d.id;for(int type:new int[]{26,7})for(Device d:devices)if(!d.source&&d.type==type)return d.id;return -1;}
    static int frame(int rate){if(rate==16000)return 1600;if(rate==8000)return 800;throw new IllegalArgumentException("不支持的收音采样率");}
    static short[] modelPcm(short[] source,int rate,short[] converted){if(rate==16000)return source;if(rate!=8000||source.length<800||converted.length<1600)throw new IllegalArgumentException("收音数据无效");for(int i=0;i<800;i++){converted[i*2]=source[i];converted[i*2+1]=(short)(((int)source[i]+source[Math.min(i+1,799)])/2);}return converted;}
}

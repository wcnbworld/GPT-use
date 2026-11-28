package com.requiem.pet;
import android.content.*;
import android.media.*;
import android.os.*;
import java.util.*;
/** Serialized on the wake worker. All Bluetooth changes are bounded and released by this client. */
final class WakeAudioRoute implements AutoCloseable {
    private final AudioManager audio;
    private volatile boolean ownsMode,bluetooth;
    private volatile int generation;
    private boolean legacySco;private int target=-1;private AudioDeviceInfo preferred;
    private long started,nextPoll,retryAt,nextConfirm;private boolean confirmed;private boolean ready;private String setting="",failureMessage="";
    private volatile String status="音源尚未启动",actual="未收音";
    WakeAudioRoute(Context c,AudioManager a){audio=a;}
    boolean allowedMode(){return WakeAudioPolicy.allowedMode(audio.getMode(),ownsMode);}
    boolean bluetooth(){return bluetooth;}
    int generation(){return generation;}
    String status(){return status;}String actual(){return actual;}
    private boolean bluetoothInput(AudioDeviceInfo d){return d!=null&&d.isSource()&&WakeAudioPolicy.bluetooth(d.getType());}
    private AudioDeviceInfo input(int type){for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_INPUTS))if(d.getType()==type)return d;return null;}
    private AudioDeviceInfo communication(){
        if(Build.VERSION.SDK_INT<31)return null;List<AudioDeviceInfo> devices=audio.getAvailableCommunicationDevices();List<WakeAudioPolicy.Device> choices=new ArrayList<>();for(AudioDeviceInfo d:devices)choices.add(new WakeAudioPolicy.Device(d.getId(),d.getType(),d.isSource()));int id=WakeAudioPolicy.choose(choices,target);for(AudioDeviceInfo d:devices)if(d.getId()==id)return d;return null;
    }
    private AudioDeviceInfo legacyDevice(){for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_INPUTS|AudioManager.GET_DEVICES_OUTPUTS))if(d.getType()==AudioDeviceInfo.TYPE_BLUETOOTH_SCO)return d;return null;}
    boolean prepare(String option,long now){
        if(!option.equals(setting)){close();setting=option;retryAt=0;nextPoll=0;}
        if(now<nextPoll)return ready;nextPoll=now+250;
        if(!allowedMode()){status="通话或其他语音应用正在使用音频，暂停唤醒";return false;}
        try{
            AudioDeviceInfo candidate=null;
            if(WakeAudioPolicy.AUTO.equals(option)&&now>=retryAt){candidate=Build.VERSION.SDK_INT>=31?communication():legacyDevice();}
            if(candidate==null){
                if(bluetooth)release();preferred=WakeAudioPolicy.PHONE.equals(option)?input(AudioDeviceInfo.TYPE_BUILTIN_MIC):null;ready=true;nextPoll=now+1000;
                status=now<retryAt?failureMessage+"，暂用手机/系统麦克风，稍后重试":"手机/系统麦克风等待唤醒";return true;
            }
            if(!bluetooth||Build.VERSION.SDK_INT>=31&&target!=candidate.getId()){
                release();target=candidate.getId();bluetooth=true;started=now;ready=false;actual="正在连接蓝牙耳机麦克风";
                if(audio.getMode()!=AudioManager.MODE_NORMAL){release();status="其他应用正在使用通话音频，暂停连接";return false;}
                ownsMode=true;audio.setMode(AudioManager.MODE_IN_COMMUNICATION);
                if(Build.VERSION.SDK_INT>=31){if(!audio.setCommunicationDevice(candidate)){failed(now,"系统未接受蓝牙收音请求");return false;}}
                else{if(!audio.isBluetoothScoAvailableOffCall()){failed(now,"设备不支持蓝牙通话收音");return false;}legacySco=true;audio.startBluetoothSco();}
            }
            boolean connected;
            if(Build.VERSION.SDK_INT>=31){AudioDeviceInfo selected=audio.getCommunicationDevice();connected=selected!=null&&selected.getId()==target;}
            else{connected=audio.isBluetoothScoOn();}
            if(!connected){if(now-started>=8000)failed(now,"蓝牙通话音频连接超时");else status="正在连接蓝牙耳机麦克风…";return false;}
            preferred=input(Build.VERSION.SDK_INT>=31&&candidate.getType()==AudioDeviceInfo.TYPE_BLE_HEADSET?AudioDeviceInfo.TYPE_BLE_HEADSET:AudioDeviceInfo.TYPE_BLUETOOTH_SCO);
            ready=true;nextPoll=now+1000;status=confirmed?"蓝牙耳机麦克风收音已就绪":"蓝牙通话音频已选择，正在确认实际收音";return true;
        }catch(SecurityException denied){failed(now,"系统未允许选择蓝牙音频");return false;}
        catch(RuntimeException unavailable){failed(now,"蓝牙收音暂不可用");return false;}
    }
    int source(){return bluetooth?MediaRecorder.AudioSource.VOICE_COMMUNICATION:MediaRecorder.AudioSource.VOICE_RECOGNITION;}
    AudioDeviceInfo preferred(){return preferred;}
    void recorderOpened(){nextConfirm=0;confirmed=false;}
    boolean confirm(AudioRecord record,long opened,long now){
        if(now<nextConfirm)return confirmed;nextConfirm=now+(confirmed?500:100);confirmed=false;
        AudioDeviceInfo routed=record.getRoutedDevice();
        if(bluetooth&&!bluetoothInput(routed)){if(now-started>=8000)failed(now,"实际录音未切到蓝牙麦克风");else status="正在等待蓝牙麦克风实际接通…";return false;}
        if(routed==null){actual="系统音源尚未确认";confirmed=!bluetooth;return confirmed;}
        if(WakeAudioPolicy.PHONE.equals(setting)&&routed.getType()!=AudioDeviceInfo.TYPE_BUILTIN_MIC){actual="系统没有切换到手机麦克风";status=actual;return false;}
        actual=bluetoothInput(routed)?"蓝牙耳机麦克风":routed.getType()==AudioDeviceInfo.TYPE_BUILTIN_MIC?"手机麦克风":routed.getType()==AudioDeviceInfo.TYPE_WIRED_HEADSET?"有线耳机麦克风":routed.getType()==AudioDeviceInfo.TYPE_USB_HEADSET||routed.getType()==AudioDeviceInfo.TYPE_USB_DEVICE?"USB麦克风":"系统选择的麦克风";
        confirmed=true;if(bluetooth)status="蓝牙耳机麦克风收音已就绪";return true;
    }
    void failed(long now,String why){release();failureMessage=why;retryAt=now+60000;nextPoll=0;status=why+"，暂用手机/系统麦克风，60秒后重试";actual="蓝牙收音未就绪";}
    private void release(){
        generation++;nextConfirm=0;confirmed=false;boolean mode=ownsMode,sco=legacySco,selected=bluetooth;ownsMode=false;legacySco=false;bluetooth=false;target=-1;preferred=null;ready=false;
        // Clear only this client's request. Never force speakerphone or change other apps' device selections.
        if(selected&&Build.VERSION.SDK_INT>=31)try{audio.clearCommunicationDevice();}catch(RuntimeException ignored){}
        if(sco)try{audio.stopBluetoothSco();}catch(RuntimeException ignored){}
        if(mode)try{audio.setMode(AudioManager.MODE_NORMAL);}catch(RuntimeException ignored){}
    }
    @Override public void close(){release();actual="未收音";nextPoll=0;}
}

package com.requiem.pet;
/** Permission/session availability is separate from the presence of a previously encoded frame. */
final class ScreenAttachmentPolicy {
    static String selectionReason(boolean unlocked,boolean outside,boolean auth,boolean vision){
        if(outside)return "看看外面显示中，暂停读取手机屏幕；退出取景页面后恢复";
        if(auth)return "Google 登录授权期间暂停附图，请完成或取消授权";
        if(!unlocked)return "锁屏时暂停读取手机画面";
        if(!vision)return "请在当前模式使用的接口中开启并保存图片输入支持";
        return "";
    }
    static String reason(boolean shared,boolean unlocked,boolean outside,boolean auth,boolean vision){
        String blocked=selectionReason(unlocked,outside,auth,vision);
        return !blocked.isEmpty()?blocked:!shared?"勾选后完成系统画面共享授权；发送时获取当前屏幕画面":"";
    }
}

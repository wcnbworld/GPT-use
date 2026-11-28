package com.requiem.pet;

import java.util.regex.*;

/** Deterministic, single-request settings navigation. Never parses model answers. */
final class PhoneSettingsRequest {
    final String page,appName,title;
    private PhoneSettingsRequest(String page,String appName,String title){this.page=page;this.appName=appName;this.title=title;}
    private static final String[][] PAGES={
        {"系统设置|手机设置|设置","system","系统设置"},
        {"蓝牙(?:设置)?","bluetooth","蓝牙设置"},
        {"(?i:wi[ -]?fi|wlan)(?:设置)?|无线网络(?:设置)?","wifi","Wi-Fi设置"},
        {"声音(?:设置)?|音量设置|铃声设置|声音与振动(?:设置)?","sound","声音设置"},
        {"显示设置|亮度(?:设置)?|屏幕亮度(?:设置)?|屏幕设置|自动亮度(?:设置)?|自动旋转(?:设置)?|屏幕旋转(?:设置)?|屏幕休眠(?:设置|时间)?|自动锁屏(?:设置|时间)?","display","屏幕显示设置"},
        {"定位(?:设置)?|位置设置|位置服务(?:设置)?","location","定位设置"},
        {"(?:系统)?通知(?:设置|管理)|通知和状态栏(?:设置)?","notifications","系统通知设置"},
        {"应用管理|应用设置|应用权限(?:设置|管理)?|权限管理|权限设置","apps","应用管理"},
        {"省电(?:设置|模式)?|电池设置|电量设置","battery","电池与省电设置"},
        {"勿扰(?:设置|模式)?|免打扰(?:设置|模式)?","dnd","勿扰模式设置"},
        {"存储(?:设置|空间)?|储存(?:设置|空间)?","storage","存储设置"},
        {"日期(?:和时间|与时间)?设置|时间设置|时区设置|日期和时间|日期与时间","datetime","日期和时间设置"},
        {"输入法(?:设置|管理)?|键盘设置","keyboard","输入法设置"},
        {"语言(?:设置)?|语言和输入法","language","语言设置"},
        {"安全(?:设置)?|锁屏(?:设置)?|密码设置|指纹设置","security","安全与锁屏设置"},
        {"无障碍(?:设置|权限)?|辅助功能(?:设置)?","accessibility","无障碍设置"},
        {"默认应用(?:设置)?|默认助手(?:设置)?|默认助理(?:设置)?|数字助理(?:设置)?","default_apps","默认应用设置"},
        {"悬浮窗(?:设置|权限)?|显示在其他应用上层(?:设置|权限)?","overlay","悬浮窗权限设置"},
        {"使用情况访问(?:权限|设置)?|使用记录访问(?:权限|设置)?","usage_access","使用情况访问权限"},
        {"通知使用权(?:限)?|通知读取(?:权限|设置)?|通知访问(?:权限|设置)?","notification_access","通知使用权设置"},
        {"修改系统设置(?:权限)?","write_settings","修改系统设置权限"},
        {"网络设置|无线和网络(?:设置)?","wireless","无线与网络设置"},
        {"移动网络(?:设置)?|数据漫游(?:设置)?|移动数据(?:设置)?|流量设置","mobile","移动网络设置"},
        {"流量使用(?:设置|情况)?|数据使用(?:设置|情况)?","data_usage","流量使用设置"},
        {"热点(?:设置)?|个人热点(?:设置)?|网络共享(?:设置)?","hotspot","热点与网络共享设置"},
        {"(?i:vpn)(?:设置)?","vpn","VPN设置"},
        {"电池优化(?:设置)?|后台省电(?:设置)?","battery_optimization","电池优化设置"}
    };
    static PhoneSettingsRequest parse(String raw){
        if(raw==null||raw.length()>120)return null;
        String q=raw.trim();
        if(q.matches("(?s).*([?？]|怎么|如何|为什么|是什么|有什么|能不能|是否|如果|假如|不要|然后|并且|接着|之后|顺便|同时).*"))return null;
        String action="(?:打开|进入|前往|跳转到|转到|带我去|调整|设置|管理|修改)";
        Matcher command=Pattern.compile("^"+action+"(?:一下)?(.+?)(?:页面|页)?$").matcher(q);
        if(command.matches()){
            String subject=command.group(1).trim();
            for(String[] page:PAGES)if(subject.matches(page[0]))return new PhoneSettingsRequest(page[1],"",page[2]);
            PhoneSettingsRequest app=application(subject);if(app!=null)return app;
        }
        // Named app: requesting an on/off state opens its exact setting, never grants it.
        Matcher give=Pattern.compile("^(?:给|为|允许)(.{1,60}?)(?:的)?(?:开启|打开|开通|允许|关闭|取消|禁止|设置|开)(通知(?:权限)?|悬浮窗(?:权限)?|电池优化|后台运行(?:权限)?|自启动(?:权限)?|(?:相机|摄像头|麦克风|录音|定位|位置|日历|存储|照片|相册|文件|通讯录|电话|附近设备|蓝牙)?权限)$").matcher(q);
        if(give.matches())return application(give.group(1)+"的"+give.group(2));
        Matcher put=Pattern.compile("^把(.{1,60}?)(?:的)?(通知|悬浮窗|电池优化|后台运行|自启动)(?:权限)?(?:打开|开启|关闭|关掉|取消|设为不受限制|设为无限制)$").matcher(q);
        if(put.matches())return application(put.group(1)+"的"+put.group(2));
        Matcher toggle=Pattern.compile("^(?:开启|关闭|打开|关掉)(.{1,60}?)(?:的)?(通知(?:权限)?|悬浮窗(?:权限)?|后台运行|自启动)$").matcher(q);
        if(toggle.matches())return application(toggle.group(1)+"的"+toggle.group(2));
        Matcher background=Pattern.compile("^允许(.{1,60}?)(?:在)?后台运行$").matcher(q);
        if(background.matches())return application(background.group(1)+"的后台运行");
        if(q.matches("(?:调整|设置|修改)(?:屏幕)?(?:亮度|休眠时间|自动锁屏时间)(?:为|到)?[0-9一二三四五六七八九十百]+(?:%|％|秒|分钟)?"))return new PhoneSettingsRequest("display","","屏幕显示设置");
        if(q.matches("(?:开启|关闭|打开|关掉)(?:蓝牙|(?i:wi[ -]?fi|wlan)|无线网络|定位|勿扰模式|免打扰模式|省电模式|个人热点|热点)")){
            String name=q.replaceFirst("^(开启|关闭|打开|关掉)","");
            for(String[] page:PAGES)if(name.matches(page[0]))return new PhoneSettingsRequest(page[1],"",page[2]);
        }
        if(q.matches("(?:把)?(?:屏幕)?(?:亮度|自动亮度|自动旋转|休眠时间|自动锁屏时间)(?:设置为|设为|调到|调成|调整为|改为|设置成|设成|设置)?(?:[0-9一二三四五六七八九十百]+(?:%|％|秒|分钟)?|开启|关闭)"))return new PhoneSettingsRequest("display","","屏幕显示设置");
        return null;
    }
    private static PhoneSettingsRequest application(String text){
        String[][] attributes={
            {"通知(?:设置|权限|管理)?","app_notifications","通知设置"},
            {"(?:相机|摄像头|麦克风|录音|定位|位置|日历|存储|照片|相册|文件|通讯录|电话|附近设备|蓝牙)?权限(?:设置|管理)?","app_info","权限入口"},
            {"应用信息|应用详情|详情页|信息|详情|应用设置","app_info","应用详情"},
            {"电池(?:设置|优化)?|后台运行(?:设置|权限)?|后台省电(?:设置)?|省电(?:设置|策略)?|自启动(?:设置|权限)?","app_battery","后台与电池设置"},
            {"悬浮窗(?:设置|权限)?|显示在其他应用上层(?:设置|权限)?","app_overlay","悬浮窗权限设置"},
            {"修改系统设置(?:权限)?","app_write_settings","修改系统设置权限"}
        };
        for(String[] attribute:attributes){Matcher m=Pattern.compile("^(.{1,60}?)(?:的)?(?:"+attribute[0]+")$").matcher(text);if(m.matches()){
            String app=m.group(1).trim();if(app.matches("系统|手机|所有|全部|应用"))return null;
            return new PhoneSettingsRequest(attribute[1],app,attribute[2]);
        }}return null;
    }
}

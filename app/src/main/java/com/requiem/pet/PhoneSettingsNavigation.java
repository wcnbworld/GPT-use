package com.requiem.pet;

import java.util.*;

/** Ordered, allowlisted public settings intents with visible OEM fallbacks. */
final class PhoneSettingsNavigation {
    static final class Destination {
        final String action,uriPackage,extraPackage,title;
        Destination(String action,String uriPackage,String extraPackage,String title){this.action=action;this.uriPackage=uriPackage;this.extraPackage=extraPackage;this.title=title;}
    }
    private static Destination general(String action,String title){return new Destination("android.settings."+action,"","",title);}
    private static Destination details(String pkg){return new Destination("android.settings.APPLICATION_DETAILS_SETTINGS",pkg,"","应用详情");}
    static List<Destination> destinations(String page,String pkg){
        List<Destination> result=new ArrayList<>();
        if(page.startsWith("app_")){
            if(pkg==null||!pkg.matches("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+"))throw new IllegalArgumentException("请指定已安装的应用");
            switch(page){
                case "app_notifications":result.add(new Destination("android.settings.APP_NOTIFICATION_SETTINGS","",pkg,"通知设置"));break;
                case "app_overlay":result.add(new Destination("android.settings.action.MANAGE_OVERLAY_PERMISSION",pkg,"","悬浮窗权限设置"));break;
                case "app_write_settings":result.add(new Destination("android.settings.action.MANAGE_WRITE_SETTINGS",pkg,"","修改系统设置权限"));break;
                case "app_battery":result.add(new Destination("android.settings.APP_BATTERY_SETTINGS",pkg,pkg,"后台与电池设置"));break;
                case "app_info":break;
                default:throw new IllegalArgumentException("尚未接入该设置入口");
            }
            result.add(details(pkg));
        }else{
            String action,title;
            switch(page){
                case "system":action="SETTINGS";title="系统设置";break;
                case "bluetooth":action="BLUETOOTH_SETTINGS";title="蓝牙设置";break;
                case "wifi":action="WIFI_SETTINGS";title="Wi-Fi设置";break;
                case "sound":action="SOUND_SETTINGS";title="声音设置";break;
                case "display":action="DISPLAY_SETTINGS";title="屏幕显示设置";break;
                case "location":action="LOCATION_SOURCE_SETTINGS";title="定位设置";break;
                case "notifications":action="ALL_APPS_NOTIFICATION_SETTINGS";title="系统通知设置";break;
                case "apps":action="APPLICATION_SETTINGS";title="应用管理";break;
                case "battery":action="BATTERY_SAVER_SETTINGS";title="电池与省电设置";break;
                case "dnd":action="ZEN_MODE_SETTINGS";title="勿扰模式设置";break;
                case "storage":action="INTERNAL_STORAGE_SETTINGS";title="存储设置";break;
                case "datetime":action="DATE_SETTINGS";title="日期和时间设置";break;
                case "keyboard":action="INPUT_METHOD_SETTINGS";title="输入法设置";break;
                case "language":action="LOCALE_SETTINGS";title="语言设置";break;
                case "security":action="SECURITY_SETTINGS";title="安全与锁屏设置";break;
                case "accessibility":action="ACCESSIBILITY_SETTINGS";title="无障碍设置";break;
                case "default_apps":action="MANAGE_DEFAULT_APPS_SETTINGS";title="默认应用设置";break;
                case "overlay":action="action.MANAGE_OVERLAY_PERMISSION";title="悬浮窗权限设置";break;
                case "usage_access":action="USAGE_ACCESS_SETTINGS";title="使用情况访问权限";break;
                case "notification_access":action="ACTION_NOTIFICATION_LISTENER_SETTINGS";title="通知使用权设置";break;
                case "write_settings":action="action.MANAGE_WRITE_SETTINGS";title="修改系统设置权限";break;
                case "wireless":action="WIRELESS_SETTINGS";title="无线与网络设置";break;
                case "mobile":action="DATA_ROAMING_SETTINGS";title="移动网络设置";break;
                case "data_usage":action="DATA_USAGE_SETTINGS";title="流量使用设置";break;
                case "hotspot":action="TETHER_SETTINGS";title="热点与网络共享设置";break;
                case "vpn":action="VPN_SETTINGS";title="VPN设置";break;
                case "battery_optimization":action="IGNORE_BATTERY_OPTIMIZATION_SETTINGS";title="电池优化设置";break;
                default:throw new IllegalArgumentException("尚未接入该设置入口");
            }
            result.add(general(action,title));
            if(page.equals("hotspot")||page.equals("mobile")||page.equals("vpn"))result.add(general("WIRELESS_SETTINGS","无线与网络设置"));
            if(page.equals("notifications"))result.add(general("APPLICATION_SETTINGS","应用管理"));
        }
        if(!page.equals("system"))result.add(general("SETTINGS","系统设置"));
        return result;
    }
}

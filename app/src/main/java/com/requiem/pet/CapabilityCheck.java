package com.requiem.pet;
import org.json.*;
/** Existing snapshots only; configuration is distinct from remote verification. */
final class CapabilityCheck {
    private static JSONObject object(JSONObject parent,String key){JSONObject value=parent.optJSONObject(key);return value==null?new JSONObject():value;}
    static JSONArray rows(JSONObject root,JSONObject tests){
        JSONArray rows=new JSONArray();JSONObject ai=object(root,"ai"),phone=object(root,"phoneControl"),calendar=object(root,"calendarAccess"),notification=object(root,"notificationForwarding");
        add(rows,"device","本机信息",tests.optString("device","日期、电量等由系统读取；点击可测试"));
        add(rows,"overlay","悬浮桌宠",!root.optBoolean("overlayPermission")?"未授权悬浮窗":root.optBoolean("overlayActive")?"已授权，桌宠运行中":"已授权，桌宠未开启");
        add(rows,"screen","屏幕画面",(!ai.optBoolean("screenActive")?"尚未开启画面读取":ai.optBoolean("screenReady")?"共享已开启且有可用画面；聊天需勾选附带画面":"共享已开启，等待可用画面")+(tests.has("screen")?"；最近检测："+tests.optString("screen"):""));
        add(rows,"phone","无障碍与应用识别",phone.optBoolean("enabled")?"服务已连接；前台识别仍以本轮窗口为准":phone.optBoolean("authorized")?"系统已授权，但服务尚未连接":"尚未开启无障碍服务");
        add(rows,"calendar","个人日历",calendar.optString("status","尚未启用")+"；"+calendar.optString("testResult","尚未测试读取"));
        add(rows,"daily","日常接口",!object(ai,"config").optBoolean("hasKey")?"尚未保存 API Key":tests.optString("daily","已配置，尚未实测；点击测试仅发送测试文字"));
        add(rows,"watch","一起看接口",!object(ai,"watchConfig").optBoolean("hasKey")?"尚未保存 API Key":tests.optString("watch","已配置，尚未实测；文本测试不验证图片能力"));
        JSONObject search=object(ai,"search");add(rows,"search","联网搜索",!search.optBoolean("enabled")?"搜索已关闭":search.optString("status","搜索已开启，实际权限须通过检索验证"));
        add(rows,"notification","通知转告",notification.optString("status","尚未开启"));return rows;
    }
    private static void add(JSONArray rows,String id,String title,String status){rows.put(JsonData.object("id",id,"title",title,"status",status));}
}

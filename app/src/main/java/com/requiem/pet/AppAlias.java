package com.requiem.pet;

import java.text.Normalizer;
import java.util.*;

/** Installed candidates only. No substring/fuzzy match and no guessed package launch. */
final class AppAlias {
    static class Entry {
        final String label,packageName;
        Entry(String label,String packageName){this.label=label;this.packageName=packageName;}
    }
    private static final String[][] GROUPS={
        {"b站|bilibili|bili|哔哩哔哩|小破站","tv.danmaku.bili|com.bilibili.app.blue|tv.danmaku.bilibilihd|com.bilibili.app.in"},
        {"微信|wechat","com.tencent.mm"},
        {"支付宝|alipay","com.eg.android.AlipayGphone"},
        {"淘宝|taobao","com.taobao.taobao"},
        {"山姆|山姆会员|山姆会员店|samsclub|sam'sclub","cn.samsclub.app|com.samsclub.app"},
        {"美团|meituan","com.sankuai.meituan"},
        {"美团外卖","com.sankuai.meituan.takeoutnew"},
        {"饿了么|eleme","me.ele"},
        {"京东|jd","com.jingdong.app.mall"},
        {"拼多多|pdd","com.xunmeng.pinduoduo"},
        {"小红书|rednote|xiaohongshu","com.xingin.xhs"},
        {"抖音|douyin","com.ss.android.ugc.aweme"},
        {"快手|kuaishou","com.smile.gifmaker"},
        {"高德|高德地图|amap","com.autonavi.minimap"},
        {"百度地图|baidumap","com.baidu.BaiduMap"},
        {"qq","com.tencent.mobileqq"},
        {"网易云|网易云音乐|cloudmusic","com.netease.cloudmusic"},
        {"qq音乐|qqmusic","com.tencent.qqmusic"},
        {"腾讯视频","com.tencent.qqlive"},
        {"爱奇艺|iqiyi","com.qiyi.video"},
        {"gmail|谷歌邮箱","com.google.android.gm"},
        {"chrome|谷歌浏览器","com.android.chrome"},
        {"googledrive|谷歌云盘|谷歌云端硬盘","com.google.android.apps.docs"}
    };
    static String normalized(String value){return Normalizer.normalize(value==null?"":value,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("[\\s\\p{Z}·_-]","");}
    static boolean self(String query){return normalized(query).matches("桌宠|桌宠软件|本软件|本应用|这个助手|你|你自己|自己");}
    static <T extends Entry> List<T> matches(List<T> installed,String query){
        String key=normalized(query);List<T> result=new ArrayList<>();if(key.isEmpty())return result;
        // An explicitly supplied package selects exactly that installed package.
        for(T app:installed)if(app.packageName.equalsIgnoreCase(query.trim()))result.add(app);
        if(!result.isEmpty())return result;
        Set<String> labels=new HashSet<>(),packages=new HashSet<>();labels.add(key);
        for(String[] group:GROUPS){Set<String> names=new HashSet<>();for(String name:group[0].split("\\|"))names.add(normalized(name));if(names.contains(key)){labels.addAll(names);packages.addAll(Arrays.asList(group[1].split("\\|")));}}
        Set<String> seen=new HashSet<>();
        for(T app:installed)if((labels.contains(normalized(app.label))||packages.contains(app.packageName))&&seen.add(app.packageName))result.add(app);
        return result;
    }
}

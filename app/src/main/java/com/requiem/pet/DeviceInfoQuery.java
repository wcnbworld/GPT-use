package com.requiem.pet;
import java.util.*;

/** Local facts only for unambiguous questions; requests for advice still reach the chat model. */
final class DeviceInfoQuery {
    enum Kind { NONE,APP,DEVICE,SYSTEM,BATTERY,SCREEN,TIME,CALENDAR,STORAGE,MEMORY,NETWORK,POWER,AUDIO,ALL }
    static Kind kind(String raw){
        String q=raw==null?"":raw.replaceAll("[\\s\\p{Punct}，。？！：；、]","");
        q=q.toLowerCase(Locale.ROOT);
        q=q.replaceFirst("^(?:(?:请问|请|麻烦你|麻烦|告诉我|帮我查一下|帮我查询|查一下|查看|帮我|你能告诉我|我想知道))+","").replaceFirst("(吗|呢|呀|啊)$","");
        if(in(q,"你是什么版本","你现在是什么版本","你目前是什么版本","现在是什么版本","你的版本号是多少","你的版本号","当前版本号","当前版本","桌宠版本","桌宠软件版本","桌宠是什么版本","桌宠软件是什么版本","软件版本号","软件版本是多少","你是哪个版本","你是几版本","app版本"))return Kind.APP;
        if(in(q,"我的手机是什么型号","我手机是什么型号","手机是什么型号","手机型号","手机型号是什么","我的手机型号","我的手机品牌","手机品牌","手机品牌是什么","我用的什么手机","我用的是什么手机"))return Kind.DEVICE;
        if(in(q,"安卓版本","系统版本","手机系统版本","我的安卓版本","我的系统版本","我的手机系统版本","我的手机是什么系统","手机系统是什么","安卓版本是多少","系统版本是多少","安卓版本是什么"))return Kind.SYSTEM;
        if(in(q,"电量","当前电量","剩余电量","手机电量","我的手机还有多少电","手机还有多少电","我手机还有多少电","还有多少电","电量还剩多少","现在电量多少","电量是多少","在充电","手机在充电","在充电吗","手机在充电吗","充电状态","现在还有多少电","现在还剩多少电","手机电池还有多少电","电池还有多少电","剩多少电","电量还有多少","手机电量还有多少","手机剩余电量是多少","当前手机电量","现在手机电量","电池电量","手机电池电量"))return Kind.BATTERY;
        if(in(q,"屏幕分辨率","手机屏幕分辨率","屏幕分辨率是多少","屏幕方向","现在是横屏还是竖屏","现在是竖屏还是横屏"))return Kind.SCREEN;
        if(in(q,"现在几点","现在几点了","几点了","今天几号","今天几月几号","今天星期几","当前时间","现在的时间","手机时区","当前时区","日期","今天日期","当前日期","现在日期","今天是什么日期","今天的日期","手机日期","手机日历日期","日历日期","今天是多少号","今天是几号","今天是几月几号","今天是星期几","今天周几","今天是周几","现在是几月几号","现在几点钟","现在是几点","现在是几点钟","今天几月几日","公历日期","阳历日期","今天公历几号","今天阳历几号","今天的公历日期","公历几月几日"))return Kind.TIME;
        if(in(q,"日历","看看日历","看日历","看一下日历","今天的日历","今天日历","当前日历","看看今天的日历","农历","农历日期","阴历","阴历日期","今天农历几号","今天农历多少","今天农历多少号","今天阴历几号","今天阴历多少","农历几月几日","今天是农历几月几日","今天是农历多少","今天是什么日子"))return Kind.CALENDAR;
        if(in(q,"剩余空间","剩余存储空间","手机剩余空间","手机还有多少空间","我的手机还有多少空间","还剩多少存储空间","存储空间还有多少"))return Kind.STORAGE;
        if(in(q,"手机内存","手机运行内存","手机有多少内存","我的手机有多少内存","手机内存多大","剩余运行内存","还剩多少运行内存"))return Kind.MEMORY;
        if(in(q,"wifi","wifi情况","wifi状态","wifi信号","wifi信号怎么样","wifi开了吗","wifi开了","现在连着wifi","现在连着wifi吗","现在连接wifi","网络","网络情况","网络状态","当前网络","当前网络状态","现在是什么网络","现在用什么网络","现在用的是wifi还是流量","有没有联网","网络通了吗","网络通了","当前wifi名称","wifi名称","wifi名字","连接的wifi叫什么"))return Kind.NETWORK;
        if(in(q,"省电模式","省电模式开了吗","省电模式开了","手机省电模式","系统热状态","手机发热情况","手机温度","电池温度","电池多少度","手机是不是过热","屏幕亮着","手机电源状态","电源状态"))return Kind.POWER;
        if(in(q,"音量","手机音量","媒体音量","铃声音量","铃声模式","手机静音了","手机静音了吗","现在是静音","现在是静音吗","声音状态","手机声音状态"))return Kind.AUDIO;
        if(in(q,"手机信息","设备信息","我的手机信息","本机信息","本机设备信息","手机基本信息","这台手机的基本信息"))return Kind.ALL;
        List<Kind> natural=naturalKinds(raw);
        return natural.size()==1?natural.get(0):Kind.NONE;
    }
    static List<Kind> directKinds(String raw){
        Kind exact=kind(raw);
        return exact!=Kind.NONE?Collections.singletonList(exact):naturalKinds(raw);
    }
    private static List<Kind> naturalKinds(String raw){
        String q=raw==null?"":raw.toLowerCase(Locale.ROOT).replaceAll("[\\s\\p{Punct}，。？！：；、]","");
        if(CalendarFacts.publicQuery(raw)||q.matches("(?s).*(cpu|gpu|处理器温度|新闻|天气|政策|票价|汇率).*"))return Collections.emptyList();
        // Keep advice, commands, historical/future facts and public research out of direct receipts.
        if(q.isEmpty()||q.matches("(?s).*(搜索|搜一下|联网查|上网查|最新|升级|更新|发布|上市|下一版|清理|删除|清空|安装|下载|调大|调小|提高|降低|启动|停止|设定|够用|够不够|还能用多久|还能撑|续航|明天|后天|昨天|明年|去年|下周|上周|之前|以前|刚才|预测|预计|如果|假如|为什么|为何|怎么|如何|适合|推荐|原因|建议|设置|打开|关闭|调高|调低|提醒|对比|比较|哪些|有哪些|哪款|多少钱|价格|评测|定义|原理|正常|范围).*"))return Collections.emptyList();
        if(!q.matches("(?s).*(多少|几号|几点|星期几|什么型号|什么品牌|什么系统|什么版本|型号|品牌|版本号|状态|情况|剩余|剩下|电量|充电|音量|静音|省电|分辨率|横屏|竖屏|温度|内存|存储|信号|能.*[看读获查判]|可以.*[看读获查判]|看不了|读不了).*"))return Collections.emptyList();
        EnumSet<Kind> kinds=EnumSet.noneOf(Kind.class);
        if(q.matches("(?s).*(桌宠.*版本|软件版本|app版本|你.*(?:版本|版本号)).*"))kinds.add(Kind.APP);
        if(q.matches("(?s).*(手机|本机|设备).*(型号|品牌).*"))kinds.add(Kind.DEVICE);
        if(q.matches("(?s).*(安卓版本|android版本|系统版本|手机.*什么系统).*"))kinds.add(Kind.SYSTEM);
        if(q.matches("(?s).*(电量|剩多少电|剩下多少电|还有多少电|充电).*"))kinds.add(Kind.BATTERY);
        if(q.matches("(?s).*(屏幕分辨率|屏幕方向|横屏|竖屏).*"))kinds.add(Kind.SCREEN);
        if(q.matches("(?s).*(手机日期|当前日期|今天.*(?:日期|几号|星期几)|现在几点|当前时间|手机时区).*"))kinds.add(Kind.TIME);
        if(q.matches("(?s).*(存储|手机.*空间|本机.*空间).*"))kinds.add(Kind.STORAGE);
        if(q.matches("(?s).*(手机.*内存|运行内存).*"))kinds.add(Kind.MEMORY);
        if(q.matches("(?s).*(wifi|无线网络|网络状态|网络情况|网络信号|手机.*网络).*"))kinds.add(Kind.NETWORK);
        if(q.matches("(?s).*(省电|电池.*温度|手机.*温度|手机.*多少度|电池.*多少度|发热|过热|热状态).*"))kinds.add(Kind.POWER);
        if(q.matches("(?s).*(音量|静音|铃声模式).*"))kinds.add(Kind.AUDIO);
        return new ArrayList<>(kinds);
    }
    private static boolean in(String q,String... values){return Arrays.asList(values).contains(q);}
    static boolean relevant(String raw){return raw!=null&&raw.matches("(?is).*(版本|型号|品牌|安卓|android|电量|充电|电池|分辨率|屏幕方向|横屏|竖屏|时区|日期|日历|农历|阴历|节日|节气|调休|放假|星期|周几|几号|几月|几点|时间|多少电|存储|空间|内存|设备信息|手机信息|wifi|wi-fi|网络|联网状态|信号|省电|发热|温度|过热|音量|铃声|静音).*");}
}

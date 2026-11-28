package com.requiem.pet;

final class ChatLocationQuery {
    private static final String HERE="我附近|我周围|我这边|我这里|我这儿|这边|这里|这儿|附近|周边|周围|当前位置|当前地点";

    static boolean where(String prompt) {
        return prompt!=null&&clean(prompt).matches("^(?:我(?:现在|目前)?(?:在(?:哪里|哪儿|哪)|的位置(?:在(?:哪里|哪儿))?)|(?:获取|看看|查一下)?当前位置)[吗呢？?。！!]*$");
    }

    static boolean nearby(String prompt) {
        if(prompt==null||where(prompt))return false;
        String q=clean(prompt);
        if(q.matches("(?s).*(问题|区别|含义|设置|功能|代码|文档|聊天|语音|音色|照片|截图|画面|界面).*"))return false;
        return q.matches("(?s).*(?:"+HERE+").*(?:有什么|有哪些|有什么好|推荐|美食|餐厅|饭店|咖啡|景点|公园|商场|药店|超市|医院|酒店|停车|地铁|便利店|天气).*")
            ||q.matches("(?s).*(?:推荐|找|哪里有|有没有).*(?:"+HERE+").*");
    }

    private static String clean(String prompt) {
        return prompt.trim().replaceFirst("^(?:(?:请问|请|帮我|告诉我|给我|能不能|可以)[，,\\s]*)+","");
    }

    static String publicSearch(String area,String prompt) {
        String topic=clean(prompt).replaceAll(HERE,"").replaceFirst("^(?:查一下|查找|搜索|看看|有)","").trim();
        if(topic.matches("^(?:什么|什么东西|什么地方|什么好玩的|哪些|哪些地方)[？?。！!]*$"))
            topic="周边景点、餐饮和休闲场所";
        return area+" "+(topic.isEmpty()?"周边有什么":topic);
    }

    static String locality(String city,String district,String street) {
        StringBuilder value=new StringBuilder();
        for(String part:new String[]{city,district,street}){
            if(part==null||part.trim().isEmpty())continue;
            String name=part.trim().replaceAll("[\\r\\n]+"," ");
            if(value.indexOf(name)<0)value.append(name);
        }
        return value.toString();
    }
}

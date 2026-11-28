package com.requiem.pet;

import java.util.Locale;

/** Local intent grammar: accepts conversational requests but never drops unsupported qualifiers. */
final class PhotoQuery {
    static final String PORTRAIT="__portrait", ID_CARD="__id_card";
    final String label,chinese;final boolean supported;
    private PhotoQuery(String label,String chinese,boolean supported){this.label=label;this.chinese=chinese;this.supported=supported;}
    static PhotoQuery parse(String text){
        String s=text==null?"":text.trim().toLowerCase(Locale.ROOT).replaceAll("[\\s，,。！!？?]","");
        if(s.isEmpty()||s.matches(".*(怎么|如何|原理|能否|不要|别找|不找|删除|删掉|上传|分享|发送|移动|不想|不用).*"))return null;
        s=s.replaceFirst("^(请|帮我|麻烦|我想)?把(.+?)(找出来给我看看|找出来|找出|找一下)(吧)?$","找$2");
        if(s.matches(".*(照片|图片|相片|身份证)(在哪里|在哪儿|在哪)$"))s="找"+s.replaceFirst("(在哪里|在哪儿|在哪)$","");
        String request=stripLead(s);
        boolean command=request.matches("^(查找|搜索|搜搜|找找|寻找|筛选|找|搜|翻一下|翻翻|看看|看一下|看下|看|显示|调出|查看).*$");
        boolean question=s.contains("相册")&&request.matches("^(有没有|有|能找到).+$");
        if(!command&&!question)return null;
        if(!(s.matches(".*(照片|图片|相片|相册|人像|自拍|合照|合影|身份证).*")))return null;
        String rest=request
            .replaceAll("(在|从)?(手机)?相册(里|中)?","")
            .replaceAll("^(查找|搜索|搜搜|找找|寻找|筛选|找|搜|翻一下|翻翻|看看|看一下|看下|看|显示|调出|查看)(一下|一找|一搜|到|出)?","")
            .replaceAll("^(有没有|能找到)","")
            .replaceAll("(照片|图片|相片|有|的|一些|所有|全部|一下|一张|几张)","")
            .replaceAll("(给我看看|给我看|给我|看看|看一下|看下|吗|么|呢|吧)$","");
        String[][] terms={{"猫|猫咪|小猫|cat|cats","Cat","猫"},{"狗|狗狗|小狗|dog|dogs","Dog","狗"},{"鸟|小鸟|bird|birds","Bird","鸟"},{"花|花朵|鲜花|flower|flowers","Flower","花"},{"汽车|轿车|小汽车|car|cars","Car","汽车"},{"人像|人物|人脸|有人|人物照|自拍|自拍照|合照|合影|人",PORTRAIT,"人像（含人脸）"},{"身份证|居民身份证|身份证正面|身份证反面|身份证背面",ID_CARD,"身份证（疑似）"}};
        for(String[] term:terms)if(rest.matches(term[0]))return new PhotoQuery(term[1],term[2],true);
        if(request.matches("^(看看|看一下|看下|看|显示|查看).*$"))return null;
        return new PhotoQuery("","",false);
    }
    private static String stripLead(String s){
        String[] prefixes={"手机相册里","手机相册中","在相册里","从相册里","在相册中","从相册中","相册里面","相册里","相册中","在相册","从相册","手机相册","相册","可以帮我","能不能","能帮我","帮我","帮忙","麻烦","我想","想要","我要","给我","可以","请","能","先"};
        boolean changed=true;
        while(changed&&!s.isEmpty()){changed=false;for(String prefix:prefixes)if(s.startsWith(prefix)){s=s.substring(prefix.length());changed=true;break;}}
        return s;
    }
    static float score(String wanted,String actual,float confidence){return wanted.equalsIgnoreCase(actual)&&Float.isFinite(confidence)&&confidence>=0.60f&&confidence<=1f?confidence:0f;}
}

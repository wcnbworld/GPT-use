package com.requiem.pet;

import java.text.BreakIterator;
import java.util.Locale;

/** Speech drafts match chat bounds; avoid reading code blocks and raw URLs aloud. */
final class VoiceText {
    static final int MAX_SPOKEN_LENGTH=3900;
    private static final String CLOSING_MARKS="”’」』》）】〉\"')]";
    static String draft(String text){return clip(text==null?"":text.trim(),2000);}
    static String spoken(String text){
        if(text==null)return "";
        text=text.replaceAll("(?s)```.*?(?:```|$)","（代码内容请查看对话）")
            .replaceAll("!\\[([^\\]]*)\\]\\([^)]*\\)","$1")
            .replaceAll("\\[([^\\]]+)\\]\\([^)]*\\)","$1")
            .replaceAll("https?://\\S+","（链接请查看对话）")
            .replaceAll("(?m)^\\s*#{1,6}\\s+","").replaceAll("[*`_]","").trim();
        return clip(text,MAX_SPOKEN_LENGTH);
    }
    static int speechLimit(String text){return clip(text,MAX_SPOKEN_LENGTH).length();}
    static int stableSpeechEnd(String text,int start){
        int end=start,limit=speechLimit(text);
        if(text.trim().startsWith("{"))return end;
        for(int index=start;index<limit;index++){
            char c=text.charAt(index);
            // Markup and links can change how earlier characters read when the next chunk arrives.
            if(c=='`'||c=='['||c=='<'||text.regionMatches(true,index,"http",0,4))break;
            if("。！？!?\n".indexOf(c)>=0){
                end=consumeClosing(text,index+1,limit);
                index=end-1;
            }else if(c=='.'&&!isEllipsisDot(text,index)&&index+1<limit&&Character.isWhitespace(text.charAt(index+1))){
                end=consumeClosing(text,index+1,limit);
                index=end-1;
            }
        }
        return end;
    }
    static int offlineSectionEnd(String text,int start,int maxCodePoints){
        int limit=text.offsetByCodePoints(start,Math.min(maxCodePoints,text.codePointCount(start,text.length())));
        if(limit==text.length())return limit;
        for(int index=limit;index>start;index--){
            char c=text.charAt(index-1);
            if("。！？；!?;\n".indexOf(c)>=0){
                return consumeClosing(text,index,limit);
            }
        }
        for(int index=limit;index>start+(limit-start)/2;index--){
            char c=text.charAt(index-1);
            if("，、：,: ".indexOf(c)>=0&&!insideNumber(text,index-1,start))return index;
        }
        return limit;
    }
    static int naturalSpeechEnd(String text,int start,int maxCodePoints){
        int limit=text.offsetByCodePoints(start,Math.min(maxCodePoints,text.codePointCount(start,text.length())));
        if(limit==text.length())return limit;
        int earliest=text.offsetByCodePoints(start,maxCodePoints/2);
        for(int end=limit;end>earliest;end--){
            char punctuation=text.charAt(end-1);
            if("。！？!?；;\n".indexOf(punctuation)>=0
                || punctuation=='.'&&!isEllipsisDot(text,end-1)&&Character.isWhitespace(text.charAt(end))){
                return consumeClosing(text,end,limit);
            }
        }
        for(int end=limit;end>earliest;end--){
            char punctuation=text.charAt(end-1);
            if("，、：,:".indexOf(punctuation)<0)continue;
            if(!insideNumber(text,end-1,start))return end;
        }
        BreakIterator words=BreakIterator.getWordInstance(Locale.SIMPLIFIED_CHINESE);
        words.setText(text);
        if(words.isBoundary(limit))return limit;
        int boundary=words.preceding(limit);
        return boundary>earliest?boundary:limit;
    }
    private static int consumeClosing(String text,int pos,int limit){
        while(pos<limit&&CLOSING_MARKS.indexOf(text.charAt(pos))>=0)pos++;
        return pos;
    }
    private static boolean isEllipsisDot(String text,int pos){
        return (pos>0&&text.charAt(pos-1)=='.')||(pos+1<text.length()&&text.charAt(pos+1)=='.');
    }
    private static boolean insideNumber(String text,int pos,int start){
        return pos>start&&pos+1<text.length()&&Character.isDigit(text.charAt(pos-1))&&Character.isDigit(text.charAt(pos+1));
    }
    private static String clip(String text,int max){if(text.length()<=max)return text;int end=max;if(Character.isHighSurrogate(text.charAt(end-1)))end--;return text.substring(0,end);}
}

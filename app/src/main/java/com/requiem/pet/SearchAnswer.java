package com.requiem.pet;

import java.util.regex.*;

/** Only applied to searched prose; retain code, arrays and Markdown links. */
final class SearchAnswer {
    private static final Pattern TOKEN=Pattern.compile("(?s)```.*?```|`[^`\\n]*`|\\[(\\d{1,2})\\](?![(:])");
    static String clean(String text,int sourceCount){
        Matcher match=TOKEN.matcher(text);StringBuffer out=new StringBuffer();
        while(match.find()){
            String number=match.group(1);
            boolean citation=number!=null&&Integer.parseInt(number)>0&&Integer.parseInt(number)<=sourceCount;
            match.appendReplacement(out,Matcher.quoteReplacement(citation?"":match.group()));
        }
        match.appendTail(out);return out.toString().trim();
    }
}

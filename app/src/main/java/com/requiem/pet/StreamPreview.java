package com.requiem.pet;

/** Decode only the top-level reply string of an unfinished memory envelope. */
final class StreamPreview {
    static String text(String raw,boolean structured){
        if(!structured)return safeTail(raw);
        String s=raw.stripLeading();
        if(s.startsWith("```")){int line=s.indexOf('\n');if(line<0)return "";s=s.substring(line+1).stripLeading();}
        if(!s.startsWith("{"))return "";
        int depth=0;
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i);
            if(c=='{'||c=='['){depth++;continue;}
            if(c=='}'||c==']'){depth--;continue;}
            if(c!='"')continue;
            int end=stringEnd(s,i+1);if(end<0)return "";
            String key=s.substring(i+1,end);int after=end+1;
            while(after<s.length()&&Character.isWhitespace(s.charAt(after)))after++;
            if(depth==1&&key.equals("reply")&&after<s.length()&&s.charAt(after)==':'){
                after++;while(after<s.length()&&Character.isWhitespace(s.charAt(after)))after++;
                return after<s.length()&&s.charAt(after)=='"'?decode(s,after+1):"";
            }
            i=end;
        }
        return "";
    }
    private static int stringEnd(String s,int start){
        boolean escape=false;for(int i=start;i<s.length();i++){char c=s.charAt(i);if(escape){escape=false;continue;}if(c=='\\')escape=true;else if(c=='"')return i;}return -1;
    }
    private static String decode(String s,int start){
        StringBuilder out=new StringBuilder();
        for(int i=start;i<s.length();i++){
            char c=s.charAt(i);if(c=='"')break;
            if(c=='\\'){
                if(++i>=s.length())break;c=s.charAt(i);
                switch(c){
                    case 'n':out.append('\n');break;case 'r':out.append('\r');break;case 't':out.append('\t');break;
                    case 'b':case 'f':break;case '"':case '\\':case '/':out.append(c);break;
                    case 'u':if(i+4>=s.length())return safeTail(out.toString());try{out.append((char)Integer.parseInt(s.substring(i+1,i+5),16));i+=4;}catch(NumberFormatException invalid){return safeTail(out.toString());}break;
                    default:return safeTail(out.toString());
                }
            }else if(c>=32)out.append(c);
        }
        return safeTail(out.toString());
    }
    private static String safeTail(String s){return !s.isEmpty()&&Character.isHighSurrogate(s.charAt(s.length()-1))?s.substring(0,s.length()-1):s;}
}

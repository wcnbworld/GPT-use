package com.requiem.pet;
import java.util.regex.*;
/** Only article paragraphs are accepted; page navigation and related stories are excluded. */
final class NewsContent {
 static String clean(String html){
  String s=html.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>","").replaceAll("(?is)<[^>]+>"," ").replace("&nbsp;"," ").replace("&amp;","&").replace("&quot;","\"").replace("&lt;","<").replace("&gt;",">").replace("&#39;","'");
  Matcher m=Pattern.compile("&#(x[0-9a-fA-F]+|[0-9]+);").matcher(s);StringBuffer out=new StringBuffer();while(m.find()){try{String n=m.group(1);int code=n.startsWith("x")?Integer.parseInt(n.substring(1),16):Integer.parseInt(n);m.appendReplacement(out,Matcher.quoteReplacement(new String(Character.toChars(code))));}catch(Exception e){m.appendReplacement(out,"");}}m.appendTail(out);
  return out.toString().replaceAll("[\\s\\u3000]+"," ").trim();
 }
 static String article(String html){
  if(html.length()>1024*1024)return "";
  StringBuilder body=new StringBuilder();
  Matcher start=Pattern.compile("(?is)<div\\b[^>]*class=[\"']left_zw[\"'][^>]*>").matcher(html);
  if(start.find()){
   String section=html.substring(start.end());Matcher end=Pattern.compile("(?is)<div\\b[^>]*(?:adEditor|function_code_page)").matcher(section);if(end.find())section=section.substring(0,end.start());else {int stop=section.indexOf("</div>");if(stop>=0)section=section.substring(0,stop);}
   Matcher paragraphs=Pattern.compile("(?is)<p\\b[^>]*>(.*?)</p>").matcher(section);while(paragraphs.find())body.append(clean(paragraphs.group(1))).append(' ');
  }else{
   Matcher blocks=Pattern.compile("(?is)<div\\b[^>]*data-component=[\"']text-block[\"'][^>]*>(.*?)</div>").matcher(html);while(blocks.find())body.append(clean(blocks.group(1))).append(' ');
  }
  String result=body.toString().trim();return result.length()>12000?result.substring(0,12000):result;
 }
 static boolean substantive(String body,String title){return body!=null&&body.length()>=60&&!body.equals(title);}
 static String checkedSummary(String reply,String title){String s=reply.trim();if(s.codePointCount(0,s.length())<50||s.codePointCount(0,s.length())>100||s.equals(title))throw new IllegalArgumentException("新闻摘要须为50至100字，已略过");return s;}
}

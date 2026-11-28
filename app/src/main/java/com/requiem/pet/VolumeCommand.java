package com.requiem.pet;
import java.text.Normalizer;
import java.util.regex.*;
/** Explicit stream-volume requests; complaints/questions stay out of this parser. */
final class VolumeCommand {
 final String stream,mode;final double value;
 private static final String NOUN="((?:媒体(?:播放)?|音乐|视频|手机|系统|铃声|通知|闹钟)?(?:音量|声音)|铃声)";
 private static final String VERB="(?:设置为|设置成|设置到|设为|设成|设到|调到|调成|调至|调为|调整为|调整到|调节到)";
 VolumeCommand(String s,String m,double v){stream=s;mode=m;value=v;}
 private static String clean(String s){return Normalizer.normalize(s,Normalizer.Form.NFKC).replaceAll("\\s+","").replaceFirst("^再","").replace("的音量","音量").replace("的声音","声音");}
 static boolean requested(String text){String s=clean(text);return s.matches("^(?:把)?"+NOUN+"(?:调|调整|调节|设置|设为|设成|增|减|加).*" )||s.matches("^(?:调大|调高|调小|调低|提高|降低|增大|减小|增加|减少|设置|设定|调整|调节)(?:一点点|一点|一些|点)?"+NOUN+".*")||s.matches("^(?:把)?"+NOUN+"(?:大|高|小|低)(?:一点点|一点|一些|点|[一二两三四五六七八九十0-9]+格)$")||s.matches("^(?:关闭|静音)(?:媒体|音乐|视频)(?:音量|声音)?$");}
 static VolumeCommand parse(String text){
  String s=clean(text);Matcher m=Pattern.compile("^(?:把)?"+NOUN+VERB+"(.+)$").matcher(s);
  if(m.matches())return absolute(stream(m.group(1)),m.group(2));
  m=Pattern.compile("^(?:设置|设定|调整|调节)"+NOUN+"(?:为|到|成)(.+)$").matcher(s);if(m.matches())return absolute(stream(m.group(1)),m.group(2));
  m=Pattern.compile("^(?:把)?"+NOUN+"(?:再)?(?:调|调整|调节)?(大|高|小|低)(一点点|一点|一些|点|[一二两三四五六七八九十0-9]+(?:格|级))?$").matcher(s);
  if(m.matches())return step(stream(m.group(1)),m.group(2).matches("大|高")?1:-1,m.group(3));
  m=Pattern.compile("^(调大|调高|调小|调低|提高|降低|增大|减小|增加|减少)(?:一点点|一点|一些|点)?"+NOUN+"(一点点|一点|一些|点|[一二两三四五六七八九十0-9]+(?:格|级))?$").matcher(s);
  if(m.matches())return step(stream(m.group(2)),m.group(1).matches("调大|调高|提高|增大|增加")?1:-1,m.group(3));
  m=Pattern.compile("^(?:把)?"+NOUN+"(最大|最小|一半|静音)$").matcher(s);if(m.matches())return absolute(stream(m.group(1)),m.group(2));
  if(s.matches("^(?:关闭|静音)(?:媒体|音乐|视频)(?:音量|声音)?$"))return new VolumeCommand("media","percent",0);
  m=Pattern.compile("^(?:把)?"+NOUN+"(增加|加大|增大|提高|减少|减小|降低|加|减)(一点点|一点|一些|点|[一二两三四五六七八九十0-9]+(?:格|级))?$").matcher(s);
  if(m.matches())return step(stream(m.group(1)),m.group(2).matches("增加|加大|增大|提高|加")?1:-1,m.group(3));
  if(s.matches("大点声|大一点声|声音大点"))return new VolumeCommand("media","step",1);
  if(s.matches("小点声|小一点声|声音小点"))return new VolumeCommand("media","step",-1);
  if(requested(s))throw new IllegalArgumentException("请说“调大媒体音量”“把音量调到50%”或“媒体音量调到5格”，一次只调整一项");
  return null;
 }
 private static VolumeCommand step(String s,int sign,String amount){int count=amount==null||amount.matches("一点点|一点|一些|点")?1:(int)number(amount.replaceFirst("[格级]$",""));if(count<1||count>10)throw new IllegalArgumentException("一次可调1–10格，或指定0–100%的音量");return new VolumeCommand(s,"step",sign*count);}
 private static VolumeCommand absolute(String stream,String raw){
  if(raw.equals("最大"))return new VolumeCommand(stream,"percent",100);
  if(raw.equals("最小")||raw.equals("静音")||raw.matches("0|零|〇"))return new VolumeCommand(stream,"percent",0);
  if(raw.equals("一半"))return new VolumeCommand(stream,"percent",50);
  String mode;double value;
  if(raw.startsWith("百分之")){mode="percent";value=number(raw.substring(3));}
  else if(raw.endsWith("%")){mode="percent";value=number(raw.substring(0,raw.length()-1));}
  else if(raw.matches(".+[格级]")){mode="level";value=number(raw.substring(0,raw.length()-1));if(value!=Math.rint(value))throw new IllegalArgumentException("音量格数需为整数");}
  else throw new IllegalArgumentException("请注明百分比或格数，例如“音量调到50%”或“音量调到5格”");
  if(value<0||!Double.isFinite(value)||mode.equals("percent")&&value>100)throw new IllegalArgumentException("音量百分比需在0–100%之间，格数不能为负数");
  return new VolumeCommand(stream,mode,value);
 }
 private static String stream(String s){return s.startsWith("铃声")?"ring":s.startsWith("通知")?"notification":s.startsWith("闹钟")?"alarm":"media";}
 static double number(String s){
  if(s.matches("-?[0-9]+(?:\\.[0-9]+)?"))return Double.parseDouble(s);
  if(!s.matches("[零〇一二两三四五六七八九十百]+"))throw new IllegalArgumentException("无法识别音量数值，请使用数字或百分比");
  int sum=0,digit=0;for(char c:s.toCharArray()){if(c=='十'||c=='百'){sum+=(digit==0?1:digit)*(c=='十'?10:100);digit=0;}else digit="零一二三四五六七八九".indexOf(c=='两'?'二':c=='〇'?'零':c);}return sum+digit;
 }
 String encoded(){return stream+":"+mode+":"+value;}
 static VolumeCommand decode(String value){String[] p=value.split(":");if(p.length!=3||!p[0].matches("media|ring|notification|alarm")||!p[1].matches("step|percent|level"))throw new IllegalArgumentException("音量指令无效");double n=Double.parseDouble(p[2]);if(!Double.isFinite(n))throw new IllegalArgumentException("音量数值无效");return new VolumeCommand(p[0],p[1],n);}
 String label(){return stream.equals("ring")?"铃声":stream.equals("notification")?"通知":stream.equals("alarm")?"闹钟":"媒体";}
}

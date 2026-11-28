package com.requiem.pet;
/** Runs against the selected stream and reports observed state, independently testable without Android. */
final class VolumeControl {
 interface Audio {int min(String stream);int max(String stream);int get(String stream);boolean fixed();void set(String stream,int value);}
 static String apply(VolumeCommand c,Audio audio){
  int min=audio.min(c.stream),max=audio.max(c.stream),old=audio.get(c.stream);
  if(max<=min)return "当前"+c.label()+"音量没有可调整范围。";
  if(audio.fixed())return "当前输出设备使用固定音量，系统不允许应用直接调整。请使用耳机或音箱按键，或前往声音设置。";
  double raw=c.mode.equals("step")?old+c.value:c.mode.equals("percent")?max*c.value/100:c.value;
  if(c.mode.equals("level")&&(raw<min||raw>max))return "当前"+c.label()+"音量范围为"+min+"–"+max+"格，未修改。";
  int wanted=(int)Math.round(Math.max(min,Math.min(max,raw)));
  if(wanted!=old)audio.set(c.stream,wanted);
  int actual=audio.get(c.stream),percent=(int)Math.round(100.0*actual/max);
  String state=c.label()+"音量："+actual+"/"+max+"（约"+percent+"%）。";
  if(actual!=wanted)return "系统尚未按请求调整，"+state+"蓝牙耳机或系统限制可能影响设置，请检查声音面板。";
  if(wanted==old)return "已是该音量，"+state;
  return (c.mode.equals("percent")&&c.value==0&&min>0?"该通道最低为"+min+"格，":"已调整，")+state;
 }
}

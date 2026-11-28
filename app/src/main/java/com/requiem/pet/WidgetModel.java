package com.requiem.pet;
final class WidgetModel {
 static String page(String value){return "chat".equals(value)||"notes".equals(value)||"clock".equals(value)?value:"home";}
 static String name(String value){if(value==null||value.trim().isEmpty()||"安魂曲".equals(value))return "桌宠";return value.trim();}
 static String supportStatus(boolean feature,boolean external,boolean enabled,boolean registered,boolean pin){
  if(!feature)return "当前系统未提供标准安卓小部件支持";
  if(external)return "应用在外部存储，系统不会列出它的小部件";
  if(!enabled)return "小部件组件未启用，请点重新检测";
  if(!registered)return "系统尚未识别桌宠小部件，请点重新检测";
  return pin?"系统已识别小部件，当前桌面支持直接添加":"系统已识别小部件；当前桌面不支持直接添加，请从桌面小部件列表添加";
 }
 static int messageLines(int heightDp,float fontScale){return Math.max(1,Math.min(16,(int)Math.floor(Math.max(1,heightDp-88)/(16f*Math.max(.5f,fontScale)))));}
 static int[] previewIndices(int count){java.util.LinkedHashSet<Integer> indices=new java.util.LinkedHashSet<>();for(int i=0;i<Math.min(8,count);i++)indices.add(i);if(count>8){indices.add(count/2);indices.add(count-1);}int[] out=new int[indices.size()];int i=0;for(int n:indices)out[i++]=n;return out;}
}

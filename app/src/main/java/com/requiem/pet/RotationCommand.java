package com.requiem.pet;
final class RotationCommand {
 static String parse(String q){
  if(q.matches("(?:开启|打开|启用)(?:屏幕)?自动旋转|(?:取消|解除|关闭|关掉)(?:屏幕)?(?:方向|旋转)?锁定"))return "auto";
  if(q.matches("(?:关闭|关掉|禁用)(?:屏幕)?自动旋转|(?:开启|打开)(?:屏幕)?(?:方向|旋转)锁定|锁定(?:当前)?屏幕方向|锁定当前方向|把屏幕方向锁定|锁定屏幕旋转"))return "lock";
  if(q.matches("(?:把屏幕)?(?:锁定为|锁定成|锁定|设置为|设为|设成|切换到)(横屏|竖屏)"))return q.endsWith("横屏")?"landscape":"portrait";
  return null;
 }
 static int target(String mode,int current,int width,int height){if(mode.equals("lock")||mode.equals("portrait")== (height>=width))return current;boolean naturalPortrait=(current==0||current==2)?height>=width:width>=height;return mode.equals("portrait")?(naturalPortrait?0:1):(naturalPortrait?1:0);}
}

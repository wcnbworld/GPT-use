package com.requiem.pet;
/** Original GIF timing is the default; uniform mode deliberately uses the action's FPS. */
final class GifPlayback {
 static String require(String mode){if(!"original".equals(mode)&&!"uniform".equals(mode))throw new IllegalArgumentException("请选择GIF原始时长或统一帧率");return mode;}
 static boolean original(String mode){return !"uniform".equals(mode);}
}

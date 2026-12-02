package com.requiem.pet;

import org.json.*;

/** Action-local canvas calibration. Legacy artwork remains opt-in and unmodified. */
final class ActionAlignment {
 // Visible head-top/foot landmarks of the bundled 384×432 idle canvas.
 static final float REFERENCE_HEIGHT=397f/432f,FOOT_FROM_CENTER=414f/432f-.5f;
 static final String[] KEYS={"alignEnabled","anchorX","anchorY","sizeTop"};
 static JSONObject validate(JSONObject raw)throws JSONException{
  Object enabled=raw.opt("alignEnabled");
  if(enabled!=null&&enabled!=JSONObject.NULL&&!(enabled instanceof Boolean))throw new IllegalArgumentException("定位开关无效");
  int x=percent(raw,"anchorX",50),y=percent(raw,"anchorY",95),top=percent(raw,"sizeTop",5);
  if(y-top<10)throw new IllegalArgumentException("头顶与脚底至少间隔10%");
  return new JSONObject().put("alignEnabled",raw.optBoolean("alignEnabled",false)).put("anchorX",x).put("anchorY",y).put("sizeTop",top);
 }
 private static int percent(JSONObject o,String key,int fallback){
  if(!o.has(key))return fallback;Object v=o.opt(key);
  if(!(v instanceof Number))throw new IllegalArgumentException("定位坐标需要数字");
  double d=((Number)v).doubleValue();if(!Double.isFinite(d)||d!=Math.rint(d)||d<0||d>100)throw new IllegalArgumentException("定位坐标需要0–100%");return (int)d;
 }
 static void copy(JSONObject from,JSONObject to)throws JSONException{for(String k:KEYS)if(from.has(k))to.put(k,from.get(k));}
 /** [left, top, width, height]; the common foot target stays fixed as material scale changes. */
 static float[] bounds(float viewportW,float viewportH,float bodyHeight,int imageW,int imageH,int percent,int anchorX,int anchorY,int sizeTop){
  if(imageW<=0||imageH<=0||anchorY-sizeTop<10)throw new IllegalArgumentException("定位基准无效");
  float scale=bodyHeight*REFERENCE_HEIGHT/(imageH*(anchorY-sizeTop)/100f)*ActionScale.require(percent)/100f;
  float w=imageW*scale,h=imageH*scale;
  return new float[]{viewportW/2f-w*anchorX/100f,viewportH/2f+bodyHeight*FOOT_FROM_CENTER-h*anchorY/100f,w,h};
 }
}

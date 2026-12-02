package com.requiem.pet;

import android.content.Context;
import android.graphics.*;
import android.util.Base64;
import org.json.*;
import java.io.*;

/** Bounded first-frame layout preview. No full animation or model invocation. */
final class WallpaperPreview {
 static JSONObject create(Context context,FrameStore frames,PetRepository repo,int width,int height)throws Exception{
  return create(context,frames,repo,width,height,null);
 }
 static JSONObject create(Context context,FrameStore frames,PetRepository repo,int width,int height,String selected)throws Exception{
  String pack=repo.appearance();long revision=frames.revision();
  String idle="idle";JSONObject counts=frames.counts(pack);
  if(counts.optInt(idle)==0||!"idle".equals(WallpaperActionPlayer.role(repo.catalog().item(pack,idle)))){idle="";JSONArray rows=repo.catalog().items(pack);for(int i=0;i<rows.length();i++){JSONObject row=rows.optJSONObject(i);if("idle".equals(WallpaperActionPlayer.role(row))&&counts.optInt(row.optString("id"))>0){idle=row.optString("id");break;}}}
  if(selected!=null){if(!WallpaperActionPlayer.allowed(repo.catalog().items(pack),counts,selected))throw new IllegalArgumentException("动作不存在或没有素材");idle=selected;}
  boolean builtin=WallpaperActionPlayer.BUILTIN_IDLE.equals(idle)||counts.optInt(idle)==0;
  String pet=builtin?builtin(context):frames.thumbnail(pack,idle);
  if(pet.isEmpty())throw new IOException("待机预览读取失败");
  String background="";File file=PetWallpaperService.backgroundFile(context);
  if(file.isFile()){
   BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(file.getPath(),o);o.inSampleSize=1;
   while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>720)o.inSampleSize*=2;
   o.inJustDecodeBounds=false;Bitmap image=BitmapFactory.decodeFile(file.getPath(),o);
   if(image!=null)try{background=data(image,false);}finally{image.recycle();}
  }
  JSONArray delays=new JSONArray();if(!builtin)for(int d:frames.frameDurations(pack,idle))delays.put(d);
  JSONObject rule=builtin?new JSONObject():repo.catalog().item(pack,idle);
  if(revision!=frames.revision()||!pack.equals(repo.appearance()))throw new IOException("素材已变化，请重新选择");
  return new JSONObject().put("pack",pack).put("action",builtin?WallpaperActionPlayer.BUILTIN_IDLE:idle).put("revision",revision).put("count",builtin?1:counts.optInt(idle)).put("fps",builtin?8:repo.actionFps(idle)).put("delays",delays).put("rule",rule).put("pet",pet).put("background",background).put("screenWidth",width).put("screenHeight",height)
   .put("baseRatio",builtin||rule!=null&&rule.optBoolean("alignEnabled",false)?384.0/432:repo.size()/repo.bodyHeight()).put("sourceScale",builtin?100:repo.actionScale(idle));
 }
 private static String builtin(Context context)throws IOException{
  Bitmap head=null,body=null,out=null;
  try(InputStream h=context.getAssets().open("live-pet/head.png");InputStream b=context.getAssets().open("live-pet/body.png")){
   head=BitmapFactory.decodeStream(h);body=BitmapFactory.decodeStream(b);
   if(head==null||body==null)throw new IOException("内置形象读取失败");
   out=Bitmap.createBitmap(head.getWidth(),head.getHeight(),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(out);c.drawBitmap(body,0,0,null);c.drawBitmap(head,0,0,null);return data(out,true);
  }finally{if(head!=null)head.recycle();if(body!=null)body.recycle();if(out!=null)out.recycle();}
 }
 private static String data(Bitmap image,boolean png){ByteArrayOutputStream out=new ByteArrayOutputStream();image.compress(png?Bitmap.CompressFormat.PNG:Bitmap.CompressFormat.JPEG,85,out);return "data:image/"+(png?"png":"jpeg")+";base64,"+Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);}
}

package com.requiem.pet;
import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.widget.RemoteViews;
import java.util.concurrent.*;
/** A static launcher widget. Never starts overlay, screen capture, AI or a microphone. */
public final class PetWidgetProvider extends AppWidgetProvider {
 private static final String REFRESH="com.requiem.pet.REFRESH_WIDGET";
 private static final ExecutorService worker=Executors.newSingleThreadExecutor();
 private static ComponentName component(Context c){return new ComponentName(c,PetWidgetProvider.class);}
 static void refresh(Context c){try{if(AppWidgetManager.getInstance(c).getAppWidgetIds(component(c)).length>0)c.sendBroadcast(new Intent(c,PetWidgetProvider.class).setAction(REFRESH));}catch(RuntimeException ignored){}PetFullWidgetProvider.refresh(c);}
 static boolean pin(Context c){AppWidgetManager manager=AppWidgetManager.getInstance(c);return manager.isRequestPinAppWidgetSupported()&&manager.requestPinAppWidget(component(c),null,null);}
 @Override public void onReceive(Context c,Intent intent){if(REFRESH.equals(intent.getAction()))updateAsync(c,AppWidgetManager.getInstance(c).getAppWidgetIds(component(c)));else super.onReceive(c,intent);}
 @Override public void onDisabled(Context c){WidgetThemeReceiver.schedule(c);}
 @Override public void onUpdate(Context c,AppWidgetManager manager,int[] ids){updateAsync(c,ids);}
 @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager manager,int id,Bundle options){updateAsync(c,new int[]{id});}
 private void updateAsync(Context context,int[] ids){
  Context c=context.getApplicationContext();final PendingResult pending=goAsync();
  worker.execute(()->{try{update(c,ids);}finally{if(pending!=null)pending.finish();}});
 }
 private static PendingIntent open(Context c,int id,String page){
  Intent intent=new Intent(c,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).setData(Uri.parse("pet-widget://"+id+"/"+page)).putExtra("widgetPage",WidgetModel.page(page));
  return PendingIntent.getActivity(c,id,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
 }
 private static void update(Context c,int[] ids){
  if(ids.length==0)return;android.content.SharedPreferences prefs=c.getSharedPreferences("requiem",0);String pack=Appearance.normalize(prefs.getString("appearance","q"));
  boolean day=WidgetTheme.day(System.currentTimeMillis(),java.time.ZoneId.systemDefault());
  String message=WidgetMessage.latest(c.getSharedPreferences("ai-history",0).getString("messages","[]"));
  Bitmap image;try{image=art(c,pack);}catch(RuntimeException|OutOfMemoryError failure){image=null;}
  try{AppWidgetManager manager=AppWidgetManager.getInstance(c);for(int id:ids){
   RemoteViews view=new RemoteViews(c.getPackageName(),R.layout.pet_widget);
   view.setImageViewResource(R.id.widget_scene,day?R.drawable.widget_day_scene:R.drawable.widget_night_scene);
   view.setInt(R.id.widget_message,"setBackgroundResource",day?R.drawable.widget_speech:R.drawable.widget_speech_night);
   view.setTextColor(R.id.widget_message,c.getResources().getColor(day?R.color.widget_day_ink:R.color.widget_night_ink,null));
   for(int button:new int[]{R.id.widget_notes,R.id.widget_clock,R.id.widget_api_scheme}){view.setInt(button,"setBackgroundResource",day?R.drawable.widget_button:R.drawable.widget_button_night);view.setTextColor(button,c.getResources().getColor(day?R.color.widget_day_button_ink:R.color.widget_night_button_ink,null));}
   int height=manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,140);
   view.setInt(R.id.widget_message,"setMaxLines",WidgetModel.messageLines(height,c.getResources().getConfiguration().fontScale));
   view.setTextViewText(R.id.widget_message,message);
   view.setContentDescription(R.id.widget_message,message+"。点击打开桌宠首页");
   view.setContentDescription(R.id.widget_pet,"桌宠形象，点击打开桌宠首页");
   if(image!=null)view.setImageViewBitmap(R.id.widget_pet,image);else view.setImageViewResource(R.id.widget_pet,R.drawable.app_icon_wink);
   view.setOnClickPendingIntent(R.id.widget_pet,open(c,id,"home"));view.setOnClickPendingIntent(R.id.widget_message,open(c,id,"home"));
   view.setOnClickPendingIntent(R.id.widget_notes,open(c,id,"notes"));view.setOnClickPendingIntent(R.id.widget_clock,open(c,id,"clock"));
   ApiSchemeReceiver.bind(c,view,R.id.widget_api_scheme);
   manager.updateAppWidget(id,view);
  }}catch(RuntimeException ignored){/* A launcher may remove a widget during a queued update. */}finally{if(image!=null)image.recycle();WidgetThemeReceiver.schedule(c);}
 }
 private static Bitmap art(Context c,String pack){
  FrameStore store=new FrameStore(c);org.json.JSONObject counts=store.counts(pack);java.util.LinkedHashSet<String> actions=new java.util.LinkedHashSet<>();if(counts.optInt("idle")>0)actions.add("idle");String fallback=FrameFallback.choose(counts,"idle");if(!fallback.isEmpty())actions.add(fallback);
  for(String action:actions)for(int index:WidgetModel.previewIndices(counts.optInt(action))){
   try{String data=store.previewFrame(pack,action,index);int comma=data.indexOf(',');if(comma<0)continue;byte[] png=Base64.decode(data.substring(comma+1),Base64.DEFAULT);Bitmap image=BitmapFactory.decodeByteArray(png,0,png.length);if(image==null)continue;
    int[] pixels=new int[image.getWidth()*image.getHeight()];image.getPixels(pixels,0,image.getWidth(),0,0,image.getWidth(),image.getHeight());int[] body=SpriteBounds.occupied(image.getWidth(),image.getHeight(),pixels);
    if(body==null){image.recycle();continue;}Bitmap trimmed=Bitmap.createBitmap(image,body[0],body[1],body[2]-body[0],body[3]-body[1]);if(trimmed!=image)image.recycle();return trimmed;
   }catch(RuntimeException|OutOfMemoryError ignored){}
  }return null;
 }
}

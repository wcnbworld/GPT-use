package com.requiem.pet;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import org.json.*;
import java.time.*;
import java.time.format.DateTimeFormatter;

/** Local tasks plus per-item system alarms; no Clock app or AI dependency. */
final class ReminderStore {
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static Runnable check;
    private static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("reminders",0);}
    private static String noteDevice(Context c){SharedPreferences p=c.getSharedPreferences("note-installation",0);String value=p.getString("device","");if(value.isEmpty()){value="android-"+java.util.UUID.randomUUID().toString();if(!p.edit().putString("device",value).commit())throw new IllegalArgumentException("笔记设备标识保存失败");}return value;}
    private static TaskBook load(Context c){return new TaskBook(prefs(c).getString("items","[]"),noteDevice(c));}
    private static void save(Context c,TaskBook book){
        String encoded=book.encoded();SharedPreferences store=prefs(c);
        if(encoded.equals(store.getString("items","[]")))return;
        if(!store.edit().putString("items",encoded).commit())throw new IllegalArgumentException("事项保存失败，请重试");
    }
    private static PendingIntent alarm(Context c,String id){return PendingIntent.getBroadcast(c,0,new Intent(c,ReminderReceiver.class).setAction("com.requiem.pet.REMIND").setData(Uri.parse("pet-reminder:"+id)).putExtra("id",id),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    static boolean exact(Context c){return Build.VERSION.SDK_INT<31||c.getSystemService(AlarmManager.class).canScheduleExactAlarms();}
    static synchronized String add(Context context,TaskCommand command){
        Context c=context.getApplicationContext();TaskBook book=load(c);JSONObject item=book.add(command,System.currentTimeMillis());save(c,book);
        String result=(command.kind.equals("note")?"已保存笔记：":"已添加待办：")+command.text;
        if(command.due>0){
            boolean scheduled=schedule(c,item);startChecks(c);
            result="已设置提醒："+Instant.ofEpochMilli(command.due).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("M月d日 HH:mm"))+"，"+command.text;
            if(command.kind.equals("todo"))result+="；已加入笔记待办";
            if(!scheduled)result+="；后台安排失败，请打开时钟页面检查权限";
            else if(!exact(c))result+="；未开启准时提醒权限，后台可能延迟";
            if(!c.getSystemService(NotificationManager.class).areNotificationsEnabled())result+="；未开启通知，通知栏不会显示提醒，可在时钟页停止铃声";
        }
        return result;
    }
    static synchronized JSONObject saveTodo(Context context,String id,String text,String tags,long due,String mode){
        Context c=context.getApplicationContext();TaskBook.validMode(mode);TaskBook book=load(c);JSONObject row;long now=System.currentTimeMillis();
        if(id==null||id.isEmpty()){if(due<0||due>0&&due<=now)throw new IllegalArgumentException("请选择未来的提醒时间");row=book.add(new TaskCommand(text,due,"todo",tags),now);try{row.put("reminderMode",mode);}catch(JSONException e){throw new IllegalStateException(e);}}
        else{book.updateTodo(id,text,tags,due,mode,now);row=book.find(id);}
        save(c,book);String key=row.optString("id");c.getSystemService(AlarmManager.class).cancel(alarm(c,key));c.getSystemService(NotificationManager.class).cancel(key,730);ReminderSoundService.silence(c,key);schedule(c,row);startChecks(c);return NoteProtocol.copy(row);
    }
    static synchronized void completeTodo(Context c,String id){if(id==null||id.isEmpty())return;JSONObject row=load(c).find(id);if(row==null||!"todo".equals(row.optString("kind")))return;change(c,id,"done");}
    static synchronized void snoozeTodo(Context c,String id){if(id==null||id.isEmpty())throw new IllegalArgumentException("待办不存在");TaskBook book=load(c);JSONObject row=book.find(id);if(row==null||!"todo".equals(row.optString("kind"))||row.optBoolean("done"))throw new IllegalArgumentException("待办已完成或不存在");StringBuilder tags=new StringBuilder();JSONArray labels=row.optJSONArray("tags");if(labels!=null)for(int i=0;i<labels.length();i++){if(i>0)tags.append(',');tags.append(labels.optString(i));}saveTodo(c,id,row.optString("text"),tags.toString(),System.currentTimeMillis()+600000,TaskBook.reminderMode(row));}
    static synchronized void edit(Context c,String id,String text,String tags){TaskBook book=load(c);book.edit(id,text,tags);save(c,book);}
    static synchronized void change(Context context,String id,String operation){
        Context c=context.getApplicationContext();TaskBook book=load(c);JSONObject old=book.find(id);JSONArray deleted=null;
        if(operation.equals("delete")&&old!=null&&"note".equals(old.optString("kind"))){
            try{deleted=new JSONArray(prefs(c).getString("noteTombstones","[]"));JSONObject row=NoteProtocol.copy(old);row.put("deleted",true).put("text","");NoteProtocol.touch(row,noteDevice(c),System.currentTimeMillis());deleted.put(row);if(deleted.length()>NoteProtocol.MAX_RECORDS)throw new IllegalArgumentException("笔记删除记录已满，请先导出归档");}catch(JSONException e){throw new IllegalArgumentException("删除记录保存失败");}
        }
        book.change(id,operation);
        if(deleted==null)save(c,book);else if(!prefs(c).edit().putString("items",book.encoded()).putString("noteTombstones",deleted.toString()).commit())throw new IllegalArgumentException("删除失败，请重试");
        if(operation.equals("delete"))QuickClips.remove(c,id);
        if(operation.equals("pin")||operation.equals("unpin"))return;
        if(operation.equals("delete")||operation.equals("done"))ReminderSoundService.silence(c,id);
        c.getSystemService(AlarmManager.class).cancel(alarm(c,id));
        c.getSystemService(NotificationManager.class).cancel(id,730);
        JSONObject item=book.find(id);if(item!=null&& !item.optBoolean("done")&&!item.optBoolean("delivered")&&item.optLong("due")>0)schedule(c,item);
        startChecks(c);
    }
    static synchronized String saveClip(Context c,String text,java.io.File staged)throws java.io.IOException{
        TaskBook book=load(c);JSONObject row=book.add(new TaskCommand(text,0,"note","随手记"),System.currentTimeMillis());book.folder(row.optString("id"),"随手记");
        java.io.File target=null;
        if(staged!=null){target=new java.io.File(staged.getParentFile(),row.optString("id")+".jpg");java.nio.file.Files.move(staged.toPath(),target.toPath());}
        try{save(c,book);}catch(RuntimeException failure){if(target!=null)target.delete();throw failure;}
        return "已保存到笔记 → 随手记："+LifeMemory.cut(text.split("\\n",2)[0],70)+(target!=null?"。原始截图保存在本机。":"");
    }
    static synchronized void syncRoleStoryNote(Context c,String text){
        if(c==null||text==null||text.trim().isEmpty())return;
        try{
            Context app=c.getApplicationContext();
            TaskBook book=load(app);
            book.upsertPinnedNote(StoryBook.PINNED_NOTE_ID,text,"角色故事","角色故事",System.currentTimeMillis());
            save(app,book);
        }catch(RuntimeException ignored){/* Never break story saving if note storage is full or unavailable. */}
    }
    static synchronized JSONObject saveNote(Context c,String id,String text,String tags,String folder){
        folder=NoteProtocol.folder(folder);TaskBook book=load(c);JSONObject row;
        if(id==null||id.isEmpty())row=book.add(new TaskCommand(text,0,"note",tags),System.currentTimeMillis());
        else{row=book.find(id);if(row==null||!"note".equals(row.optString("kind")))throw new IllegalArgumentException("笔记已删除，草稿保留，请另存新笔记");book.edit(id,text,tags);}
        book.folder(row.optString("id"),folder);save(c,book);return NoteProtocol.copy(row);
    }
    static synchronized JSONObject exportNotes(Context c)throws JSONException{
        TaskBook book=load(c);JSONArray all=book.items(),rows=new JSONArray();for(int i=0;i<all.length();i++){JSONObject row=all.getJSONObject(i);if("note".equals(row.optString("kind")))rows.put(NoteProtocol.note(JsonData.object("id",row.getString("id"),"text",row.getString("text"),"folder",row.optString("folder"),"tags",row.optJSONArray("tags")==null?new JSONArray():row.optJSONArray("tags"),"pinned",row.optBoolean("pinned"),"created",row.getLong("created"),"updated",row.getLong("updated"),"deleted",false,"clock",row.getJSONObject("clock"))));}
        JSONArray deleted=new JSONArray(prefs(c).getString("noteTombstones","[]"));for(int i=0;i<deleted.length();i++)rows.put(deleted.getJSONObject(i));
        JSONObject doc=NoteProtocol.document(rows);save(c,book);return doc;
    }
    static synchronized JSONObject mergeNotes(Context c,JSONObject remote)throws JSONException{
        JSONObject merged=NoteProtocol.merge(exportNotes(c),remote);TaskBook book=load(c);JSONArray all=book.items(),next=new JSONArray(),deleted=new JSONArray();for(int i=0;i<all.length();i++)if(!"note".equals(all.getJSONObject(i).optString("kind")))next.put(all.getJSONObject(i));
        JSONArray rows=merged.getJSONArray("notes");for(int i=0;i<rows.length();i++){JSONObject row=NoteProtocol.copy(rows.getJSONObject(i));if(row.getBoolean("deleted"))deleted.put(row);else{row.put("kind","note").put("due",0).put("done",false).put("delivered",false);next.put(row);}}
        // One atomic commit also retains the original local notebook for recovery.
        SharedPreferences p=prefs(c);if(!p.edit().putString("notesBeforeSync",p.getString("items","[]")).putString("noteTombstonesBeforeSync",p.getString("noteTombstones","[]")).putString("items",next.toString()).putString("noteTombstones",deleted.toString()).commit())throw new IllegalArgumentException("笔记合并保存失败，本地原数据保留");return merged;
    }
    static synchronized void restoreNotesBeforeSync(Context c)throws JSONException{
        SharedPreferences p=prefs(c);if(!p.contains("notesBeforeSync"))throw new IllegalArgumentException("尚无同步前的本机副本");
        JSONArray before=new JSONArray(p.getString("notesBeforeSync","[]"));TaskBook book=load(c);long now=System.currentTimeMillis();
        for(int i=0;i<before.length();i++){JSONObject row=before.getJSONObject(i);if(!"note".equals(row.optString("kind")))continue;String body=row.getString("text"),suffix="（恢复副本）";int at=body.indexOf('\n');String title=at<0?body:body.substring(0,at);String text=title+suffix+(at<0?"":body.substring(at));if(text.length()>NoteProtocol.MAX_TEXT)text=body;
            JSONArray tags=row.optJSONArray("tags");StringBuilder labels=new StringBuilder();if(tags!=null)for(int j=0;j<tags.length();j++){if(j>0)labels.append(',');labels.append(tags.getString(j));}
            JSONObject copy=book.add(new TaskCommand(text,0,"note",labels.toString()),now);book.folder(copy.optString("id"),row.optString("folder"));
        }
        // Capacity errors occur before saving the staged book, so recovery is all-or-nothing.
        save(c,book);
    }
    private static boolean schedule(Context c,JSONObject item){
        if(item.optBoolean("done")||item.optBoolean("delivered")||item.optLong("due")<=0)return true;
        AlarmManager manager=c.getSystemService(AlarmManager.class);long due=Math.max(System.currentTimeMillis()+1000,item.optLong("due"));
        try{if(exact(c))manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,due,alarm(c,item.optString("id")));else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,due,alarm(c,item.optString("id")));return true;}
        catch(RuntimeException e){prefs(c).edit().putBoolean("scheduleFailed",true).apply();return false;}
    }
    static synchronized void restore(Context context){
        Context c=context.getApplicationContext();TaskBook book=load(c);JSONArray rows=book.items();prefs(c).edit().putBoolean("scheduleFailed",false).apply();
        for(int i=0;i<rows.length();i++){JSONObject row=rows.optJSONObject(i);if(row!=null)schedule(c,row);}startChecks(c);
    }
    private static void startChecks(Context context){
        Context c=context.getApplicationContext();
        if(check!=null)main.removeCallbacks(check);
        check=()->{try{synchronized(ReminderStore.class){
            JSONArray rows=load(c).items();long now=System.currentTimeMillis(),next=Long.MAX_VALUE;
            for(int i=0;i<rows.length();i++){JSONObject row=rows.optJSONObject(i);if(row==null||row.optBoolean("done")||row.optBoolean("delivered")||row.optLong("due")<=0)continue;
                if(row.optLong("due")<=now)fire(c,row.optString("id"));else next=Math.min(next,row.optLong("due"));}
            if(next!=Long.MAX_VALUE){long remaining=next-System.currentTimeMillis();long cap=remaining>600000L?300000L:(remaining>60000L?60000L:30000L);main.postDelayed(check,Math.max(100L,Math.min(cap,remaining)));}
        }}catch(IllegalArgumentException failure){/* Keep saved data and report it from snapshot. */}};main.post(check);
    }
    static void stopRinging(Context c,String id){
        ReminderSoundService.silence(c,id);
        c.getSystemService(NotificationManager.class).cancel(id,730);
    }
    static synchronized void silence(Context c){
        ReminderSoundService.silence(c,null);
        NotificationManager nm=c.getSystemService(NotificationManager.class);JSONArray rows=load(c).items();
        for(int i=0;i<rows.length();i++){JSONObject item=rows.optJSONObject(i);if(item!=null)nm.cancel(item.optString("id"),730);}
    }
    private static boolean silentChannelBlocked(Context c){
        NotificationManager manager=c.getSystemService(NotificationManager.class);NotificationChannel channel=manager.getNotificationChannel("pet_todos_silent_v1");
        return !manager.areNotificationsEnabled()||channel!=null&&channel.getImportance()==NotificationManager.IMPORTANCE_NONE;
    }
    static synchronized String assistantEncoded(Context c){return prefs(c).getString("items","[]");}
    static synchronized JSONArray assistantItems(Context c){return load(c).items();}
    static synchronized JSONObject snapshot(Context c){
        try{java.util.Set<String> screenshots=QuickClips.imageIds(c);JSONArray items=load(c).items();for(int i=0;i<items.length();i++){JSONObject row=items.optJSONObject(i);if(row!=null&&screenshots.contains(row.optString("id")))row.put("localScreenshot",true);}return JsonData.object("items",items,"exact",exact(c),"notifications",c.getSystemService(NotificationManager.class).areNotificationsEnabled(),"scheduleFailed",prefs(c).getBoolean("scheduleFailed",false),"notificationBlocked",silentChannelBlocked(c));}
        catch(Exception failure){return JsonData.object("items",new JSONArray(),"error",failure instanceof IllegalArgumentException?failure.getMessage():"笔记状态读取失败，请重试");}
    }
    static synchronized void fire(Context c,String id){
        if(id==null||id.isEmpty())return;
        TaskBook book=load(c);JSONObject item=book.claim(id,System.currentTimeMillis());if(item==null)return;
        boolean todo="todo".equals(item.optString("kind")),silent=todo&&"silent".equals(TaskBook.reminderMode(item));
        NotificationManager notifications=c.getSystemService(NotificationManager.class);
        if(silent&&!notifications.areNotificationsEnabled()){c.getSystemService(AlarmManager.class).cancel(alarm(c,id));prefs(c).edit().putBoolean("notificationBlocked",true).apply();save(c,book);return;}
        c.getSystemService(AlarmManager.class).cancel(alarm(c,id));
        String text=item.optString("text");NotificationManager nm=c.getSystemService(NotificationManager.class);
        String channelId=silent?"pet_todos_silent_v1":"pet_reminders_audible_v2";
        NotificationChannel channel=new NotificationChannel(channelId,silent?"待办静音通知":"桌宠提醒",silent?NotificationManager.IMPORTANCE_DEFAULT:NotificationManager.IMPORTANCE_HIGH);channel.setSound(null,null);if(silent)channel.enableVibration(false);nm.createNotificationChannel(channel);
        if(silent&&nm.getNotificationChannel(channelId).getImportance()==NotificationManager.IMPORTANCE_NONE){prefs(c).edit().putBoolean("notificationBlocked",true).apply();save(c,book);return;}
        Intent intent=new Intent(c,MainActivity.class).setData(Uri.parse("pet-task:"+id)).putExtra(todo?"openTodos":item.optString("kind","todo").equals("alarm")?"openClock":"openNotes",true).putExtra("taskId",id).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open=PendingIntent.getActivity(c,731,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getBroadcast(c,732,new Intent(c,ReminderReceiver.class).setAction("com.requiem.pet.STOP_REMINDER_SOUND").setData(Uri.parse("pet-reminder-stop:"+id)).putExtra("id",id),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder notification=new Notification.Builder(c,channelId).setSmallIcon(R.drawable.ic_pet).setContentTitle(todo?"待办提醒":"桌宠提醒").setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setCategory(Notification.CATEGORY_REMINDER).setContentIntent(open).setDeleteIntent(stop).setOnlyAlertOnce(true).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE);
        if(todo){
            PendingIntent done=PendingIntent.getBroadcast(c,735,new Intent(c,ReminderReceiver.class).setAction("com.requiem.pet.TODO_DONE").setData(Uri.parse("pet-todo-done:"+id)).putExtra("id",id),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            PendingIntent later=PendingIntent.getBroadcast(c,736,new Intent(c,ReminderReceiver.class).setAction("com.requiem.pet.TODO_LATER").setData(Uri.parse("pet-todo-later:"+id)).putExtra("id",id),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            notification.addAction(new Notification.Action.Builder(null,"标记完成",done).build()).addAction(new Notification.Action.Builder(null,"10分钟后",later).build());
        }
        if(!silent)notification.addAction(new Notification.Action.Builder(null,"停止铃声",stop).build());
        try{nm.notify(id,730,notification.build());prefs(c).edit().putBoolean("notificationBlocked",false).apply();}
        catch(SecurityException denied){if(silent){prefs(c).edit().putBoolean("notificationBlocked",true).apply();save(c,book);return;}}
        save(c,book);
        if(!silent){ReminderSoundService.ring(c,id,text,item.optString("kind").equals("alarm"));PetService.alarmNotice("提醒时间到了："+text,"reminder:"+id);}
        else PetService.alarmNotice("待办提醒："+text,"");
    }
}

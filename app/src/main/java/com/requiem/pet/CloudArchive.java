package com.requiem.pet;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import org.json.*;
import java.time.*;

/** Private complete message archive; recent SharedPreferences history remains a view. */
final class CloudArchive extends SQLiteOpenHelper {
    private final SharedPreferences installation;
    CloudArchive(Context context){super(context,"cloud_archive.db",null,1);setWriteAheadLoggingEnabled(true);installation=context.getSharedPreferences("sync-installation",Context.MODE_PRIVATE);if(!installation.contains("device"))installation.edit().putString("device","android-"+CloudProtocol.id()).commit();}
    @Override public void onConfigure(SQLiteDatabase db){super.onConfigure(db);try(Cursor ignored=db.rawQuery("PRAGMA busy_timeout=5000",null)){ignored.moveToFirst();}try(Cursor ignored=db.rawQuery("PRAGMA synchronous=NORMAL",null)){ignored.moveToFirst();}}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE messages(local_id INTEGER PRIMARY KEY AUTOINCREMENT,sync_id TEXT UNIQUE NOT NULL,role TEXT NOT NULL,content TEXT NOT NULL,time TEXT NOT NULL,origin_device TEXT NOT NULL,origin_order INTEGER NOT NULL,category TEXT NOT NULL,parts_count INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX messages_order ON messages(time,origin_device,origin_order,sync_id)");
        db.execSQL("CREATE INDEX messages_category_order ON messages(category,time,origin_device,origin_order,sync_id)");
        db.execSQL("CREATE TABLE parts(sync_id TEXT NOT NULL,part INTEGER NOT NULL,body TEXT NOT NULL,PRIMARY KEY(sync_id,part))");
        db.execSQL("CREATE TABLE meta(key TEXT PRIMARY KEY,value TEXT NOT NULL)");
        put(db,"device",installation.getString("device",""));put(db,"next_order","1");put(db,"summary","");put(db,"pins","[]");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int old,int next){throw new IllegalStateException("同步档案版本暂不支持");}
    private static void put(SQLiteDatabase db,String key,String value){ContentValues row=new ContentValues();row.put("key",key);row.put("value",value);if(db.insertWithOnConflict("meta",null,row,SQLiteDatabase.CONFLICT_REPLACE)<0)throw new SQLiteException("同步档案元数据写入失败");}
    private String meta(String key,String fallback){try(Cursor c=getReadableDatabase().query("meta",new String[]{"value"},"key=?",new String[]{key},null,null,null)){return c.moveToFirst()?c.getString(0):fallback;}}
    synchronized String storyState(){return meta("role_story","{}");}
    synchronized void storyState(String value){put(getWritableDatabase(),"role_story",value);}
    void storyStateInside(SQLiteDatabase db,String value){put(db,"role_story",value);}
    synchronized String automationState(){return meta("memory_automation","{}");}
    synchronized void automationState(String value){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{put(db,"memory_automation",value);db.setTransactionSuccessful();}
        finally{db.endTransaction();}
    }
    synchronized String device(){return meta("device","");}
    synchronized JSONObject append(String role,String content,String category,long now)throws Exception{
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            long order=Math.max(Long.parseLong(meta("next_order","1")),installation.getLong("next_order",1));
            if(order<1||order==Long.MAX_VALUE)throw new IllegalArgumentException("本机消息序号已达到上限");
            JSONObject item=JsonData.object("sync_id",CloudProtocol.id(),"role",role,"content",content,"time",CloudProtocol.TIME.format(Instant.ofEpochMilli(now).atZone(CloudProtocol.MESSAGE_ZONE)),"origin_device",device(),"origin_order",order);
            long id=insert(db,item,category);put(db,"next_order",Long.toString(order+1));db.setTransactionSuccessful();installation.edit().putLong("next_order",order+1).apply();
            return nativeRow(item,id,category);
        }finally{db.endTransaction();}
    }
    private long insert(SQLiteDatabase db,JSONObject item,String category)throws Exception{
        ContentValues values=new ContentValues();for(String key:new String[]{"sync_id","role","content","time","origin_device"})values.put(key,item.getString(key));values.put("origin_order",item.getLong("origin_order"));values.put("category",category);
        String content=item.getString("content");int parts=0;
        if(content.length()>2000){
            int previewEnd=2000;if(Character.isHighSurrogate(content.charAt(previewEnd-1)))previewEnd--;values.put("content",content.substring(0,previewEnd));
            for(int at=0;at<content.length();){int end=Math.min(content.length(),at+100000);if(end<content.length()&&Character.isHighSurrogate(content.charAt(end-1)))end--;
                ContentValues fragment=new ContentValues();fragment.put("sync_id",item.getString("sync_id"));fragment.put("part",parts++);fragment.put("body",content.substring(at,end));db.insertOrThrow("parts",null,fragment);at=end;}
        }
        values.put("parts_count",parts);return db.insertOrThrow("messages",null,values);
    }
    private JSONObject nativeRow(JSONObject item,long id,String category)throws Exception{
        JSONObject row=new JSONObject(item.toString());row.put("id",id).put("sync_time",row.getString("time")).put("time",LocalDateTime.parse(row.getString("time"),CloudProtocol.TIME).atZone(CloudProtocol.MESSAGE_ZONE).toInstant().toEpochMilli()).put("category",category);return row;
    }
    synchronized JSONArray migrate(JSONArray history)throws Exception{
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            for(int i=0;i<history.length();i++){
                JSONObject row=history.getJSONObject(i);String category=row.optString("category","chat");
                if(row.has("sync_id")&&"yes".equals(meta("deleted_message:"+row.optString("sync_id"),"")))continue;
                if(row.has("sync_id")){
                    try(Cursor c=db.query("messages",new String[]{"sync_id"},"sync_id=?",new String[]{row.getString("sync_id")},null,null,null)){
                        if(c.moveToFirst())continue;
                    }
                    JSONObject wire=new JSONObject(row.toString());wire.put("time",row.optString("sync_time",CloudProtocol.TIME.format(Instant.ofEpochMilli(row.optLong("time",System.currentTimeMillis())).atZone(CloudProtocol.MESSAGE_ZONE))));
                    insert(db,CloudProtocol.message(wire),category);
                    if(device().equals(wire.optString("origin_device")))put(db,"next_order",Long.toString(Math.max(Long.parseLong(meta("next_order","1")),wire.getLong("origin_order")+1)));
                }else append(row.getString("role"),row.optString("content"),category,row.optLong("time",System.currentTimeMillis()));
            }
            put(db,"migrated","yes");db.setTransactionSuccessful();
        }finally{db.endTransaction();}synchronizeOrder();return recent();
    }
    synchronized JSONArray recent()throws Exception{
        JSONArray out=new JSONArray();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM messages WHERE local_id IN (SELECT local_id FROM messages WHERE category='chat' ORDER BY time DESC,origin_device DESC,origin_order DESC,sync_id DESC LIMIT 40) OR local_id IN (SELECT local_id FROM messages WHERE category='proactive' ORDER BY time DESC,origin_device DESC,origin_order DESC,sync_id DESC LIMIT 40) ORDER BY time,origin_device,origin_order,sync_id",null)){
            while(c.moveToNext())out.put(nativeRow(wireRow(c,false),c.getLong(c.getColumnIndexOrThrow("local_id")),c.getString(c.getColumnIndexOrThrow("category"))));
        }return MessageGroups.trim(out);
    }
    private static final String CHAT_BEFORE=
        " FROM messages m JOIN messages a ON a.sync_id=? AND a.category='chat' "
        +"WHERE m.category='chat' AND (m.time,m.origin_device,m.origin_order,m.sync_id) "
        +"<(a.time,a.origin_device,a.origin_order,a.sync_id) ";

    synchronized boolean hasOlderChat(String before){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT 1"+CHAT_BEFORE+"LIMIT 1",new String[]{before})){
            return c.moveToFirst();
        }
    }

    synchronized JSONObject olderChat(String before)throws Exception{
        java.util.ArrayList<JSONObject> page=new java.util.ArrayList<>();
        boolean more;
        try(Cursor c=getReadableDatabase().rawQuery(
                "SELECT m.*"+CHAT_BEFORE+"ORDER BY m.time DESC,m.origin_device DESC,m.origin_order DESC,m.sync_id DESC LIMIT 31",
                new String[]{before})){
            while(page.size()<30&&c.moveToNext())
                page.add(nativeRow(wireRow(c,false),c.getLong(c.getColumnIndexOrThrow("local_id")),"chat"));
            more=page.size()==30&&c.moveToNext();
        }
        JSONArray ordered=new JSONArray();
        for(int i=page.size()-1;i>=0;i--)ordered.put(page.get(i));
        return JsonData.object("messages",MessageGroups.display(ordered,"chat"),"more",more);
    }

    synchronized boolean containsChatMessage(String id){
        try(Cursor c=getReadableDatabase().query("messages",new String[]{"local_id"},
            "sync_id=? AND category='chat'",new String[]{id},null,null,null,"1")){
            return c.moveToFirst();
        }
    }

    synchronized JSONArray findChat(ChatHistoryQuery query) throws Exception {
        JSONArray rows=new JSONArray();
        try(Cursor c=getReadableDatabase().rawQuery(
            "SELECT m.* FROM messages m WHERE (?='' OR m.category=?) "
            +"AND NOT(m.category='proactive' AND m.role='user') "
            +"AND instr(m.content,?)<>1 AND instr(m.content,?)<>1 "
            +"AND (?='' OR instr(m.content,?)>0 OR EXISTS(SELECT 1 FROM parts p WHERE p.sync_id=m.sync_id AND instr(p.body,?)>0)) "
            +"ORDER BY m.time DESC,m.origin_device DESC,m.origin_order DESC,m.sync_id DESC LIMIT "+ChatHistoryQuery.LIMIT,
            new String[]{query.category,query.category,ChatHistoryQuery.REQUEST,ChatHistoryQuery.RESULT,
                query.keyword,query.keyword,query.keyword})){
            while(c.moveToNext())rows.put(nativeRow(wireRow(c,!query.keyword.isEmpty()),
                c.getLong(c.getColumnIndexOrThrow("local_id")),c.getString(c.getColumnIndexOrThrow("category"))));
        }
        return rows;
    }
    synchronized long memoryLatest(){try(Cursor c=getReadableDatabase().rawQuery("SELECT COALESCE(MAX(local_id),0) FROM messages",null)){c.moveToFirst();return c.getLong(0);}}
    synchronized JSONArray memoryBatch(long cursor,long until)throws Exception{
        JSONArray rows=new JSONArray();try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM messages WHERE local_id>? AND local_id<=? ORDER BY local_id LIMIT "+MemoryReview.BATCH,new String[]{Long.toString(cursor),Long.toString(until)})){
            while(c.moveToNext()){JSONObject item=wireRow(c,false);item.put("content",c.getString(c.getColumnIndexOrThrow("content")));rows.put(nativeRow(item,c.getLong(c.getColumnIndexOrThrow("local_id")),c.getString(c.getColumnIndexOrThrow("category"))));}
        }return rows;
    }
    synchronized JSONArray personaRecent(long until)throws Exception{
        JSONArray rows=new JSONArray();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM (SELECT * FROM messages WHERE local_id<=? AND category='chat' AND role IN ('user','assistant') ORDER BY local_id DESC LIMIT "+MemoryReview.BATCH+") ORDER BY local_id",new String[]{Long.toString(until)})){
            while(c.moveToNext()){JSONObject item=wireRow(c,false);item.put("content",c.getString(c.getColumnIndexOrThrow("content")));rows.put(nativeRow(item,c.getLong(c.getColumnIndexOrThrow("local_id")),c.getString(c.getColumnIndexOrThrow("category"))));}
        }
        return rows;
    }
    private JSONObject wireRow(Cursor c)throws Exception{return wireRow(c,true);}
    private String fullContent(Cursor c){
        int count=c.getInt(c.getColumnIndexOrThrow("parts_count"));if(count==0)return c.getString(c.getColumnIndexOrThrow("content"));
        StringBuilder text=new StringBuilder();int found=0;
        try(Cursor parts=getReadableDatabase().query("parts",new String[]{"body"},"sync_id=?",new String[]{c.getString(c.getColumnIndexOrThrow("sync_id"))},null,null,"part")){while(parts.moveToNext()){text.append(parts.getString(0));found++;}}
        if(found!=count)throw new IllegalArgumentException("完整消息分块缺失，未上传或恢复，请保留原数据并检查存储");return text.toString();
    }
    private JSONObject wireRow(Cursor c,boolean complete)throws Exception{
        JSONObject row=new JSONObject();for(String name:new String[]{"sync_id","role","content","time","origin_device"})row.put(name,c.getString(c.getColumnIndexOrThrow(name)));row.put("origin_order",c.getLong(c.getColumnIndexOrThrow("origin_order")));if(c.getInt(c.getColumnIndexOrThrow("parts_count"))>0)row.put("content",complete?fullContent(c):row.getString("content")+"…（完整消息保留在同步档案）");return row;
    }
    synchronized JSONObject export(JSONObject settings,JSONArray localPins)throws Exception{
        JSONArray messages=new JSONArray();try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM messages ORDER BY time,origin_device,origin_order,sync_id",null)){while(c.moveToNext())messages.put(wireRow(c));}
        java.util.LinkedHashSet<String> pins=new java.util.LinkedHashSet<>();JSONArray stored=new JSONArray(meta("pins","[]"));for(int i=0;i<stored.length();i++)pins.add(stored.getString(i));for(int i=0;i<localPins.length();i++)pins.add(localPins.getString(i));
        if(pins.size()>30)throw new IllegalArgumentException("本地与跨端置顶记忆合计超过30条，请先整理；未上传数据");
        return CloudProtocol.validate(JsonData.object("format",CloudProtocol.FORMAT,"created_at",Instant.now().toString(),"device",device(),"memory",JsonData.object("messages",messages,"summary",meta("summary",""),"pins",new JSONArray(pins)),"settings",settings));
    }
    synchronized void mergeInsideTransaction(JSONObject document)throws Exception{
        SQLiteDatabase db=getWritableDatabase();JSONArray messages=document.getJSONObject("memory").getJSONArray("messages");java.util.Map<String,String> categories=CloudProtocol.categories(messages);
        for(int i=0;i<messages.length();i++){JSONObject row=messages.getJSONObject(i);db.delete("meta","key=?",new String[]{"deleted_message:"+row.getString("sync_id")});try(Cursor c=db.query("messages",null,"sync_id=?",new String[]{row.getString("sync_id")},null,null,null)){
            if(c.moveToFirst()){if(!c.getString(c.getColumnIndexOrThrow("role")).equals(row.getString("role"))||!fullContent(c).equals(row.getString("content")))throw new IllegalArgumentException("本地消息在预览后发生冲突，恢复已取消");}
            else insert(db,row,categories.getOrDefault(row.getString("sync_id"),"chat"));}
            if(device().equals(row.optString("origin_device"))){long order=row.getLong("origin_order");if(order==Long.MAX_VALUE)throw new IllegalArgumentException("本机来源消息序号已超出可继续写入范围，未恢复数据");put(db,"next_order",Long.toString(Math.max(Long.parseLong(meta("next_order","1")),order+1)));}
        }
        JSONObject memory=document.getJSONObject("memory");put(db,"summary",memory.getString("summary"));put(db,"pins",memory.getJSONArray("pins").toString());
        // Preserve desktop settings even when the user elects not to activate them on Android.
    }
    synchronized void synchronizeOrder(){long next=Long.parseLong(meta("next_order","1"));installation.edit().putLong("next_order",Math.max(next,installation.getLong("next_order",1))).apply();}
    synchronized String restoreMarker(){return meta("last_restore","");}
    synchronized void markRestore(String marker){put(getWritableDatabase(),"last_restore",marker);}
    synchronized JSONObject remoteSettings(){try{return new JSONObject(meta("remote_settings","{}"));}catch(Exception invalid){return new JSONObject();}}
    synchronized void rememberRemoteSettings(JSONObject settings){put(getWritableDatabase(),"remote_settings",settings.toString());}
    synchronized void deleteMessage(String id){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{
            // A local tombstone prevents a stale recent-history preference from reimporting it.
            put(db,"deleted_message:"+id,"yes");
            db.delete("parts","sync_id=?",new String[]{id});
            db.delete("messages","sync_id=?",new String[]{id});
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    synchronized void clear(String category){SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{
        if(category==null){db.delete("parts",null,null);db.delete("messages",null,null);}
        else{db.execSQL("DELETE FROM parts WHERE sync_id IN (SELECT sync_id FROM messages WHERE category=?)",new Object[]{category});db.delete("messages","category=?",new String[]{category});}
        db.setTransactionSuccessful();}finally{db.endTransaction();}}
    synchronized int count(){try(Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM messages",null)){c.moveToFirst();return c.getInt(0);}}
    synchronized JSONObject preserved(){try{return JsonData.object("summary",meta("summary",""),"pins",new JSONArray(meta("pins","[]")),"messages",count());}catch(Exception invalid){return new JSONObject();}}
}

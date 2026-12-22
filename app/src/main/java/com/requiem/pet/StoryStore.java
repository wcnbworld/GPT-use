package com.requiem.pet;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.*;

/** State and complete chapters commit in one transaction in the existing archive. */
final class StoryStore {
    private final CloudArchive archive;
    StoryStore(CloudArchive archive){this.archive=archive;archive.getWritableDatabase().execSQL("CREATE TABLE IF NOT EXISTS role_story_chapters(id INTEGER PRIMARY KEY,at INTEGER NOT NULL,hash TEXT UNIQUE NOT NULL,body TEXT NOT NULL)");StoryBook recovered=read();if(recovered.root.optBoolean("inFlight")||recovered.root.optString("status").equals("正在续写角色故事")){recovered.failure(System.currentTimeMillis());save(recovered);}}
    synchronized StoryBook read(){return new StoryBook(archive.storyState());}
    synchronized void save(StoryBook book){archive.storyState(book.serialize());}
    synchronized String pinnedNoteText(){
        StoryBook b=read();
        if(b.root.optString("seed").isBlank()&&b.root.optLong("sequence")==0)return "";
        JSONArray chapters=new JSONArray();
        try(Cursor c=archive.getReadableDatabase().rawQuery("SELECT body FROM role_story_chapters ORDER BY id DESC LIMIT 20",null)){
            while(c.moveToNext())try{chapters.put(new JSONObject(c.getString(0)));}catch(JSONException ignored){}
        }
        return b.noteText(chapters);
    }
    synchronized JSONObject fullManuscript(){
        StoryBook b=read();
        JSONObject result=new JSONObject();
        AutomationState.put(result,"seed",b.root.optString("seed"));
        AutomationState.put(result,"current",b.root.optString("current"));
        AutomationState.put(result,"summary",b.root.optString("summary"));
        AutomationState.put(result,"sequence",b.root.optLong("sequence"));
        AutomationState.put(result,"lastAt",b.root.optLong("lastAt"));
        JSONArray chapters=new JSONArray();
        try(Cursor c=archive.getReadableDatabase().rawQuery("SELECT body FROM role_story_chapters ORDER BY id ASC",null)){
            while(c.moveToNext())try{chapters.put(new JSONObject(c.getString(0)));}catch(JSONException bad){throw new IllegalArgumentException("章节记录无法读取，原记录保留",bad);}
        }
        AutomationState.put(result,"chapters",chapters);
        return result;
    }
    synchronized JSONObject snapshot(long before){StoryBook b=read();JSONObject result=AutomationState.copy(b.root);result.remove("recent");JSONArray chapters=new JSONArray();boolean older=false;
        try(Cursor c=archive.getReadableDatabase().rawQuery("SELECT body FROM role_story_chapters WHERE id<? ORDER BY id DESC LIMIT 21",new String[]{Long.toString(before>0?before:Long.MAX_VALUE)})){
            while(c.moveToNext()){if(chapters.length()==20){older=true;break;}try{chapters.put(new JSONObject(c.getString(0)));}catch(JSONException bad){throw new IllegalArgumentException("章节记录无法读取，原记录保留",bad);}}
        }AutomationState.put(result,"chapters",chapters);AutomationState.put(result,"older",older);return result;
    }
    synchronized void apply(StoryBook base,JSONObject response,long expected,long now)throws Exception{
        if(read().revision()!=expected)throw new IllegalArgumentException("故事已更新，旧续写已放弃");String hash=AutomationState.hash(response.optString("content").replaceAll("\\s+",""));boolean duplicate;
        SQLiteDatabase db=archive.getWritableDatabase();db.beginTransaction();try{
            try(Cursor c=db.rawQuery("SELECT 1 FROM role_story_chapters WHERE hash=?",new String[]{hash})){duplicate=c.moveToFirst();}
            JSONObject chapter=base.apply(response,now,duplicate);
            if(chapter!=null){ContentValues row=new ContentValues();row.put("id",chapter.getLong("id"));row.put("at",now);row.put("hash",hash);row.put("body",chapter.toString());if(db.insertOrThrow("role_story_chapters",null,row)<0)throw new IllegalStateException("章节保存失败");}
            archive.storyStateInside(db,base.serialize());db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    void exportMarkdown(java.io.OutputStream output)throws java.io.IOException{
        StoryBook b; synchronized(this){b=read();}
        java.io.Writer writer=new java.io.BufferedWriter(new java.io.OutputStreamWriter(output,java.nio.charset.StandardCharsets.UTF_8));
        writer.write("# 角色故事（虚构）\n\n## 故事底稿\n\n");writer.write(b.root.optString("seed"));writer.write("\n\n## 当前剧情\n\n");writer.write(b.root.optString("current"));writer.write("\n\n");
        // Bound by the captured sequence. New chapters can commit without blocking a slow document provider.
        try(Cursor c=archive.getReadableDatabase().rawQuery("SELECT body FROM role_story_chapters WHERE id<=? ORDER BY id",new String[]{Long.toString(b.root.optLong("sequence"))})){
            while(c.moveToNext())try{JSONObject row=new JSONObject(c.getString(0));writer.write("## 第"+row.optLong("id")+"章 · "+row.optString("title")+"\n\n");writer.write(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",java.util.Locale.CHINA).format(new java.util.Date(row.optLong("at"))));writer.write("\n\n");writer.write(row.optString("content"));writer.write("\n\n");}catch(JSONException bad){throw new java.io.IOException("故事导出失败，原记录保留",bad);}
        }writer.flush();
    }

    synchronized JSONObject exportSyncDocument()throws Exception{
        StoryBook b=read();
        JSONObject state=AutomationState.copy(b.root);
        state.put("inFlight",false);state.put("queued",false);
        JSONArray chapters=new JSONArray();
        try(Cursor c=archive.getReadableDatabase().rawQuery("SELECT id,at,hash,body FROM role_story_chapters ORDER BY id ASC",null)){
            while(c.moveToNext()){
                JSONObject row=new JSONObject(c.getString(3));
                row.put("id",c.getLong(0));row.put("at",c.getLong(1));row.put("hash",c.getString(2));
                chapters.put(row);
            }
        }
        return JsonData.object("format",DriveApi.STORY_FORMAT,"updatedAt",System.currentTimeMillis(),"state",state,"chapters",chapters);
    }
    synchronized void reset(boolean keepSeed,long now){
        SQLiteDatabase db=archive.getWritableDatabase();db.beginTransaction();
        try{
            db.delete("role_story_chapters",null,null);
            StoryBook local=read();
            local.reset(keepSeed,now);
            archive.storyStateInside(db,local.serialize());
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    synchronized JSONObject replaceFromText(String raw,long now)throws Exception{
        if(raw==null||raw.trim().isEmpty())throw new IllegalArgumentException("导入文件为空，原故事未改动");
        String trimmed=raw.trim();
        if(trimmed.startsWith("{")){
            JSONObject doc=new JSONObject(trimmed);
            if(!DriveApi.STORY_FORMAT.equals(doc.optString("format")))throw new IllegalArgumentException("JSON 格式不是角色故事导出文件（"+DriveApi.STORY_FORMAT+"）");
            return replaceSyncDocument(doc,now);
        }
        JSONObject parsed=StoryBook.parseMarkdownManuscript(trimmed,now);
        StoryBook local=read();
        JSONObject state=AutomationState.copy(local.root);
        String pSeed=parsed.optString("seed"),pCur=parsed.optString("current"),pSum=parsed.optString("summary");
        if(!pSeed.isEmpty())state.put("seed",pSeed);
        state.put("current",pCur);
        if(!pSum.isEmpty())state.put("summary",pSum);
        return replaceSyncDocument(JsonData.object("format",DriveApi.STORY_FORMAT,"state",state,"chapters",parsed.getJSONArray("chapters")),now);
    }
    synchronized JSONObject replaceSyncDocument(JSONObject remote,long now)throws Exception{
        if(remote==null||!DriveApi.STORY_FORMAT.equals(remote.optString("format")))throw new IllegalArgumentException("云端角色故事格式不符，原记录保留");
        StoryBook local=read();
        JSONObject rState=remote.optJSONObject("state");
        JSONArray rChapters=remote.optJSONArray("chapters");
        SQLiteDatabase db=archive.getWritableDatabase();db.beginTransaction();
        try{
            db.delete("role_story_chapters",null,null);
            java.util.Set<String> hashes=new java.util.HashSet<>();
            java.util.Set<Long> usedIds=new java.util.HashSet<>();
            long maxId=0;int total=0;
            if(rChapters!=null){
                for(int i=0;i<rChapters.length();i++){
                    JSONObject item=rChapters.optJSONObject(i);if(item==null)continue;
                    String content=item.optString("content").trim();
                    if(content.isEmpty())continue;
                    String hash=item.optString("hash");
                    if(hash.isEmpty())hash=AutomationState.hash(content.replaceAll("\\s+",""));
                    if(hash.isEmpty()||hashes.contains(hash))continue;
                    long id=item.optLong("id",0);
                    if(id<=0||usedIds.contains(id))id=++maxId;
                    else if(id>maxId)maxId=id;
                    long at=item.optLong("at",now);
                    JSONObject body=AutomationState.copy(item);body.remove("hash");body.put("id",id);body.put("at",at);body.put("content",content);
                    ContentValues row=new ContentValues();row.put("id",id);row.put("at",at);row.put("hash",hash);row.put("body",body.toString());
                    if(db.insertOrThrow("role_story_chapters",null,row)>=0){hashes.add(hash);usedIds.add(id);total++;}
                }
            }
            if(rState!=null){
                local.root.put("seed",rState.optString("seed"));
                local.root.put("current",rState.optString("current"));
                local.root.put("summary",rState.optString("summary"));
                local.root.put("enabled",rState.optBoolean("enabled",local.root.optBoolean("enabled",true)));
                if(rState.optInt("intervalHours",0)>0)local.root.put("intervalHours",rState.optInt("intervalHours"));
            }
            local.root.put("sequence",maxId);
            local.root.put("lastAt",total>0?now:0L);
            local.root.put("queued",false);
            local.root.put("inFlight",false);
            local.root.put("revision",local.revision()+1);
            local.root.put("status","已覆盖导入（共 "+total+" 章）");
            JSONArray recent=new JSONArray();
            try(Cursor c=db.rawQuery("SELECT body FROM role_story_chapters ORDER BY id DESC LIMIT 6",null)){
                java.util.ArrayList<JSONObject> tail=new java.util.ArrayList<>();
                while(c.moveToNext())tail.add(new JSONObject(c.getString(0)));
                java.util.Collections.reverse(tail);
                for(JSONObject item:tail)recent.put(item);
            }
            local.root.put("recent",recent);
            archive.storyStateInside(db,local.serialize());
            db.setTransactionSuccessful();
            return JsonData.object("total",total);
        }finally{db.endTransaction();}
    }
    synchronized JSONObject mergeSyncDocument(JSONObject remote)throws Exception{
        if(remote==null||!DriveApi.STORY_FORMAT.equals(remote.optString("format")))throw new IllegalArgumentException("云端角色故事格式不符，原记录保留");
        StoryBook local=read();
        JSONObject rState=remote.optJSONObject("state");
        JSONArray rChapters=remote.optJSONArray("chapters");
        int added=0;long maxId=local.root.optLong("sequence",0);
        SQLiteDatabase db=archive.getWritableDatabase();db.beginTransaction();
        try{
            java.util.Set<String> hashes=new java.util.HashSet<>();
            java.util.Set<Long> usedIds=new java.util.HashSet<>();
            try(Cursor c=db.rawQuery("SELECT id,hash FROM role_story_chapters",null)){
                while(c.moveToNext()){long id=c.getLong(0);usedIds.add(id);hashes.add(c.getString(1));if(id>maxId)maxId=id;}
            }
            if(rChapters!=null){
                for(int i=0;i<rChapters.length();i++){
                    JSONObject item=rChapters.optJSONObject(i);if(item==null)continue;
                    String content=item.optString("content");
                    String hash=item.optString("hash");
                    if(hash.isEmpty())hash=AutomationState.hash(content.replaceAll("\\s+",""));
                    if(hash.isEmpty()||hashes.contains(hash))continue;
                    long id=item.optLong("id",0);
                    if(id<=0||usedIds.contains(id))id=++maxId;
                    else if(id>maxId)maxId=id;
                    long at=item.optLong("at",System.currentTimeMillis());
                    JSONObject body=AutomationState.copy(item);body.remove("hash");body.put("id",id);body.put("at",at);
                    ContentValues row=new ContentValues();row.put("id",id);row.put("at",at);row.put("hash",hash);row.put("body",body.toString());
                    if(db.insertOrThrow("role_story_chapters",null,row)>=0){hashes.add(hash);usedIds.add(id);added++;}
                }
            }
            if(rState!=null){
                String lSeed=local.root.optString("seed").trim(),rSeed=rState.optString("seed").trim();
                long lRev=local.root.optLong("revision",0),rRev=rState.optLong("revision",0);
                long lLast=local.root.optLong("lastAt",0),rLast=rState.optLong("lastAt",0);
                boolean adoptRemote=lSeed.isEmpty()&&!rSeed.isEmpty()||(!rSeed.isEmpty()&&(rRev>lRev||(rRev==lRev&&rLast>lLast)));
                if(adoptRemote){
                    local.root.put("seed",rState.optString("seed"));
                    local.root.put("current",rState.optString("current"));
                    local.root.put("summary",rState.optString("summary"));
                    local.root.put("enabled",rState.optBoolean("enabled",true));
                    if(rState.optInt("intervalHours",0)>0)local.root.put("intervalHours",rState.optInt("intervalHours"));
                    if(rLast>lLast)local.root.put("lastAt",rLast);
                }else if(local.root.optString("summary").isEmpty()&&!rState.optString("summary").isEmpty()){
                    local.root.put("summary",rState.optString("summary"));
                }
                local.root.put("revision",Math.max(lRev,rRev)+(added>0||adoptRemote?1:0));
            }
            local.root.put("sequence",maxId);
            JSONArray recent=new JSONArray();
            try(Cursor c=db.rawQuery("SELECT body FROM role_story_chapters ORDER BY id DESC LIMIT 6",null)){
                java.util.ArrayList<JSONObject> tail=new java.util.ArrayList<>();
                while(c.moveToNext())tail.add(new JSONObject(c.getString(0)));
                java.util.Collections.reverse(tail);
                for(JSONObject item:tail)recent.put(item);
            }
            local.root.put("recent",recent);
            archive.storyStateInside(db,local.serialize());
            db.setTransactionSuccessful();
            return JsonData.object("added",added,"total",usedIds.size());
        }finally{db.endTransaction();}
    }
}

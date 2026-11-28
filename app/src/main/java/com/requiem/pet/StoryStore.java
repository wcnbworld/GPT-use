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
}

package com.requiem.pet;

import android.util.AtomicFile;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.content.ContentValues;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Worker only. Private, outside backups. Keep hashed keys and short translations, no images. */
final class GameTrStore {
    private final AtomicFile file;
    private static SQLiteDatabase translations;
    private static synchronized SQLiteDatabase open(File dir) {
        if(translations!=null) return translations;
        SQLiteDatabase db=SQLiteDatabase.openOrCreateDatabase(new File(dir,"game-tr-translations.db"),null);
        try {
            db.setMaximumSize(16L*1024*1024);
            db.execSQL("CREATE TABLE IF NOT EXISTS tr (seq INTEGER PRIMARY KEY, game TEXT NOT NULL, k TEXT UNIQUE NOT NULL, value TEXT NOT NULL)");
            db.execSQL("CREATE INDEX IF NOT EXISTS by_game ON tr(game,seq)");
            translations=db;
            return db;
        } catch(RuntimeException failure) {
            db.close();
            throw failure;
        }
    }
    private SQLiteDatabase db;
    private final LinkedHashMap<String,String> entries = new LinkedHashMap<>();
    GameTrStore(File dir) {
        try { db=open(dir); } catch(RuntimeException unavailable) { db=null; }
        file = new AtomicFile(new File(dir,"game-tr-cache.json"));
        try {
            JSONObject data = new JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
            Iterator<String> keys = data.keys();
            while (keys.hasNext() && entries.size()<256) {
                String key=keys.next();
                entries.put(key,data.getString(key));
            }
        } catch (Exception ignored) {}
    }
    private String id(String key) {
        try {
            byte[] bytes=MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            return new java.math.BigInteger(1,bytes).toString(16);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    String translation(String key) {
        String hash=id(key);
        if(db!=null) {
            try(Cursor cursor=db.rawQuery("SELECT value FROM tr WHERE k=?",new String[]{hash})) {
                if(cursor.moveToFirst()) return cursor.getString(0);
            } catch(RuntimeException ignored) {}
        }
        return entries.get(hash); // v0.2.311 cache
    }

    void saveTranslation(String game,String key,String value) {
        if(db==null || value.length()>800) return;
        try {
            String owner=id(game);
            ContentValues row=new ContentValues();
            row.put("game",owner);
            row.put("k",id(key));
            row.put("value",value);
            db.beginTransaction();
            try {
                db.insertWithOnConflict("tr",null,row,SQLiteDatabase.CONFLICT_REPLACE);
                db.execSQL("DELETE FROM tr WHERE game=? AND seq <= (SELECT seq FROM tr WHERE game=? ORDER BY seq DESC LIMIT 1 OFFSET 5000)",new Object[]{owner,owner});
                db.execSQL("DELETE FROM tr WHERE seq <= (SELECT seq FROM tr ORDER BY seq DESC LIMIT 1 OFFSET 10000)");
                db.setTransactionSuccessful();
            } finally { db.endTransaction(); }
        } catch(RuntimeException ignored) { /* Storage pressure must not interrupt translation. */ }
    }

    String get(String key) { return entries.get(id(key)); }
    void put(String key,String value) {
        String hash=id(key);
        if(value.length()>800 || value.equals(entries.get(hash))) return;
        entries.remove(hash);
        entries.put(hash,value);
        while(entries.size()>256) entries.remove(entries.keySet().iterator().next());
        FileOutputStream out=null;
        try {
            out=file.startWrite();
            out.write(new JSONObject(entries).toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(out);
        } catch(Exception e) { if(out!=null) file.failWrite(out); }
    }
}

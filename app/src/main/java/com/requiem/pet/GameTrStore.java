package com.requiem.pet;

import android.util.AtomicFile;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Worker only. Private, outside backups. Keep hashed keys and short translations, no images. */
final class GameTrStore {
    private final AtomicFile file;
    private final LinkedHashMap<String,String> entries = new LinkedHashMap<>();
    GameTrStore(File dir) {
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

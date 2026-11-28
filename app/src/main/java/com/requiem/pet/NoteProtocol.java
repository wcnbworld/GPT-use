package com.requiem.pet;

import org.json.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

/** Text-only notebook snapshots. Vector clocks distinguish old snapshots from concurrent edits. */
final class NoteProtocol {
    static final String FORMAT="requiem-notes-v1";
    static final int MAX_BYTES=16*1024*1024,MAX_RECORDS=1500,MAX_NOTES=500,MAX_TEXT=20000;
    static JSONObject copy(JSONObject row){try{return new JSONObject(row.toString());}catch(JSONException e){throw new IllegalArgumentException("笔记数据无效");}}
    private static Set<String> keys(JSONObject object){Set<String> keys=new HashSet<>();Iterator<String> it=object.keys();while(it.hasNext())keys.add(it.next());return keys;}
    static String folder(String raw){String value=raw==null?"":raw.trim();if(value.length()>100||value.contains("\\")||value.startsWith("/")||value.endsWith("/")||value.contains("//"))throw new IllegalArgumentException("文件夹需为相对路径，最多100字");for(String part:value.split("/"))if(part.equals(".")||part.equals(".."))throw new IllegalArgumentException("文件夹路径无效");return value;}
    static void touch(JSONObject row,String device,long now){
        JSONObject clock=row.optJSONObject("clock");clock=clock==null?new JSONObject():copy(clock);
        if(clock.length()>=64&&!clock.has(device))throw new IllegalArgumentException("笔记关联设备过多，请另存笔记");
        long next=clock.optLong(device)+1;if(next>1000000000000L)throw new IllegalArgumentException("笔记版本超出限制");
        try{clock.put(device,next);row.put("clock",clock).put("updated",Math.max(now,row.optLong("updated")+1));}catch(JSONException e){throw new IllegalArgumentException("笔记版本写入失败");}
    }
    static JSONObject note(JSONObject raw)throws JSONException{
        if(!(raw.get("id") instanceof String)||!(raw.get("text") instanceof String)||(raw.has("folder")&&!(raw.get("folder") instanceof String)))throw new IllegalArgumentException("笔记标识、正文和文件夹必须为文字");
        String id=raw.getString("id");if(!id.matches("[a-zA-Z0-9_-]{1,80}"))throw new IllegalArgumentException("笔记标识无效");
        boolean deleted=bool(raw,"deleted",false);String text=raw.getString("text");if(text.length()>MAX_TEXT||(!deleted&&text.trim().isEmpty()))throw new IllegalArgumentException("笔记正文需为1–20000字");
        long created=positive(raw,"created"),updated=positive(raw,"updated");
        JSONArray tags=raw.getJSONArray("tags");if(tags.length()>8)throw new IllegalArgumentException("笔记标签过多");
        JSONArray cleanTags=new JSONArray();Set<String> seen=new HashSet<>();for(int i=0;i<tags.length();i++){Object value=tags.get(i);if(!(value instanceof String)||((String)value).isEmpty()||((String)value).length()>20)throw new IllegalArgumentException("笔记标签无效");if(seen.add((String)value))cleanTags.put(value);}
        JSONObject clock=raw.getJSONObject("clock");if(clock.length()<1||clock.length()>64)throw new IllegalArgumentException("笔记版本向量无效");JSONObject cleanClock=new JSONObject();List<String> keys=new ArrayList<>(keys(clock));Collections.sort(keys);for(String key:keys){if(!key.matches("[a-zA-Z0-9_-]{1,80}"))throw new IllegalArgumentException("笔记设备标识无效");long n=positive(clock,key);if(n>1000000000000L)throw new IllegalArgumentException("笔记版本无效");cleanClock.put(key,n);}
        return JsonData.object("id",id,"text",text,"folder",folder(raw.optString("folder","")),"tags",cleanTags,"pinned",bool(raw,"pinned",false),"created",created,"updated",updated,"deleted",deleted,"clock",cleanClock);
    }
    private static boolean bool(JSONObject o,String key,boolean fallback)throws JSONException{if(!o.has(key))return fallback;if(!(o.get(key) instanceof Boolean))throw new IllegalArgumentException("笔记布尔字段无效");return o.getBoolean(key);}
    private static long positive(JSONObject o,String key)throws JSONException{Object n=o.get(key);if(!(n instanceof Integer)&&!(n instanceof Long))throw new IllegalArgumentException("笔记时间或序号必须为整数");long v=((Number)n).longValue();if(v<1||v>9007199254740991L)throw new IllegalArgumentException("笔记时间或序号无效");return v;}
    static JSONObject document(JSONArray rows)throws JSONException{JSONObject doc=JsonData.object("format",FORMAT,"created_at",Instant.now().toString(),"notes",rows);return validate(doc);}
    static JSONObject parse(byte[] bytes)throws Exception{if(bytes.length>MAX_BYTES)throw new IllegalArgumentException("笔记同步文件超过16 MiB");String json=StandardCharsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(bytes)).toString();return validate(new JSONObject(json));}
    static JSONObject validate(JSONObject raw)throws JSONException{
        if(!FORMAT.equals(raw.getString("format")))throw new IllegalArgumentException("笔记备份格式不支持；未更改本地数据");
        try{java.time.OffsetDateTime.parse(raw.getString("created_at"));}catch(Exception invalid){throw new IllegalArgumentException("笔记备份时间无效");}
        JSONArray rows=raw.getJSONArray("notes"),clean=new JSONArray();if(rows.length()>MAX_RECORDS)throw new IllegalArgumentException("笔记及删除记录超过1500条");Set<String> ids=new HashSet<>();int visible=0;
        for(int i=0;i<rows.length();i++){JSONObject item=note(rows.getJSONObject(i));if(!ids.add(item.getString("id")))throw new IllegalArgumentException("笔记备份含重复标识");if(!item.getBoolean("deleted"))visible++;clean.put(item);}if(visible>MAX_NOTES)throw new IllegalArgumentException("笔记超过500篇，未丢弃任何内容");
        JSONObject result=JsonData.object("format",FORMAT,"created_at",raw.getString("created_at"),"notes",clean);if(result.toString().getBytes(StandardCharsets.UTF_8).length>MAX_BYTES)throw new IllegalArgumentException("笔记同步文件超过16 MiB");return result;
    }
    /** 1: a follows b, -1: b follows a, 0: same version, 2: concurrent. */
    static int compare(JSONObject a,JSONObject b){Set<String> devices=new HashSet<>(keys(a));devices.addAll(keys(b));boolean greater=false,less=false;for(String key:devices){long x=a.optLong(key),y=b.optLong(key);greater|=x>y;less|=x<y;}return greater&&less?2:greater?1:less?-1:0;}
    private static JSONObject joined(JSONObject a,JSONObject b){JSONObject out=copy(a);try{for(String key:keys(b))out.put(key,Math.max(out.optLong(key),b.optLong(key)));}catch(JSONException e){throw new IllegalArgumentException("笔记版本合并失败");}return out;}
    static String stable(JSONObject o){List<String> keys=new ArrayList<>(keys(o));Collections.sort(keys);StringBuilder s=new StringBuilder();for(String key:keys){Object value=o.opt(key);s.append(JSONObject.quote(key)).append(':').append(value instanceof JSONObject?stable((JSONObject)value):String.valueOf(value)).append(';');}return s.toString();}
    static JSONObject merge(JSONObject left,JSONObject right)throws JSONException{
        JSONArray a=validate(left).getJSONArray("notes"),b=validate(right).getJSONArray("notes");TreeMap<String,JSONObject> rows=new TreeMap<>();for(int i=0;i<a.length();i++){JSONObject r=a.getJSONObject(i);rows.put(r.getString("id"),r);}int conflicts=0;
        // Inputs are canonicalized. Concurrent versions converge regardless of sync direction.
        for(int i=0;i<b.length();i++){
            JSONObject incoming=b.getJSONObject(i);String id=incoming.getString("id");JSONObject local=rows.get(id);if(local==null){rows.put(id,incoming);continue;}
            int order=compare(local.getJSONObject("clock"),incoming.getJSONObject("clock"));
            if(order==0){if(!stable(local).equals(stable(incoming)))throw new IllegalArgumentException("同版本笔记内容冲突，原数据保留");continue;}
            if(order==1)continue;if(order==-1){rows.put(id,incoming);continue;}
            JSONObject clock=joined(local.getJSONObject("clock"),incoming.getJSONObject("clock"));
            JSONObject winner=local,loser=incoming;if(local.getLong("updated")<incoming.getLong("updated")||(local.getLong("updated")==incoming.getLong("updated")&&stable(local).compareTo(stable(incoming))<0)){winner=incoming;loser=local;}
            // A concurrent edit is preserved even if the other device deleted the original.
            JSONObject merged=copy(winner);merged.put("clock",clock);rows.put(id,merged);
            if(!loser.getBoolean("deleted")&&!sameContent(winner,loser)){
                JSONObject conflict=copy(loser);String conflictId=UUID.nameUUIDFromBytes((id+stable(loser)).getBytes(StandardCharsets.UTF_8)).toString();
                conflict.put("id",conflictId).put("clock",clock).put("updated",Math.max(winner.getLong("updated"),loser.getLong("updated")));
                String body=conflict.getString("text"),suffix="（冲突副本）";int at=body.indexOf('\n');String title=at<0?body:body.substring(0,at);String content=title.length()+suffix.length()>MAX_TEXT?body: title+suffix+(at<0?"":body.substring(at));if(content.length()<=MAX_TEXT)conflict.put("text",content);
                if(!rows.containsKey(conflictId)){rows.put(conflictId,conflict);conflicts++;}
            }
        }
        JSONArray result=new JSONArray();for(JSONObject row:rows.values())result.put(row);JSONObject doc=document(result);doc.put("conflicts",conflicts);return doc;
    }
    private static boolean sameContent(JSONObject a,JSONObject b){return a.optString("text").equals(b.optString("text"))&&a.optString("folder").equals(b.optString("folder"))&&a.optJSONArray("tags").toString().equals(b.optJSONArray("tags").toString())&&a.optBoolean("pinned")==b.optBoolean("pinned")&&a.optBoolean("deleted")==b.optBoolean("deleted");}
}

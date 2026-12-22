package com.requiem.pet;

import org.json.*;
import java.util.UUID;

/** Persistent task state independent of Android scheduling. Delivery is claimed once before notifying. */
final class TaskBook {
    private JSONArray items;
    private final String device;
    TaskBook(String raw){this(raw,"local-test");}
    TaskBook(String raw,String device){this.device=device;try{items=new JSONArray(raw);for(int i=0;i<items.length();i++){JSONObject row=items.getJSONObject(i);if("note".equals(row.optString("kind"))&&!row.has("clock"))NoteProtocol.touch(row,device,Math.max(1,row.optLong("created",1)));}}catch(Exception e){throw new IllegalArgumentException("待办数据读取失败，未覆盖原数据");}}
    JSONArray items(){return JsonData.copy(items);}
    String encoded(){return items.toString();}
    JSONObject add(TaskCommand command,long now){
        int same=0;for(int i=0;i<items.length();i++)if("note".equals(items.optJSONObject(i).optString("kind"))=="note".equals(command.kind))same++;
        if(same>=("note".equals(command.kind)?NoteProtocol.MAX_NOTES:100))throw new IllegalArgumentException("note".equals(command.kind)?"最多保存500篇笔记":"最多保存100条事项，请先删除已完成事项");
        String kind=validKind(command.kind);
        if(kind.equals("alarm")&&command.due<=0)throw new IllegalArgumentException("闹钟需要响铃时间");
        JSONObject item=JsonData.object("id",UUID.randomUUID().toString(),"text",content(command.text,kind),"kind",kind,"tags",tags(command.tags),"due",command.due,"created",now,"done",false,"delivered",false);
        if(command.kind.equals("note")&&command.due!=0)throw new IllegalArgumentException("笔记不设置闹钟，请选择待办");
        if(kind.equals("todo"))try{item.put("reminderMode","silent");}catch(JSONException e){throw new IllegalStateException(e);}
        if(kind.equals("note"))NoteProtocol.touch(item,device,now);
        items.put(item);return item;
    }
    private static String validKind(String kind){if(!"todo".equals(kind)&&!"note".equals(kind)&&!"alarm".equals(kind))throw new IllegalArgumentException("请选择待办、笔记或闹钟");return kind;}
    private static String content(String raw,String kind){String text=raw==null?"":raw.trim();int limit=kind.equals("note")?NoteProtocol.MAX_TEXT:200;if(text.isEmpty()||text.length()>limit)throw new IllegalArgumentException("内容需为1到"+limit+"字");return text;}
    static JSONArray tags(String raw){
        java.util.LinkedHashSet<String> values=new java.util.LinkedHashSet<>();
        if(raw!=null)for(String value:raw.split("[,，\\n]")){String tag=value.trim();if(tag.isEmpty())continue;if(tag.length()>20)throw new IllegalArgumentException("每个标签最多20字");values.add(tag);}
        if(values.size()>8)throw new IllegalArgumentException("每条内容最多8个标签");return new JSONArray(values);
    }
    JSONObject upsertPinnedNote(String id,String text,String rawTags,String folder,long now){
        String cleanText=content(text,"note");
        JSONArray cleanTags=tags(rawTags);
        String cleanFolder=NoteProtocol.folder(folder);
        JSONObject item=find(id);
        if(item==null){
            int notes=0;for(int i=0;i<items.length();i++)if("note".equals(items.optJSONObject(i).optString("kind")))notes++;
            if(notes>=NoteProtocol.MAX_NOTES)throw new IllegalArgumentException("最多保存500篇笔记");
            item=JsonData.object("id",id,"text",cleanText,"kind","note","tags",cleanTags,"folder",cleanFolder,"pinned",true,"due",0L,"created",now,"done",false,"delivered",false);
            NoteProtocol.touch(item,device,now);
            items.put(item);
            return item;
        }
        if(!"note".equals(item.optString("kind")))throw new IllegalArgumentException("置顶故事笔记标识冲突");
        try{
            boolean changed=!cleanText.equals(item.optString("text"))
                ||!cleanFolder.equals(item.optString("folder"))
                ||!cleanTags.toString().equals(item.optJSONArray("tags")==null?"[]":item.optJSONArray("tags").toString())
                ||!item.optBoolean("pinned");
            if(changed){
                item.put("text",cleanText).put("tags",cleanTags).put("folder",cleanFolder).put("pinned",true);
                NoteProtocol.touch(item,device,now);
            }
        }catch(JSONException e){throw new IllegalStateException(e);}
        return item;
    }
    void edit(String id,String text,String rawTags){
        JSONObject item=find(id);if(item==null)throw new IllegalArgumentException("该内容已不存在，请刷新");
        String value=content(text,item.optString("kind","todo"));JSONArray labels=tags(rawTags);
        try{item.put("text",value);item.put("tags",labels);if("note".equals(item.optString("kind")))NoteProtocol.touch(item,device,System.currentTimeMillis());}catch(JSONException e){throw new IllegalStateException(e);}
    }
    static String reminderMode(JSONObject row){return !row.has("reminderMode")||"ring".equals(row.optString("reminderMode"))?"ring":"silent";}
    static String validMode(String mode){if(!"silent".equals(mode)&&!"ring".equals(mode))throw new IllegalArgumentException("请选择静音通知或响铃通知");return mode;}
    void updateTodo(String id,String text,String rawTags,long due,String mode,long now){
        JSONObject row=find(id);if(row==null||!"todo".equals(row.optString("kind")))throw new IllegalArgumentException("待办不存在，请刷新列表");
        String value=content(text,"todo");JSONArray labels=tags(rawTags);validMode(mode);
        if(due>0&&row.optLong("due")>0&&due/60000==row.optLong("due")/60000)due=row.optLong("due");
        if(due<0||due>0&&due!=row.optLong("due")&&due<=now)throw new IllegalArgumentException("请选择未来的提醒时间");
        try{if(due!=row.optLong("due"))row.put("delivered",false);row.put("text",value).put("tags",labels).put("due",due).put("reminderMode",mode);}catch(JSONException e){throw new IllegalStateException(e);}
    }
    void folder(String id,String value){JSONObject row=find(id);if(row==null||!"note".equals(row.optString("kind")))throw new IllegalArgumentException("找不到笔记");value=NoteProtocol.folder(value);try{if(!value.equals(row.optString("folder"))){row.put("folder",value);NoteProtocol.touch(row,device,System.currentTimeMillis());}}catch(JSONException e){throw new IllegalArgumentException("文件夹保存失败");}}
    JSONObject find(String id){for(int i=0;i<items.length();i++){JSONObject item=items.optJSONObject(i);if(item!=null&&id.equals(item.optString("id")))return item;}return null;}
    void change(String id,String operation){
        JSONObject item=find(id);if(item==null)throw new IllegalArgumentException("这条事项已不存在，请刷新");
        if(operation.equals("delete")){JSONArray next=new JSONArray();for(int i=0;i<items.length();i++){JSONObject row=items.optJSONObject(i);if(row!=null&&!id.equals(row.optString("id")))next.put(row);}items=next;return;}
        if(operation.equals("pin")||operation.equals("unpin")){
            if(!item.optString("kind").equals("note"))throw new IllegalArgumentException("只有笔记可以置顶");
            try{item.put("pinned",operation.equals("pin"));NoteProtocol.touch(item,device,System.currentTimeMillis());}catch(JSONException e){throw new IllegalStateException(e);}return;
        }
        if(!operation.equals("done")&&!operation.equals("undo"))throw new IllegalArgumentException("事项操作无效");
        try{item.put("done",operation.equals("done"));}catch(JSONException e){throw new IllegalStateException(e);}
    }
    JSONObject claim(String id,long now){
        JSONObject item=find(id);if(item==null||item.optBoolean("done")||item.optBoolean("delivered")||item.optLong("due")<=0||item.optLong("due")>now)return null;
        try{item.put("delivered",true);}catch(JSONException e){throw new IllegalStateException(e);}return item;
    }
}

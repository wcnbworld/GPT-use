package com.requiem.pet;

import org.json.*;
import java.nio.charset.*;
import java.time.*;
import java.time.format.*;
import java.util.*;

/** Cross-device wire whitelist. No database IDs, account tokens or model configuration. */
final class CloudProtocol {
    static final String FORMAT="requiem-backup-v1";
    static final int MAX_BYTES=32*1024*1024,MAX_MESSAGES=100000;
    static final ZoneId MESSAGE_ZONE=ZoneId.of("Asia/Shanghai");
    static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);
    static String id(){return UUID.randomUUID().toString().replace("-","");}
    static String text(JSONObject object,String key,int limit,boolean empty)throws JSONException{
        Object value=object.opt(key);
        if(!(value instanceof String)||(!empty&&((String)value).isEmpty())||((String)value).codePointCount(0,((String)value).length())>limit)
            throw new IllegalArgumentException("备份格式错误："+key+" 类型或长度不符合要求");
        return (String)value;
    }
    static long positive(JSONObject object,String key){Object value=object.opt(key);
        if(!(value instanceof Integer||value instanceof Long)||((Number)value).longValue()<1)
            throw new IllegalArgumentException("备份格式错误："+key+" 必须是正整数");return ((Number)value).longValue();}
    static JSONObject settings(JSONObject raw)throws JSONException{
        String persona=text(raw,"persona",8000,true);
        if(!(raw.opt("proactive_enabled") instanceof Boolean))throw new IllegalArgumentException("备份格式错误：问候开关必须是布尔值");
        return JsonData.object("persona",persona,"proactive_enabled",raw.getBoolean("proactive_enabled"),"idle_seconds",positive(raw,"idle_seconds"),"cooldown_seconds",positive(raw,"cooldown_seconds"));
    }
    static JSONObject message(JSONObject raw)throws JSONException{
        String sync=text(raw,"sync_id",64,false),role=text(raw,"role",16,false),content=text(raw,"content",MAX_BYTES,true),time=text(raw,"time",64,false),device=text(raw,"origin_device",64,false);
        if(!role.equals("user")&&!role.equals("assistant"))throw new IllegalArgumentException("备份格式错误：消息角色仅接受 user、assistant");
        if(sync.indexOf('\0')>=0||device.indexOf('\0')>=0)throw new IllegalArgumentException("备份格式错误：标识含非法字符");
        try{if(!time.matches("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}")||LocalDateTime.parse(time,TIME).getYear()<1)throw new IllegalArgumentException();}catch(Exception invalid){throw new IllegalArgumentException("备份格式错误：消息时间应为 YYYY-MM-DD HH:mm:ss（北京时间）");}
        return JsonData.object("sync_id",sync,"role",role,"content",content,"time",time,"origin_device",device,"origin_order",positive(raw,"origin_order"));
    }
    static JSONObject parse(byte[] bytes)throws Exception{
        if(bytes.length>MAX_BYTES)throw new IllegalArgumentException("备份超过32 MiB，未恢复任何数据");
        String json=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        boolean quoted=false,escaped=false;int depth=0;
        for(int i=0;i<json.length();i++){char c=json.charAt(i);if(quoted){if(escaped)escaped=false;else if(c=='\\')escaped=true;else if(c=='"')quoted=false;}
            else if(c=='"')quoted=true;else if(c=='{'||c=='['){if(++depth>32)throw new IllegalArgumentException("备份JSON嵌套过深");}else if(c=='}'||c==']')depth--;}
        try{return validate(new JSONObject(json));}catch(JSONException invalid){throw new IllegalArgumentException("备份不是有效的 requiem-backup-v1 JSON");}
    }
    static JSONObject validate(JSONObject raw)throws Exception{
        if(!FORMAT.equals(raw.opt("format")))throw new IllegalArgumentException("备份格式不支持，仅接受 requiem-backup-v1");
        String at=text(raw,"created_at",64,false),device=text(raw,"device",64,false);
        try{OffsetDateTime.parse(at);}catch(Exception invalid){throw new IllegalArgumentException("备份创建时间必须是带时区的 ISO 8601 时间");}
        JSONObject memory=raw.getJSONObject("memory");JSONArray incoming=memory.getJSONArray("messages"),pins=memory.getJSONArray("pins");
        if(incoming.length()>MAX_MESSAGES)throw new IllegalArgumentException("备份消息超过100000条，未恢复任何数据");
        String summary=text(memory,"summary",12000,true);JSONArray clean=new JSONArray(),cleanPins=new JSONArray();Map<String,JSONObject> ids=new HashMap<>();
        for(int i=0;i<incoming.length();i++){
            JSONObject item=message(incoming.getJSONObject(i)),old=ids.get(item.getString("sync_id"));
            if(old!=null){if(conflict(old,item))throw new IllegalArgumentException("备份内部存在同 sync_id 不同内容的冲突，未恢复任何数据");continue;}
            ids.put(item.getString("sync_id"),item);clean.put(item);
        }
        if(pins.length()>30)throw new IllegalArgumentException("备份置顶记忆超过30条");
        for(int i=0;i<pins.length();i++){Object pin=pins.opt(i);if(!(pin instanceof String)||((String)pin).codePointCount(0,((String)pin).length())>300)throw new IllegalArgumentException("备份置顶记忆必须是最多300字的文本");cleanPins.put(pin);}
        JSONObject result=JsonData.object("format",FORMAT,"created_at",at,"device",device,"memory",JsonData.object("messages",clean,"summary",summary,"pins",cleanPins),"settings",settings(raw.getJSONObject("settings")));
        if(result.toString().getBytes(StandardCharsets.UTF_8).length>MAX_BYTES)throw new IllegalArgumentException("备份超过32 MiB");return result;
    }
    static boolean conflict(JSONObject a,JSONObject b){return !a.optString("role").equals(b.optString("role"))||!a.optString("content").equals(b.optString("content"));}
    private static boolean containsSummary(String whole,String part){return whole.equals(part)||whole.startsWith(part+"\n\n")||whole.endsWith("\n\n"+part)||whole.contains("\n\n"+part+"\n\n");}
    static Map<String,String> categories(JSONArray messages){
        Map<String,String> perDevice=new HashMap<>(),result=new HashMap<>();
        for(int i=0;i<messages.length();i++){JSONObject row=messages.optJSONObject(i);String device=row.optString("origin_device");
            if("user".equals(row.optString("role")))perDevice.put(device,row.optString("content").startsWith("[主动陪伴] ")?"proactive":"chat");
            result.put(row.optString("sync_id"),perDevice.getOrDefault(device,"chat"));}
        return result;
    }
    static JSONObject merge(JSONObject local,JSONObject remote)throws Exception{
        local=validate(local);remote=validate(remote);
        Map<String,JSONObject> messages=new HashMap<>();JSONArray localMessages=local.getJSONObject("memory").getJSONArray("messages"),incoming=remote.getJSONObject("memory").getJSONArray("messages");
        for(int i=0;i<localMessages.length();i++){JSONObject row=localMessages.getJSONObject(i);messages.put(row.getString("sync_id"),row);}
        int added=0;
        for(int i=0;i<incoming.length();i++){JSONObject row=incoming.getJSONObject(i),old=messages.get(row.getString("sync_id"));
            if(old!=null){if(conflict(old,row))throw new IllegalArgumentException("同 sync_id 的角色或内容冲突，未恢复任何数据");}
            else{messages.put(row.getString("sync_id"),row);added++;}}
        if(messages.size()>MAX_MESSAGES)throw new IllegalArgumentException("合并后超过100000条消息，本地和云端原数据均保留");
        List<JSONObject> sorted=new ArrayList<>(messages.values());sorted.sort(Comparator.comparing((JSONObject x)->x.optString("time")).thenComparing(x->x.optString("origin_device")).thenComparingLong(x->x.optLong("origin_order")).thenComparing(x->x.optString("sync_id")));
        JSONArray all=new JSONArray();for(JSONObject row:sorted)all.put(row);
        String a=local.getJSONObject("memory").getString("summary"),b=remote.getJSONObject("memory").getString("summary");
        // Keep both whole summaries, with an explicit boundary. Reimport of the same component is idempotent.
        String summary=a;
        if(!b.isEmpty()&&!a.equals(b)&&!containsSummary(a,b))summary=a.isEmpty()||containsSummary(b,a)?b:a+"\n\n"+b;
        if(summary.codePointCount(0,summary.length())>12000)throw new IllegalArgumentException("合并后摘要超过12000字，未修改本地数据");
        LinkedHashSet<String> pins=new LinkedHashSet<>();
        for(JSONObject document:new JSONObject[]{local,remote}){JSONArray list=document.getJSONObject("memory").getJSONArray("pins");for(int i=0;i<list.length();i++)pins.add(list.getString(i));}
        if(pins.size()>30)throw new IllegalArgumentException("合并后置顶记忆超过30条，未修改本地数据；请先整理置顶记忆");
        JSONObject merged=validate(JsonData.object("format",FORMAT,"created_at",Instant.now().toString(),"device",local.getString("device"),"memory",JsonData.object("messages",all,"summary",summary,"pins",new JSONArray(pins)),"settings",local.getJSONObject("settings")));
        return JsonData.object("document",merged,"added",added,"created_at",remote.getString("created_at"),"device",remote.getString("device"),"total",all.length(),"pins",pins.size());
    }
}

package com.requiem.pet;
import org.json.*;
import java.util.*;
import java.text.Normalizer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;

/** Merchant/product facts only; no order identifiers, addresses or financial details. */
final class PurchaseBook {
    private JSONArray records=new JSONArray(),recent=new JSONArray();
    private String lastResult="尚未收到明确购买结果";
    String lastResult(){return lastResult;}
    static final long DEDUP_MS=6*60*60*1000L;
    PurchaseBook(String saved){try{JSONObject root=new JSONObject(saved);JSONArray rows=root.optJSONArray("records"),seen=root.optJSONArray("recent");Map<String,String> migratedKeys=new HashMap<>();
        if(rows!=null)for(int i=0;i<rows.length()&&records.length()<30;i++){
            JSONObject row=rows.optJSONObject(i);if(row!=null&&PurchaseObservation.name(row.optString("merchant"),40)&&PurchaseObservation.name(row.optString("product"),60)){migratedKeys.put(row.optString("key"),key(row.optString("merchant"),row.optString("product")));records.put(JsonData.object("key",key(row.optString("merchant"),row.optString("product")),"memoryId",row.optString("memoryId"),"merchant",row.optString("merchant"),"product",row.optString("product"),"count",Math.max(1,row.optInt("count",1)),"days",safeDays(row.optJSONArray("days")),"repeated",row.optBoolean("repeated")));}}
        if(seen!=null)for(int i=Math.max(0,seen.length()-100);i<seen.length();i++){JSONObject row=seen.optJSONObject(i);if(row!=null&&row.optString("key").matches("[a-f0-9]{64}"))recent.put(JsonData.object("key",migratedKeys.getOrDefault(row.optString("key"),row.optString("key")),"at",row.optLong("at")));}
    }catch(Exception ignored){}}
    private static JSONArray safeDays(JSONArray raw){
        JSONArray days=new JSONArray();Set<String> unique=new HashSet<>();
        if(raw!=null)for(int i=0;i<raw.length()&&days.length()<3;i++){
            String day=raw.optString(i);try{LocalDate.parse(day);if(unique.add(day))days.put(day);}catch(Exception invalid){}
        }return days;
    }
    private static String[] names(JSONObject item){
        if(!"purchase".equals(item.optString("source")))return null;
        java.util.regex.Matcher match=java.util.regex.Pattern.compile("^(已购买|重复购买倾向)：店家「([^「」]{1,40})」；商品「([^「」]{1,60})」(?:（不代表口味喜好）)?$").matcher(item.optString("text"));
        if(!match.matches()||!PurchaseObservation.name(match.group(2),40)||!PurchaseObservation.name(match.group(3),60))return null;
        return new String[]{match.group(2),match.group(3)};
    }
    /** Recover missing links and collapse purchase-owned duplicates; never fuzzy-match products. */
    int consolidate(MemoryBook memory){
        prune(memory);JSONArray items=memory.snapshot().optJSONArray("items");
        Map<String,java.util.List<JSONObject>> groups=new LinkedHashMap<>();
        for(int i=0;i<items.length();i++){
            JSONObject item=items.optJSONObject(i);String[] pair=names(item);if(pair==null)continue;
            groups.computeIfAbsent(key(pair[0],pair[1]),ignored->new ArrayList<>()).add(item);
        }
        JSONArray next=new JSONArray();Set<String> handled=new HashSet<>();int removed=0;
        for(Map.Entry<String,java.util.List<JSONObject>> group:groups.entrySet()){
            java.util.List<JSONObject> rows=group.getValue();JSONObject target=rows.get(0);String[] pair=names(target);
            Set<String> ids=new HashSet<>(),duplicates=new HashSet<>();long at=0;int count=1;boolean repeated=false;
            for(JSONObject row:rows){ids.add(row.optString("id"));at=Math.max(at,row.optLong("updatedAt"));
                count=Math.max(count,row.optInt("purchaseCount",1));repeated|=row.optString("text").startsWith("重复购买倾向：");
                if(row!=target)duplicates.add(row.optString("id"));}
            JSONArray rawDays=new JSONArray();
            for(int i=0;i<records.length();i++){
                JSONObject record=records.optJSONObject(i);
                if(!ids.contains(record.optString("memoryId")))continue;
                count=Math.max(count,record.optInt("count",1));
                JSONArray days=record.optJSONArray("days");if(days!=null)for(int n=0;n<days.length();n++)rawDays.put(days.optString(n));
            }
            JSONArray days=safeDays(rawDays);count=Math.max(count,days.length());repeated|=days.length()>=3;
            String text=(repeated?"重复购买倾向：":"已购买：")+"店家「"+pair[0]+"」；商品「"+pair[1]+"」"+(repeated?"（不代表口味喜好）":"");
            try{
                removed+=memory.purchaseGroup(target.optString("id"),duplicates,text,repeated?"preference":"other",Math.min(999,count),days.length(),at);
                next.put(JsonData.object("key",group.getKey(),"memoryId",target.optString("id"),"merchant",pair[0],"product",pair[1],"count",Math.min(999,count),"days",days,"repeated",repeated));
                handled.addAll(ids);
            }catch(IllegalArgumentException ignored){}
        }
        // Keep valid legacy purchase entries whose text doesn't match the controlled template.
        for(int i=0;i<records.length();i++)if(!handled.contains(records.optJSONObject(i).optString("memoryId")))next.put(records.opt(i));
        records=next;return removed;
    }
    void prune(MemoryBook memory){JSONArray items=memory.snapshot().optJSONArray("items");for(int i=records.length()-1;i>=0;i--){String id=records.optJSONObject(i).optString("memoryId");boolean exists=false;for(int n=0;n<items.length();n++)if(id.equals(items.optJSONObject(n).optString("id"))&&"purchase".equals(items.optJSONObject(n).optString("source")))exists=true;if(!exists)records.remove(i);}}
    String serialize(){return JsonData.object("records",records,"recent",recent).toString();}
    private static String normalized(String value){return Normalizer.normalize(value,Normalizer.Form.NFKC).replaceAll("[\\s\\p{Z}「」『』“”‘’，,。；;：:！？!?、（）()]", "").toLowerCase(Locale.ROOT);}
    private static String key(String merchant,String product){try{String raw=new JSONArray().put(normalized(merchant)).put(normalized(product)).toString();byte[] hash=MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));StringBuilder s=new StringBuilder();for(byte b:hash)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}catch(Exception impossible){throw new IllegalStateException(impossible);}}
    int observe(PurchaseObservation observation,MemoryBook memory,long revision,long now){return observe(observation,memory,revision,now,false);}
    int confirmedByUser(PurchaseObservation observation,MemoryBook memory,long revision,long now){return observe(observation,memory,revision,now,true);}
    private int observe(PurchaseObservation observation,MemoryBook memory,long revision,long now,boolean explicit){
        lastResult="未写入：购买结果、自动记忆开关或记忆版本不满足条件";
        if(observation==null||(!explicit&&!memory.automatic())||memory.revision()!=revision)return 0;
        consolidate(memory);int written=0,duplicates=0,protectedItems=0,failed=0;String day=Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toString();
        for(String product:observation.products){
            String fingerprint=key(observation.merchant,product);boolean duplicate=false;
            for(int i=0;i<recent.length();i++){JSONObject seen=recent.optJSONObject(i);if(fingerprint.equals(seen.optString("key"))&&now-seen.optLong("at")<DEDUP_MS)duplicate=true;}
            if(duplicate){duplicates++;continue;}
            JSONObject old=null;int index=-1;for(int i=0;i<records.length();i++)if(fingerprint.equals(records.optJSONObject(i).optString("key"))){old=records.optJSONObject(i);index=i;break;}
            int count=old==null?1:Math.min(999,old.optInt("count",1)+1);JSONArray days=old==null?new JSONArray():JsonData.copy(old.optJSONArray("days"));boolean had=false;for(int i=0;i<days.length();i++)if(day.equals(days.optString(i)))had=true;if(!had&&days.length()<3)days.put(day);
            boolean repeated=days.length()>=3||(old!=null&&old.optBoolean("repeated"));
            String text=(repeated?"重复购买倾向：":"已购买：")+"店家「"+observation.merchant+"」；商品「"+product+"」"+(repeated?"（不代表口味喜好）":"");
            try{
                String id=memory.save(old==null?"":old.optString("memoryId"),text,repeated?"preference":"other","purchase",now);
                boolean owned=false;JSONArray rows=memory.snapshot().optJSONArray("items");for(int n=0;n<rows.length();n++)if(id.equals(rows.optJSONObject(n).optString("id"))&&"purchase".equals(rows.optJSONObject(n).optString("source")))owned=true;
                if(owned)memory.purchaseGroup(id,Collections.emptySet(),text,repeated?"preference":"other",count,days.length(),now);
                if(!owned){protectedItems++;recent.put(JsonData.object("key",fingerprint,"at",now));while(recent.length()>100)recent.remove(0);continue;}
                JSONObject entry=JsonData.object("key",fingerprint,"memoryId",id,"merchant",observation.merchant,"product",product,"count",count,"days",days,"repeated",repeated);
                if(index<0)records.put(entry);else records.put(index,entry);
                recent.put(JsonData.object("key",fingerprint,"at",now));while(recent.length()>100)recent.remove(0);written++;
            }catch(IllegalArgumentException|JSONException ignored){failed++;/* Full/deleted memories are never replaced. */}
        }
        lastResult="已确认购买：新增或更新"+written+"项"+(duplicates>0?"，已有"+duplicates+"项（6小时内去重，未重复增加）":"")+(protectedItems>0?"，"+protectedItems+"项受手动记忆保护":"")+(failed>0?"，"+failed+"项未写入（"+(memory.snapshot().optJSONArray("items").length()>=30?"长期记忆已满，请整理后重新记录":"记忆写入失败，请重试")+")":"")+"。可刷新长期记忆核对。";
        return written;
    }
    void forget(String id){for(int i=records.length()-1;i>=0;i--)if(id.equals(records.optJSONObject(i).optString("memoryId")))records.remove(i);}
    void clear(){records=new JSONArray();/* recent holds only product fingerprints to prevent instant re-learning. */}
}

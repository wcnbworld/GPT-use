package com.requiem.pet;

import org.json.*;
import java.time.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Persisted local state machine. Network and Android scheduling are supplied by the controller. */
final class AutomationState {
    static final long HOUR=3600000L;
    static final String[] KINDS={"breaking","focus","developing","news","product","policy","industry"};
    static final int[] MINUTES={30,120,360,1440,1440,4320,10080};
    final JSONObject root;
    AutomationState(String saved){
        try{root=new JSONObject(saved);}catch(JSONException e){throw new IllegalArgumentException("自动记忆状态无法读取，原始数据已保留",e);}
        for(String key:new String[]{"config","days","events","deletedEvents","usage","deletedFacts","deletedDays"})if(!root.has(key))put(root,key,new JSONObject());
        JSONObject c=config();
        c.remove("maxQueries");c.remove("maxModels");c.remove("maxTokens");
        defaults(c,"memory",false,"search",false,"notify",false,"briefing",false,"zone","","checkMinutes",30,
            "reviewMinutes",30,"briefHour",9,"quietStart",23,"quietEnd",8,"weeklyDays",7,"monthlyDays",30,"dormantAfter",12,"maxRetries",3,
            "mergeMinutes",10,"channel","notification","dayHour",0,"temporalHours",24,"eventHours",0,"taskHours",168);
        JSONObject periods=c.optJSONObject("periods");
        if(periods==null){periods=new JSONObject();put(c,"periods",periods);}
        for(int i=0;i<KINDS.length;i++)if(!periods.has(KINDS[i]))put(periods,KINDS[i],MINUTES[i]);
    }
    static void put(JSONObject o,String key,Object value){try{o.put(key,value);}catch(JSONException e){throw new IllegalArgumentException(e);}}
    static void defaults(JSONObject c,Object... pairs){for(int i=0;i<pairs.length;i+=2)if(!c.has((String)pairs[i]))put(c,(String)pairs[i],pairs[i+1]);}
    JSONObject config(){return root.optJSONObject("config");}
    String zone(){return config().optString("zone");}
    JSONObject events(){return root.optJSONObject("events");}
    JSONObject days(){return root.optJSONObject("days");}
    String serialize(){return root.toString();}
    static JSONObject copy(JSONObject value){try{return new JSONObject(value.toString());}catch(JSONException e){throw new IllegalArgumentException(e);}}
    void configure(JSONObject changes){
        JSONObject next=copy(config());
        for(String key:new String[]{"memory","search","notify","briefing"})if(changes.has(key)){
            if(!(changes.opt(key) instanceof Boolean))throw new IllegalArgumentException("开关格式无效");
            put(next,key,changes.optBoolean(key));
        }
        if(changes.has("zone")){MemoryTime.zone(changes.optString("zone"));put(next,"zone",changes.optString("zone"));}
        for(String key:new String[]{"checkMinutes","reviewMinutes","briefHour","quietStart","quietEnd","weeklyDays","monthlyDays","dormantAfter","maxRetries","mergeMinutes","dayHour","temporalHours","eventHours","taskHours"}){
            if(!changes.has(key))continue;
            int min=key.equals("checkMinutes")?15:key.matches(".*Hour|quietStart|quietEnd|dayHour|eventHours|taskHours")?0:key.equals("maxRetries")?0:1;
            int max=key.matches(".*Hour|quietStart|quietEnd|dayHour")?23:10080;
            double number=changes.optDouble(key,-1);
            if(number!=Math.rint(number)||number<min||number>max)throw new IllegalArgumentException("设置数值超出范围 "+key);
            put(next,key,(int)number);
        }
        if(changes.has("channel")){
            if(!changes.optString("channel").matches("notification|silent"))throw new IllegalArgumentException("通知方式无效");
            put(next,"channel",changes.optString("channel"));
        }
        if(changes.has("periods")){
            JSONObject p=copy(next.optJSONObject("periods"));
            for(String kind:KINDS)if(changes.optJSONObject("periods")!=null&&changes.optJSONObject("periods").has(kind)){
                int minutes=changes.optJSONObject("periods").optInt(kind);
                if(minutes<15||minutes>43200)throw new IllegalArgumentException("查询周期为15至43200分钟");
                put(p,kind,minutes);
            }
            put(next,"periods",p);
        }
        put(root,"config",next);
        for(String id:jsonKeys(events())){
            JSONObject event=events().optJSONObject(id);
            if(event.optString("status").equals("active")&&event.optLong("lastCheckedAt")>0)
                put(event,"nextAt",event.optLong("lastCheckedAt")+period(event));
        }
    }
    static String hash(String text){
        try{
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder out=new StringBuilder();for(byte b:digest)out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    static String queryKey(String query){
        return normalize(query.replaceAll("最新|新闻|进展|消息|官方|公告|权威媒体|情况|查询|搜索",""));
    }
    static String normalize(String text){return text.toLowerCase(Locale.ROOT).replaceAll("[\\p{P}\\s]","");}
    void calendar(long now){
        String today=MemoryTime.day(now,zone());
        if(!root.optJSONObject("deletedDays").has(today)&&!days().has(today))put(days(),today,JsonData.object("date",today,"status","open","facts",new JSONArray(),"topics",new JSONArray(),"createdAt",now));
        put(root,"currentDay",today);
        List<String> keys=new ArrayList<>();days().keys().forEachRemaining(keys::add);
        String closedBefore=MemoryTime.day(now-config().optInt("dayHour")*HOUR,zone());
        for(String day:keys)if(day.compareTo(closedBefore)<0&&days().optJSONObject(day).optString("status").equals("open")){
            JSONObject row=days().optJSONObject(day);put(row,"status","summarized");put(row,"summarizedAt",now);
            // Facts have already passed the existing incremental evidence validator.
            put(row,"summary",row.optJSONArray("facts").toString());
        }
        maintain(now);
    }
    void recordBatch(JSONArray batch,MemoryReview.Result result,long now){
        Map<String,String> dates=new HashMap<>();
        for(int i=0;i<batch.length();i++){
            JSONObject row=batch.optJSONObject(i);
            if(row==null||row.optLong("time")<=0)continue;
            String day=MemoryTime.day(row.optLong("time"),zone());
            dates.put(row.optString("message_id"),day);
            if(root.optJSONObject("deletedDays").has(day))continue;
            if(!days().has(day))put(days(),day,JsonData.object("date",day,"status","open","facts",new JSONArray(),"topics",new JSONArray(),"createdAt",now));
        }
        JSONArray facts=result.book.snapshot().optJSONArray("items");
        for(int i=0;i<facts.length();i++){
            JSONObject fact=facts.optJSONObject(i);
            String day=MemoryTime.day(Math.max(1,fact.optLong("sourceAt",fact.optLong("updatedAt"))),zone());
            if(root.optJSONObject("deletedFacts").has(fact.optString("id"))||!days().has(day)||!dates.containsValue(day))continue;
            appendUnique(days().optJSONObject(day).optJSONArray("facts"),fact.optString("id")+"@"+fact.optLong("updatedAt"),fact,500);
        }
        for(int i=0;i<result.topics.length();i++){
            JSONObject topic=result.topics.optJSONObject(i);
            String day=dates.get(topic.optString("message_id"));
            if(day!=null&&days().has(day)){
                appendUnique(days().optJSONObject(day).optJSONArray("topics"),topic.optString("message_id"),topic,500);
                if(topic.optString("title").matches("(?s).*(新闻|发布|政策|法规|版本|进展|动态|科技).*"))candidate(topic.optString("title"),now);
            }
        }
        // Late catch-up changes the day summary exactly once per new batch content.
        for(String day:new HashSet<>(dates.values())){
            JSONObject row=days().optJSONObject(day);if(row==null)continue;put(row,"status","open");
            put(row,"updatedAt",now);
        }
        put(root,"reviewCursor",batch.length()==0?root.optLong("reviewCursor"):batch.optJSONObject(batch.length()-1).optLong("local_id"));
        calendar(now);
    }
    private static void appendUnique(JSONArray rows,String key,JSONObject value,int limit){
        for(int i=0;i<rows.length();i++)if(key.equals(rows.optJSONObject(i).optString("_key")))return;
        JSONObject row=copy(value);put(row,"_key",key);rows.put(row);
        while(rows.length()>limit)rows.remove(0);
    }
    void candidate(String title,long now){
        if(title.isBlank()||title.length()>100||MemoryCorrectionPolicy.sensitive(title))return;
        String key=hash(normalize(title));
        if(events().has(key)||root.optJSONObject("deletedEvents").has(key))return;
        if(events().length()>=100)return;
        put(events(),key,JsonData.object("id",key,"title",title,"query","","kind","news","status","candidate",
            "priority",2,"createdAt",now,"nextAt",now,"timeline",new JSONArray(),"failures",0,"unchanged",0));
    }
    String addEvent(JSONObject input,long now){
        String title=input.optString("title").trim(),query=input.optString("query").trim();
        if(title.isEmpty()||title.length()>100||query.isEmpty()||query.length()>200||MemoryCorrectionPolicy.sensitive(query)
            ||query.matches("(?s).*(我的|我家|住址|手机号|姓名|订单|定位|身份证|银行卡|密码|验证码).*"))
            throw new IllegalArgumentException("请填写不含私人信息的公开事件名称和查询词");
        String id=hash(normalize(title));
        if(events().length()>=100&&!events().has(id))throw new IllegalArgumentException("最多追踪100个事件");
        String kind=input.optString("kind","news");
        if(!Arrays.asList(KINDS).contains(kind))throw new IllegalArgumentException("事件类型无效");
        JSONObject row=events().has(id)?copy(events().optJSONObject(id)):JsonData.object("id",id,"title",title,"createdAt",now,"timeline",new JSONArray());
        row.remove("requestId");
        put(row,"query",query);put(row,"kind",kind);put(row,"status","active");put(row,"nextAt",now);
        int priority=input.optInt("priority",2);if(priority<0||priority>3)throw new IllegalArgumentException("通知等级无效");
        put(row,"priority",priority);put(row,"intervalMinutes",input.optInt("intervalMinutes",0));
        if(row.optInt("intervalMinutes")<0||row.optInt("intervalMinutes")>43200)throw new IllegalArgumentException("周期超出范围");
        put(row,"failures",0);put(row,"unchanged",0);put(row,"authorized",true);
        put(events(),id,row);root.optJSONObject("deletedEvents").remove(id);return id;
    }
    void eventAction(String id,String action,long now){
        JSONObject row=events().optJSONObject(id);if(row==null)throw new IllegalArgumentException("事件已不存在");
        row.remove("requestId");
        if(action.equals("delete")){events().remove(id);put(root.optJSONObject("deletedEvents"),id,now);}
        else if(action.equals("pause"))put(row,"status","paused");
        else if(action.equals("archive"))put(row,"status","archived");
        else if(action.equals("resume")){
            if(!row.optBoolean("authorized"))throw new IllegalArgumentException("请先确认公开查询词");
            put(row,"status","active");put(row,"nextAt",now);put(row,"failures",0);
        }else throw new IllegalArgumentException("事件操作无效");
    }
    long period(JSONObject event){
        int minutes=event.optInt("intervalMinutes");
        if(minutes<=0)minutes=config().optJSONObject("periods").optInt(event.optString("kind"),1440);
        int unchanged=event.optInt("unchanged");
        long base=minutes*60000L;
        if(event.optBoolean("accelerated"))base=Math.max(15*60000L,base/2);
        return Math.min(30*24*HOUR,base*(1L<<Math.min(3,unchanged/3)));
    }
    List<JSONObject> due(long now){
        List<JSONObject> out=new ArrayList<>();
        if(!config().optBoolean("search"))return out;
        events().keys().forEachRemaining(id->{
            JSONObject e=events().optJSONObject(id);
            if(e.optBoolean("authorized")&&e.optString("status").equals("active")&&e.optLong("nextAt")<=now)out.add(copy(e));
        });
        out.sort(Comparator.comparingInt((JSONObject e)->e.optInt("priority")).thenComparingLong(e->e.optLong("nextAt")));
        return out;
    }
    JSONObject usage(long now){
        String day=MemoryTime.day(now,zone());JSONObject usage=root.optJSONObject("usage");
        if(!day.equals(usage.optString("date"))){
            usage=JsonData.object("date",day,"queries",0,"models",0,"reservedTokens",0);
            put(root,"usage",usage);
        }return usage;
    }
    void recordUsage(int queries,int models,int tokens,long now){
        JSONObject usage=usage(now);
        put(usage,"queries",usage.optLong("queries")+queries);
        put(usage,"models",usage.optLong("models")+models);
        put(usage,"reservedTokens",usage.optLong("reservedTokens")+tokens);
    }
    void failed(String id,long now,String error){
        JSONObject e=events().optJSONObject(id);if(e==null||!e.optString("status").equals("active"))return;
        int failures=e.optInt("failures")+1;put(e,"failures",failures);put(e,"lastError",error);
        put(e,"nextAt",now+Math.min(24*HOUR,5*60000L*(1L<<Math.min(8,failures-1))));
        if(failures>config().optInt("maxRetries")){put(e,"status","retry-paused");}
    }
    static String fingerprint(JSONArray sources){
        TreeSet<String> values=new TreeSet<>();
        for(int i=0;i<sources.length();i++){
            JSONObject s=sources.optJSONObject(i);
            values.add(normalize(s.optString("title"))+"|"+normalize(s.optString("content",s.optString("text"))));
        }return hash(values.toString());
    }
    void checked(String id,JSONArray sources,JSONObject change,long now){
        JSONObject e=events().optJSONObject(id);if(e==null||!e.optString("status").equals("active"))return;
        put(e,"lastCheckedAt",now);put(e,"lastError","");put(e,"failures",0);put(e,"querySources",sources);
        put(e,"fingerprint",fingerprint(sources));
        boolean olderEvent=false;
        if(change!=null)try{
            String old=e.optString("eventAt"),next=change.optString("eventAt");
            if(old.length()>=10&&next.length()>=10)olderEvent=java.time.LocalDate.parse(next.substring(0,10)).isBefore(java.time.LocalDate.parse(old.substring(0,10)));
        }catch(RuntimeException ignored){}
        if(change!=null&&change.optBoolean("changed")&&!olderEvent){
            String summary=change.optString("summary").trim(),key=hash(normalize(change.optString("factKey",summary)));
            boolean seen=false;
            for(int i=0;i<e.optJSONArray("timeline").length();i++)if(key.equals(e.optJSONArray("timeline").optJSONObject(i).optString("_key")))seen=true;
            if(!summary.isEmpty()&&summary.length()<=1000&&!seen){
                boolean verified=change.optBoolean("verified")&&distinctHosts(sources)>=2;
                put(e,"changeKey",key);
                if(verified||!e.optString("validity").equals("valid")){
                    put(e,"summary",summary);put(e,"sources",sources);put(e,"validity",verified?"valid":"pending");
                }else put(e,"unverifiedSummary",summary);
                if(verified){put(e,"lastVerifiedAt",now);put(e,"noticeSummary",summary);put(e,"noticeSources",sources);}
                if(verified||!e.optString("validity").equals("valid")){
                    put(e,"eventAt",change.optString("eventAt"));put(e,"publishedAt",change.optString("publishedAt"));
                }
                put(e,"unchanged",0);put(e,"accelerated",change.optBoolean("major"));
                JSONArray line=e.optJSONArray("timeline");
                appendUnique(line,key,JsonData.object("summary",summary,"checkedAt",now,"eventAt",change.optString("eventAt"),
                    "publishedAt",change.optString("publishedAt"),"sources",sources,"validity",verified?"valid":"pending"),500);
                if(verified){put(e,"pendingNotice",key);put(e,"changedAt",now);}
                if(verified&&change.optBoolean("ended")){put(e,"status","archived");put(e,"archivedAt",now);}
            }else put(e,"unchanged",e.optInt("unchanged")+1);
        }else put(e,"unchanged",e.optInt("unchanged")+1);
        if(e.optInt("unchanged")>=config().optInt("dormantAfter"))put(e,"status","dormant");
        put(e,"nextAt",now+period(e));
    }
    static int distinctHosts(JSONArray rows){
        Set<String> hosts=new HashSet<>();
        for(int i=0;i<rows.length();i++)try{
            String host=new java.net.URI(rows.optJSONObject(i).optString("url")).getHost();
            if(host!=null)hosts.add(host.replaceFirst("^www\\.",""));
        }catch(Exception ignored){}
        return hosts.size();
    }
    boolean quiet(long now){
        int hour=Instant.ofEpochMilli(now).atZone(MemoryTime.zone(zone())).getHour(),a=config().optInt("quietStart"),b=config().optInt("quietEnd");
        return a!=b&&(a<b?hour>=a&&hour<b:hour>=a||hour<b);
    }
    JSONArray notices(long now,boolean externalQuiet){
        JSONArray out=new JSONArray();if(!config().optBoolean("notify")||config().optString("channel").equals("silent"))return out;
        String today=MemoryTime.day(now,zone());
        events().keys().forEachRemaining(id->{
            JSONObject e=events().optJSONObject(id);int p=e.optInt("priority",2);
            if(e.optString("pendingNotice").isEmpty()||e.optString("pendingNotice").equals(e.optString("notifiedKey"))||p==3)return;
            if(p!=0&&(quiet(now)||externalQuiet))return;
            if(p==1&&now-e.optLong("changedAt")<config().optInt("mergeMinutes")*60000L)return;
            if(p==2&&(!config().optBoolean("briefing")||Instant.ofEpochMilli(now).atZone(MemoryTime.zone(zone())).getHour()<config().optInt("briefHour")
                ||today.equals(root.optString("briefedDay"))))return;
            out.put(copy(e));
        });
        return out;
    }
    void delivered(JSONArray rows,long now){
        for(int i=0;i<rows.length();i++){
            JSONObject e=events().optJSONObject(rows.optJSONObject(i).optString("id"));if(e==null)continue;
            put(e,"notifiedKey",rows.optJSONObject(i).optString("pendingNotice"));
            if(e.optInt("priority")==2)put(root,"briefedDay",MemoryTime.day(now,zone()));
        }
    }
    private void maintain(long now){
        if(now-root.optLong("weeklyAt")>=config().optInt("weeklyDays")*24*HOUR){
            put(root,"weeklyAt",now);
            for(String day:new ArrayList<>(jsonKeys(days()))){
                JSONObject row=days().optJSONObject(day);
                for(String field:new String[]{"facts","topics"}){
                    JSONArray values=row.optJSONArray(field),deduplicated=new JSONArray();Set<String> seen=new HashSet<>();
                    if(values!=null)for(int i=0;i<values.length();i++){
                        JSONObject item=values.optJSONObject(i);
                        String key=item.optString("_key",hash(normalize(item.toString())));
                        if(seen.add(key))deduplicated.put(item);
                    }
                    put(row,field,deduplicated);
                }
            }
        }
        if(now-root.optLong("monthlyAt")>=config().optInt("monthlyDays")*24*HOUR){
            events().keys().forEachRemaining(id->{JSONObject e=events().optJSONObject(id);
                if(e.optString("status").equals("archived")&&!e.has("archivedAt"))put(e,"archivedAt",now);
            });
            put(root,"monthlyAt",now);
        }
    }
    static List<String> jsonKeys(JSONObject object){List<String> keys=new ArrayList<>();object.keys().forEachRemaining(keys::add);return keys;}
    void scrubFact(String id,boolean all){
        if(all)for(String day:jsonKeys(days())){
            JSONArray facts=days().optJSONObject(day).optJSONArray("facts");
            if(facts!=null)for(int i=0;i<facts.length();i++)put(root.optJSONObject("deletedFacts"),facts.optJSONObject(i).optString("id"),true);
        }
        else put(root.optJSONObject("deletedFacts"),id,true);
        for(String day:jsonKeys(days())){
            JSONObject row=days().optJSONObject(day);JSONArray next=new JSONArray(),facts=row.optJSONArray("facts");
            if(facts!=null)for(int i=0;i<facts.length();i++){
                JSONObject fact=facts.optJSONObject(i);
                if(!all&&!id.equals(fact.optString("id")))next.put(fact);
            }
            put(row,"facts",next);put(row,"summary",next.toString());
        }
    }
    boolean needsFreshQuery(String prompt,long now){
        Set<String> terms=NotebookRecall.terms(prompt);
        for(String id:jsonKeys(events())){
            JSONObject e=events().optJSONObject(id);
            if(e.optBoolean("authorized")&&!e.optString("status").matches("candidate|paused|archived")
                &&terms.stream().anyMatch(e.optString("title")::contains)
                &&now-e.optLong("lastCheckedAt")>=period(e))return true;
        }return false;
    }
    private JSONArray historicalTimeline(JSONObject event,String prompt,long now){
        JSONObject range=MemoryTime.range(prompt,now,zone());
        JSONArray history=event.optJSONArray("timeline"),result=new JSONArray();
        boolean dated=prompt.matches("(?s).*(昨天|前天|上周|上个月).*");
        for(int i=0;history!=null&&i<history.length();i++){
            JSONObject row=history.optJSONObject(i);
            String date=row.optString("eventAt");
            if(date.length()>=10)date=date.substring(0,10);
            if(!dated||date.compareTo(range.optString("start"))>=0&&date.compareTo(range.optString("endExclusive"))<0)
                result.put(row);
        }
        JSONArray tail=new JSONArray();
        for(int i=Math.max(0,result.length()-8);i<result.length();i++)tail.put(result.opt(i));
        return tail;
    }
    String context(String prompt,long now){
        StringBuilder text=new StringBuilder(MemoryTime.context(prompt,now,zone()));
        Set<String> terms=NotebookRecall.terms(prompt);
        events().keys().forEachRemaining(id->{
            JSONObject e=events().optJSONObject(id);String title=e.optString("title");
            boolean related=terms.stream().anyMatch(title::contains);
            if(related&&text.length()<4500)text.append("\n外部事件资料 ").append(JsonData.object("title",title,"summary",e.optString("summary"),
                "lastCheckedAt",e.optLong("lastCheckedAt"),"validity",now-e.optLong("lastCheckedAt")>period(e)?"expired":e.optString("validity","pending"),
                "sources",e.optJSONArray("sources"),"timeline",prompt.matches("(?s).*(历史|以前|之前|当时|昨天|前天|上周|上个月).*")?historicalTimeline(e,prompt,now):new JSONArray()));
        });
        if(prompt.matches("(?s).*(回忆|记得|记录|昨天|前天|上周|上个月|发生过).*")){
            JSONObject range=MemoryTime.range(prompt,now,zone());
            List<String> dates=jsonKeys(days());Collections.sort(dates);
            for(String day:dates){
                if(text.length()>=6500)break;
                if(day.compareTo(range.optString("start"))<0||day.compareTo(range.optString("endExclusive"))>=0)continue;
                JSONObject record=days().optJSONObject(day);
                String excerpt=JsonData.object("date",day,"facts",record.optJSONArray("facts"),
                    "discussedTopicsNotUserFacts",record.optJSONArray("topics"),
                    "userNotes",MemoryCorrectionPolicy.sensitive(record.optString("notes"))?"":record.optString("notes")).toString();
                text.append("\n每日历史记录 ").append(excerpt.substring(0,Math.min(2000,excerpt.length())));
            }
        }
        return text.toString();
    }
}

package com.requiem.pet;

import org.json.*;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Bounded, editable long-term facts. Storage is provided by the controller. */
public final class MemoryBook {
    public static final int LIMIT = 300, TEXT_LIMIT = 160, DOCUMENT_LIMIT = 20000;
    public static final long RECENT_PROACTIVE_WINDOW_MS = 14L * 24 * 60 * 60 * 1000L;
    private static final int FACT_CONTEXT_LIMIT=6500, DOCUMENT_CONTEXT_LIMIT=2400;
    private JSONArray items = new JSONArray();
    private boolean enabled = true, automatic = true;
    private long revision;
    private long documentRevision;
    private String document="";
    private long deletedBefore;
    private JSONObject deletedHashes=new JSONObject();
    private boolean corrupted;
    public MemoryBook(String saved) {
        try {
            JSONObject root = new JSONObject(saved);
            enabled = root.optBoolean("enabled", true); automatic = root.optBoolean("automatic", true);
            revision = Math.max(0, root.optLong("revision"));
            deletedBefore=root.optLong("deletedBefore");
            if(root.optJSONObject("deletedHashes")!=null)deletedHashes=root.optJSONObject("deletedHashes");
            documentRevision=Math.max(0,root.optLong("documentRevision"));
            document=root.optString("document","");
            JSONArray loaded = root.optJSONArray("items");
            if (loaded != null) for (int i = 0; i < loaded.length() && items.length() < LIMIT; i++) {
                JSONObject item = loaded.optJSONObject(i);
                if (item != null && item.opt("id") instanceof String && item.opt("text") instanceof String
                    && !item.optString("id").isEmpty() && valid(item.optString("text")) && find(item.optString("id")) < 0)
                    {
                        JSONObject copy = new JSONObject(item.toString());
                        String kind = copy.optString("category");
                        copy.put("category", category(kind.matches("name|preference|plan|other") ? kind : "", copy.optString("text")));
                        copy.put("completed", "plan".equals(copy.optString("category")) && copy.optBoolean("completed"));
                        if(!copy.has("createdAt"))copy.put("createdAt",copy.optLong("updatedAt"));
                        if(!copy.has("eventAt"))copy.put("eventAt",copy.optLong("updatedAt"));
                        if(!copy.has("memoryKind"))copy.put("memoryKind",memoryKind(copy.optString("category"),copy.optString("text")));
                        items.put(copy);
                    }
            }
        } catch (Exception ignored) { if (saved != null && !saved.trim().isEmpty()) corrupted = true; }
    }
    public boolean corrupted() { return corrupted; }
    public boolean enabled() { return enabled; }
    public boolean automatic() { return enabled && automatic; }
    public long revision() { return revision; }
    public JSONObject snapshot() {
        return JsonData.object("enabled", enabled, "automatic", automatic, "revision", revision,
            "items", JsonData.copy(items), "limit", LIMIT, "document",document,
            "documentRevision",documentRevision,"documentLimit",DOCUMENT_LIMIT,"deletedBefore",deletedBefore,"deletedHashes",deletedHashes);
    }
    JSONArray pinTexts(){
        JSONArray text=new JSONArray();for(int i=0;i<items.length();i++)text.put(items.optJSONObject(i).optString("text"));
        return text;
    }
    public String serialize() { return snapshot().toString(); }
    void replaceWith(MemoryBook other){items=JsonData.copy(other.items);enabled=other.enabled;automatic=other.automatic;revision=other.revision;document=other.document;documentRevision=other.documentRevision;deletedBefore=other.deletedBefore;deletedHashes=AutomationState.copy(other.deletedHashes);corrupted=other.corrupted;}
    void saveDocument(String text,long expectedRevision){
        if(documentRevision!=expectedRevision)throw new IllegalArgumentException("文档已在别处更新，请载入最新内容后再保存");
        if(text==null||text.length()>DOCUMENT_LIMIT)throw new IllegalArgumentException("记忆文档最多 "+DOCUMENT_LIMIT+" 个字符");
        if(document.equals(text))return;
        document=text;documentRevision++;revision++;
    }
    public void configure(boolean enabled, boolean automatic) {
        this.enabled = enabled; this.automatic = automatic; revision++;
    }
    public String save(String id, String text, String source, long now) {
        int existing = find(id == null ? "" : id);
        return save(id, text, existing >= 0 ? items.optJSONObject(existing).optString("category") : "", source, now);
    }
    public String save(String id, String text, String kind, String source, long now) {
        text = text == null ? "" : text.trim(); id = id == null ? "" : id;
        if (!valid(text)) throw new IllegalArgumentException("每条记忆需要 1–160 个字符");
        int index = find(id);
        if (!id.isEmpty() && index < 0) throw new IllegalArgumentException("这条记忆已被删除，请重新添加");
        for (int i = 0; i < items.length(); i++) if (i != index && normalized(text).equals(normalized(items.optJSONObject(i).optString("text"))))
            return items.optJSONObject(i).optString("id");
        if (index < 0) {
            if (items.length() >= LIMIT) throw new IllegalArgumentException("已达到 "+LIMIT+" 条记忆上限，可整理旧条目或写入文档");
            id = "m-" + UUID.randomUUID(); index = items.length();
        }
        if(index>=0&&index<items.length()&&items.optJSONObject(index).optString("text").equals(text))return id;
        String type = category(kind, text);
        boolean completed = index < items.length() && "plan".equals(type) && items.optJSONObject(index).optBoolean("completed");
        JSONObject previous=index<items.length()?items.optJSONObject(index):null;
        JSONObject row=JsonData.object("id",id,"text",text,"category",type,"completed",completed,"source",source,
            "createdAt",previous==null?now:previous.optLong("createdAt",previous.optLong("updatedAt",now)),
            "updatedAt",now,"eventAt",now,"lastVerifiedAt",now,"confidence",source.equals("manual")?"confirmed":"user-evidence",
            "memoryKind",memoryKind(type,text),"validity",completed?"archived":"valid");
        if(row.optString("memoryKind").equals("temporal"))AutomationState.put(row,"expiresAt",now+24*AutomationState.HOUR);
        JSONArray versions=previous==null?new JSONArray():previous.optJSONArray("versions");
        if(versions==null)versions=new JSONArray();
        if(previous!=null&&!previous.optString("text").equals(text)){
            JSONObject historical=AutomationState.copy(previous);historical.remove("versions");
            AutomationState.put(historical,"validity","historical");AutomationState.put(historical,"replacedAt",now);
            AutomationState.put(historical,"changeReason",source.equals("manual")?"用户修订":"用户新陈述");
            versions.put(historical);while(versions.length()>100)versions.remove(0);
        }
        AutomationState.put(row,"versions",versions);
        try { items.put(index,row); }
        catch (JSONException error) { throw new IllegalArgumentException("记忆保存失败", error); }
        revision++; return id;
    }
    /** Purchase-only consolidation keeps user-edited/chat facts out of automated deletion. */
    int purchaseGroup(String targetId,java.util.Set<String> duplicateIds,String text,String kind,int count,int days,long updatedAt){
        int target=find(targetId);
        if(target<0||!"purchase".equals(items.optJSONObject(target).optString("source"))||!valid(text))
            throw new IllegalArgumentException("购买记忆已改变，未合并");
        for(String id:duplicateIds){int index=find(id);if(index<0||!"purchase".equals(items.optJSONObject(index).optString("source")))throw new IllegalArgumentException("自定义记忆不自动合并");}
        JSONObject original=items.optJSONObject(target);
        boolean changed=!duplicateIds.isEmpty()||!text.equals(original.optString("text"))||!kind.equals(original.optString("category"))
            ||original.optInt("purchaseCount")!=count||original.optInt("purchaseDays")!=days;
        if(!changed)return 0;
        JSONObject merged=JsonData.object("id",targetId,"text",text,"category",kind,"completed",false,"source","purchase",
            "updatedAt",updatedAt,"purchaseCount",count,"purchaseDays",days);
        JSONArray next=new JSONArray();int removed=0;
        for(int i=0;i<items.length();i++){
            JSONObject row=items.optJSONObject(i);String id=row.optString("id");
            if(!id.equals(targetId)&&duplicateIds.contains(id)){removed++;continue;}
            next.put(id.equals(targetId)?merged:row);
        }
        items=next;revision++;return removed;
    }
    public void delete(String id) {
        int index = find(id);
        if (index >= 0) {
            AutomationState.put(deletedHashes,AutomationState.hash(normalized(items.optJSONObject(index).optString("text"))),true);
            deletedBefore=Math.max(deletedBefore,System.currentTimeMillis());items.remove(index);revision++;
        }
    }
    public void clear() {
        for(int i=0;i<items.length();i++)AutomationState.put(deletedHashes,AutomationState.hash(normalized(items.optJSONObject(i).optString("text"))),true);
        deletedBefore=Math.max(deletedBefore,System.currentTimeMillis());items = new JSONArray(); document=""; documentRevision++; revision++; }
    public void complete(String id, boolean completed, long now) {
        int index = find(id == null ? "" : id.trim());
        if (index < 0 || !"plan".equals(items.optJSONObject(index).optString("category"))) throw new IllegalArgumentException("请选择一条近期计划");
        try { items.optJSONObject(index).put("completed", completed).put("updatedAt", now)
            .put("validity",completed?"archived":"valid").put("memoryKind",completed?"archive":"task"); }
        catch (JSONException error) { throw new IllegalArgumentException("计划保存失败", error); }
        revision++;
    }
    public void merge(String targetId, String otherId, String text, long now) {
        int target = find(targetId), other = find(otherId);
        text = text == null ? "" : text.trim();
        if (target < 0 || other < 0 || target == other) throw new IllegalArgumentException("请选择两条不同且仍存在的记忆");
        if (!valid(text)) throw new IllegalArgumentException("合并后的记忆需要 1–160 个字符");
        JSONObject original = items.optJSONObject(target);
        JSONObject merged = JsonData.object("id", targetId, "text", text, "category", original.optString("category"),
            "completed", original.optBoolean("completed"), "source", "manual", "updatedAt", now);
        JSONArray next = new JSONArray();
        for (int i = 0; i < items.length(); i++) if (i != other) next.put(i == target ? merged : items.optJSONObject(i));
        items = next; revision++;
    }
    public JSONArray available() {
        JSONArray active = new JSONArray();
        if (enabled) for (int i = 0; i < items.length(); i++) if (!items.optJSONObject(i).optBoolean("completed")&&!items.optJSONObject(i).optString("validity").matches("expired|pending|archived")
            &&items.optJSONObject(i).optLong("expiresAt",Long.MAX_VALUE)>=System.currentTimeMillis()) active.put(items.optJSONObject(i));
        return JsonData.copy(active);
    }
    public JSONArray recentAvailable(long now, long windowMs) {
        JSONArray active = new JSONArray();
        if (!enabled || items.length() == 0) return active;
        long cutoff = now - Math.max(0L, windowMs);
        ArrayList<JSONObject> rows = new ArrayList<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null || item.optBoolean("completed") || item.optString("validity").matches("expired|pending|archived")
                || item.optLong("expiresAt", Long.MAX_VALUE) < now) continue;
            long ts = Math.max(item.optLong("updatedAt"), Math.max(item.optLong("createdAt"), item.optLong("eventAt")));
            if (ts >= cutoff && ts <= now + 86_400_000L) rows.add(item);
        }
        rows.sort(Comparator.comparingLong((JSONObject row) -> row.optLong("updatedAt")).reversed());
        for (JSONObject row : rows) active.put(row);
        return JsonData.copy(active);
    }
    String recentContext(long now, long windowMs) {
        if (!enabled || items.length() == 0) return "";
        JSONArray recentItems = recentAvailable(now, windowMs);
        if (recentItems.length() == 0) return "";
        JSONArray facts = new JSONArray();
        int used = 2;
        for (int i = 0; i < recentItems.length(); i++) {
            JSONObject item = recentItems.optJSONObject(i);
            if (item == null) continue;
            JSONObject fact = JsonData.object("id", item.optString("id"), "text", item.optString("text"),
                "category", item.optString("category"), "source", item.optString("source"),
                "updatedAt", item.optLong("updatedAt"));
            int length = fact.toString().length() + 1;
            if (used + length > 2600) break;
            facts.put(fact); used += length;
        }
        return facts.length() == 0 ? "" : "\n【近两周整理的新记忆】" + facts;
    }
    public String context() {return context("");}
    String context(String prompt) {
        if (!enabled || items.length() == 0) return "";
        Set<String> terms=NotebookRecall.terms(prompt);
        ArrayList<JSONObject> rows=new ArrayList<>();
        for(int i=0;i<items.length();i++)rows.add(items.optJSONObject(i));
        if(items.length()>30||!terms.isEmpty()){
            IdentityHashMap<JSONObject,Integer> rank=new IdentityHashMap<>();
            for(JSONObject row:rows)rank.put(row,relevance(row.optString("text"),terms));
            rows.sort(Comparator.comparingInt((JSONObject row)->rank.get(row)).reversed()
                .thenComparing(Comparator.comparingLong((JSONObject row)->row.optLong("updatedAt")).reversed()));
        }
        JSONArray facts = new JSONArray();
        int used=2;
        for(JSONObject item:rows){
            if(!terms.isEmpty()&&relevance(item.optString("text"),terms)==0&&!item.optString("category").matches("name|preference"))continue;
            JSONObject fact=JsonData.object("id", item.optString("id"), "text", item.optString("text"), "category", item.optString("category"),
                "source",item.optString("source"),"eventAt",item.optLong("eventAt",item.optLong("updatedAt")),
                "lastVerifiedAt",item.optLong("lastVerifiedAt",item.optLong("updatedAt")),"updatedAt",item.optLong("updatedAt"),
                "versions",historicalQuestion(prompt)?selectedVersions(item,prompt):new JSONArray(),
                "status",item.optBoolean("completed")?"completed":item.optLong("expiresAt",Long.MAX_VALUE)<System.currentTimeMillis()?"pending":item.optString("validity","valid"));
            int length=fact.toString().length()+1;
            if(used+length>FACT_CONTEXT_LIMIT)break;
            facts.put(fact);used+=length;
        }
        return facts.toString();
    }
    String documentContext(String prompt){
        if(!enabled||document.trim().isEmpty())return "";
        StringBuilder excerpt=new StringBuilder();
        Set<String> terms=NotebookRecall.terms(prompt);
        ArrayList<String> sections=new ArrayList<>();
        for(String paragraph:document.split("\\R")){
            if(paragraph.trim().isEmpty()||MemoryCorrectionPolicy.sensitive(paragraph))continue;
            for(int start=0;start<paragraph.length();){
                int end=Math.min(start+600,paragraph.length());
                if(end<paragraph.length()&&Character.isHighSurrogate(paragraph.charAt(end-1)))end--;
                sections.add(paragraph.substring(start,end));start=end;
            }
        }
        if(document.length()>DOCUMENT_CONTEXT_LIMIT)
            sections.sort(Comparator.comparingInt((String section)->relevance(section,terms)).reversed());
        for(String section:sections){
            int remaining=DOCUMENT_CONTEXT_LIMIT-excerpt.length();
            if(remaining<=1)break;
            if(excerpt.length()>0){excerpt.append('\n');remaining--;}
            int end=Math.min(section.length(),remaining);
            if(end<section.length()&&Character.isHighSurrogate(section.charAt(end-1)))end--;
            excerpt.append(section,0,end);
        }
        return excerpt.length()==0?"":"\n用户手写的长期记忆文档片段（由用户在设置中编辑）：\n"+excerpt;
    }
    boolean needsVerification(String prompt,long now){
        for(int i=0;i<items.length();i++){
            JSONObject row=items.optJSONObject(i);
            if(row.optString("memoryKind").equals("temporal")&&row.optLong("expiresAt",Long.MAX_VALUE)<now
                &&relevance(row.optString("text"),NotebookRecall.terms(prompt))>=2)return true;
        }return false;
    }
    void validity(JSONObject config,long now){
        for(int i=0;i<items.length();i++){
            JSONObject row=items.optJSONObject(i);
            String kind=row.optString("memoryKind");
            if(row.optBoolean("completed")){
                AutomationState.put(row,"memoryKind","archive");AutomationState.put(row,"validity","archived");continue;
            }
            int hours=kind.equals("temporal")?config.optInt("temporalHours",24):
                kind.equals("event")?config.optInt("eventHours",0):kind.equals("task")?config.optInt("taskHours",168):0;
            if(hours>0){
                long expiry=row.optLong("lastVerifiedAt",row.optLong("updatedAt"))+hours*AutomationState.HOUR;
                AutomationState.put(row,"expiresAt",expiry);
                if(now>expiry)AutomationState.put(row,"validity","pending");
            }
        }
    }
    static String memoryKind(String category,String text){
        if(category.equals("name")||text.matches("(?s).*(职业|身份|工作是|工程师|教师|学生).*"))return "basic";
        if(category.equals("preference"))return "preference";
        if(category.equals("plan"))return "task";
        if(text.matches("(?s).*(新闻|价格|政策|版本|规格|职务|发布|法规).*"))return "temporal";
        return "event";
    }
    private static JSONArray selectedVersions(JSONObject item,String prompt){
        JSONArray values=item.optJSONArray("versions"),out=new JSONArray();
        JSONObject range=MemoryTime.range(prompt,System.currentTimeMillis(),"");
        long start=java.time.LocalDate.parse(range.optString("start")).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        long end=java.time.LocalDate.parse(range.optString("endExclusive")).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        boolean dated=prompt.matches("(?s).*(昨天|前天|上周|上个月).*");
        if(values!=null)for(int i=0;i<values.length();i++){
            JSONObject version=values.optJSONObject(i);
            if(!dated||version.optLong("updatedAt")<end&&version.optLong("replacedAt",Long.MAX_VALUE)>=start)out.put(version);
        }
        while(out.length()>8)out.remove(0);
        return out;
    }
    private static boolean historicalQuestion(String prompt){return prompt.matches("(?s).*(以前|之前|历史|当时|昨天|前天|上周|上个月|20[0-9]{2}).*");}
    private static int relevance(String text,Set<String> terms){
        String normalized=Normalizer.normalize(text,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        int score=0;
        for(String term:terms)if(normalized.contains(term))score+=term.length();
        return score;
    }
    /** Validate the entire correction batch against the original snapshot, then swap once. */
    public String correct(AiTurn turn,String user,long expectedRevision,long now){
        if(!enabled)return "长期记忆已关闭，本次未修改。可在设置中开启后再纠正。";
        if(revision!=expectedRevision)return "记忆刚刚发生变化，本次未修改，请重新发送纠正指令。";
        if(!MemoryCorrectionPolicy.requested(user))return "本次未修改记忆：没有明确的纠正指令。";
        JSONArray changes=turn.corrections;
        if(changes.length()==0||changes.length()>3)return "本次未修改记忆：请具体说出要纠正哪条及正确内容，或到长期记忆页编辑。";
        MemoryBook copy=new MemoryBook(serialize());java.util.Set<String> ids=new java.util.HashSet<>();
        StringBuilder receipt=new StringBuilder("已更新长期记忆：");
        try{
            for(int i=0;i<changes.length();i++){
                JSONObject change=changes.getJSONObject(i);
                for(String field:new String[]{"id","before","evidence","action"})if(!(change.opt(field) instanceof String))throw new IllegalArgumentException();
                String id=change.getString("id"),before=change.getString("before"),evidence=change.getString("evidence"),action=change.getString("action");
                int index=find(id);if(index<0||!ids.add(id)||!before.equals(items.getJSONObject(index).getString("text"))||!MemoryCorrectionPolicy.anchored(evidence,user))throw new IllegalArgumentException();
                JSONObject old=items.getJSONObject(index);String type=old.optString("category"),source=old.optString("source");int similar=0;
                for(int n=0;n<items.length();n++){JSONObject row=items.getJSONObject(n);if(source.equals("purchase")?row.optString("source").equals("purchase"):row.optString("category").equals(type))similar++;}
                if(!MemoryCorrectionPolicy.targets(user,before,type,source,similar))throw new IllegalArgumentException();
                if(source.equals("purchase")&&!user.matches("(?s).*(两条|几条|这几笔|全部|所有|重复|合并).*")){
                    int score=MemoryCorrectionPolicy.targetScore(user,before);
                    if(score>0)for(int n=0;n<items.length();n++){JSONObject other=items.getJSONObject(n);if(!id.equals(other.optString("id"))&&other.optString("source").equals("purchase")&&MemoryCorrectionPolicy.targetScore(user,other.optString("text"))>=score)throw new IllegalArgumentException();}
                }
                if(action.equals("delete")){
                    if(!MemoryCorrectionPolicy.deletion(evidence))throw new IllegalArgumentException();
                    copy.delete(id);receipt.append("\n已移除：").append(before);
                }else if(action.equals("replace")){
                    if(!(change.opt("text") instanceof String)||!(change.opt("category") instanceof String))throw new IllegalArgumentException();
                    String text=change.getString("text").trim();if(!valid(text)||MemoryCorrectionPolicy.sensitive(text)||MemoryCorrectionPolicy.sensitive(evidence)||text.equals(before))throw new IllegalArgumentException();
                    String correctedCategory=category(change.getString("category"),text);
                    int target=copy.find(id);copy.items.put(target,JsonData.object("id",id,"text",text,"category",correctedCategory,"completed",correctedCategory.equals("plan")&&old.optBoolean("completed"),"source","correction","updatedAt",now));copy.revision++;
                    receipt.append("\n「").append(before).append("」→「").append(text).append("」");
                }else throw new IllegalArgumentException();
            }
        }catch(Exception invalid){return "本次未修改记忆：条目不明确、已变化或纠正内容无效。请说明原记忆和正确内容。";}
        // Collapse exact duplicates only after all replacements/deletions, avoiding transient merge collisions.
        for(int i=0;i<copy.items.length();i++){JSONObject row=copy.items.optJSONObject(i);if(!ids.contains(row.optString("id")))continue;
            for(int n=copy.items.length()-1;n>=0;n--)if(n!=i&&normalized(row.optString("text")).equals(normalized(copy.items.optJSONObject(n).optString("text")))){copy.items.remove(n);copy.revision++;if(n<i)i--;}
        }
        items=copy.items;revision=copy.revision;return receipt.toString();
    }
    /** Only successful manual turns, anchored to a literal quote from the current user message. */
    public void learn(AiTurn turn, String user, long expectedRevision, long now) {
        if (!automatic() || StoryBook.storyPrompt(user) || revision != expectedRevision || now<=deletedBefore
            ||user.matches("(?s).*(假如|假设|设想|故事里|转述|引用网页|如果我|比如我).*")) return;
        for (int i = 0; i < Math.min(3, turn.forget.length()); i++) {
            JSONObject item = turn.forget.optJSONObject(i);
            if (item == null || !anchored(item, user) || !item.optString("evidence").matches("(?s).*(忘记|删除|不要记|别记|不再记).*")
                || user.matches("(?s).*(不要删除|别删除|不要忘|别忘|不能删除|不删除|不想删除).*") ) continue;
            delete(item.optString("id"));
        }
        for (int i = 0; i < Math.min(3, turn.memories.length()); i++) {
            JSONObject item = turn.memories.optJSONObject(i);
            if (item == null || !(item.opt("text") instanceof String) || !anchored(item, user)) continue;
            String text = item.optString("text"), quote = item.optString("evidence");
            if(now<=deletedBefore||deletedHashes.has(AutomationState.hash(normalized(text))))continue;
            if (!valid(text) || sensitive(text) || sensitive(quote) || quote.matches("(?s).*([?？]|假如|假设|是不是|是否|也许).*") ) continue;
            int existing = find(item.optString("id"));
            String kind = existing >= 0 && items.optJSONObject(existing).optBoolean("completed") ? "plan" : item.optString("category");
            try { save(item.optString("id"), text, kind, "chat", now); } catch (IllegalArgumentException ignored) { }
        }
    }
    void evidence(String text,String messageId,String quote,long sourceAt,String original,String zone){
        String target=text==null?"":text.trim();
        for(int i=0;i<items.length();i++){
            JSONObject row=items.optJSONObject(i);if(!row.optString("text").trim().equals(target))continue;
            AutomationState.put(row,"messageId",messageId);AutomationState.put(row,"evidence",quote);
            AutomationState.put(row,"sourceAt",sourceAt);
            if(original.matches("(?s).*(今天|昨天|前天|明天|后天|上周|上个月|本周|本月).*")){
                JSONObject range=MemoryTime.range(original,sourceAt,zone);
                AutomationState.put(row,"eventRange",range);
                AutomationState.put(row,"eventAt",java.time.LocalDate.parse(range.optString("start")).atStartOfDay(MemoryTime.zone(zone)).toInstant().toEpochMilli());
            }
        }
    }
    private boolean anchored(JSONObject item, String user) {
        if (!(item.opt("evidence") instanceof String) || (item.has("id") && !(item.opt("id") instanceof String))) return false;
        String quote = item.optString("evidence").trim();
        return quote.length() >= 2 && quote.length() <= 200 && user.contains(quote);
    }
    private boolean sensitive(String text) { return text.matches("(?is).*(api\\s*key|密钥|密码|验证码|身份证|银行卡|sk-[a-z0-9]{8,}).*"); }
    public static String category(String kind, String text) {
        if (kind == null || kind.isEmpty()) {
            if (text.matches("(?s).*(称呼|叫我|我叫|用户叫|名字是).*")) return "name";
            if (text.matches("(?s).*(喜欢|偏好|爱好).*")) return "preference";
            if (text.matches("(?s).*(计划|打算|准备|正在|近期|学习).*")) return "plan";
            return "other";
        }
        if (!kind.matches("name|preference|plan|other")) throw new IllegalArgumentException("记忆分类无效");
        return kind;
    }
    private int find(String id) {
        for (int i = 0; i < items.length(); i++) if (id.equals(items.optJSONObject(i).optString("id"))) return i;
        return -1;
    }
    private static boolean valid(String text) { return text != null && !text.trim().isEmpty() && text.length() <= TEXT_LIMIT; }
    private static String normalized(String text) { return Normalizer.normalize(text, Normalizer.Form.NFKC).replaceAll("[\\p{P}\\s]", "").toLowerCase(java.util.Locale.ROOT); }
}

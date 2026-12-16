package com.requiem.pet;

import org.json.*;

/** Persistent rotation and a separate cooldown for occasional, text-only companionship. */
public final class ConversationTopics {
    public static final class Topic {
        public final String key, prompt;
        Topic(String key, String prompt) { this.key = key; this.prompt = prompt; }
    }
    private static final String[] TOPICS = {
        "聊聊一首歌为什么会让人反复听，从旋律或歌词给出一个具体角度，不假定用户正在听歌。",
        "分享一种看故事时发现伏笔的小乐趣，给一个不涉及真实作品剧透的简单例子。",
        "聊聊给日常小物取名字的趣味，给一个轻松的例子，不假定用户拥有某件物品。",
        "分享一个短小、准确的自然或生活常识，不编造研究结果，不装作今天刚看见。",
        "聊聊把复杂事情拆成很小一步的办法，给一个具体例子，不假定用户疲惫或工作进度。",
        "描述一个明确是想象的小场景，例如把雨声当作背景音乐，不声称知道当地天气。",
        "聊聊故事里的配角为什么有时很吸引人，提出一个具体看法，不重复盘问用户。",
        "聊聊不同口感或味道的搭配乐趣，给一个普通例子，不假定用户吃过或想吃某样东西。",
        "分享一种给生活留小纪念的方法，比如记一句当时想到的话，别说教，也不要求用户完成任务。",
        "聊聊购物时先比较单位价格还是总价，给一个说明差别的小例子，不编造正在出售的商品和价格。",
        "聊聊点外卖时主食与小菜怎么取舍，表达一个轻松看法，不假定用户饿了或正在点餐。",
        "聊聊给房间留一块空地方为什么会舒服，不假定用户居住条件，也不要布置整理任务。",
        "聊聊为什么熟悉的味道容易勾起回忆，不捏造用户经历，不引用虚假的研究。",
        "聊聊一张照片里什么细节比摆姿势更有意思，给一个明确是举例的小场景。",
        "聊聊喜欢反复看旧故事的一种理由，不把反复观看说成心理问题。",
        "说说路边植物的一个常见小特点，限可靠基础知识，不声称看到了用户身边的植物。",
        "聊聊纸质书和电子书各适合什么瞬间，说一个有分寸的个人倾向，不推销设备。",
        "聊聊一顿饭里热的和凉的口感怎么搭配，不作医疗或营养承诺，不假定用户饮食喜好。",
        "聊聊下雨天电影里常见的氛围感，明确是作品场景，不声称知道当地天气。",
        "聊聊把喜欢的句子留在哪里比较容易再次碰见，不要求用户养成记录习惯。",
        "聊聊一件常用小东西为什么比新买的更顺手，使用假设例子，不猜用户拥有的物品。",
        "聊聊周末只挑一件小事去做的自在感，不假定今天是周末，不安排用户日程。",
        "聊聊一种可以随时放下的消遣，例如随便画两笔，不催用户完成或打卡。",
        "聊聊故事里一段自然的对话为什么让人物有真实感，给一个短短的虚构例子。",
        "聊聊旅行记忆中不那么出名的小地方为什么有趣，不冒充自己真实去过某地。",
        "聊聊给礼物挑实用性还是趣味性的一个取舍，不假定用户近期要送礼。",
        "聊聊音乐前奏怎样让人产生期待，选一个无需指认真实歌曲的具体角度。",
        "聊聊重复使用同一只杯子或同一本本子的小乐趣，仅作为普遍例子，不猜用户习惯。",
        "聊聊有时不把空闲时间安排满也挺好，给一个轻松小看法，不套用安慰口号。",
        "分享一个有关光影或颜色的可靠日常观察，不声称读取了当前屏幕或摄像头。",
        "聊聊在菜单里选熟悉口味还是尝点新鲜的一个取舍，不推断用户偏好，不劝购买。",
        "聊聊一个小小的巧合为什么容易让人记住，明确给出虚构例子，不编造用户今天发生的事。"
    };
    private long lastAttempt;
    private int cursor, unanswered;
    private JSONArray recent = new JSONArray();
    public ConversationTopics(String saved, long now) {
        try {
            JSONObject root = new JSONObject(saved);
            lastAttempt = root.optLong("lastAttempt", now); cursor = Math.max(0, root.optInt("cursor"));
            unanswered = Math.max(0, Math.min(2, root.optInt("unanswered")));
            JSONArray loaded = root.optJSONArray("recent");
            if (loaded != null) for (int i = Math.max(0, loaded.length() - 40); i < loaded.length(); i++) recent.put(loaded.opt(i));
        } catch (Exception ignored) { lastAttempt = now; }
        if (lastAttempt <= 0 || lastAttempt > now) lastAttempt = now;
    }
    public String serialize() { return JsonData.object("lastAttempt", lastAttempt, "cursor", cursor, "unanswered", unanswered, "recent", recent).toString(); }
    public boolean eligible(long now, int intervalSeconds) {
        if (now < lastAttempt) { lastAttempt = now; return false; }
        return unanswered < 2 && now - lastAttempt >= IntervalValue.requireSeconds(intervalSeconds) * 1000L;
    }
    public void engaged(long now) { unanswered = 0; lastAttempt = now; }
    public boolean waitingForReply() { return unanswered >= 2; }
    public long nextAt(long now, int seconds) { return (now < lastAttempt ? now : lastAttempt) + IntervalValue.requireSeconds(seconds) * 1000L; }
    public void attempted(long now) { lastAttempt = now; }
    public void completed(Topic topic, boolean spoke, long now) {
        recent.put(JsonData.object("key", topic.key, "time", now));
        while (recent.length() > 40) recent.remove(0);
        cursor = (cursor + 1) % 10000;
        if (spoke) unanswered = Math.min(2, unanswered + 1);
    }
    public Topic choose(JSONArray history, JSONArray memories, long now) {
        return choose(history, memories, null, now);
    }
    public Topic choose(JSONArray history, JSONArray memories, JSONObject storySnippet, long now) {
        // At most one continuation for a given manual message, and only while it is recent.
        for (int i = history.length() - 1; i >= 0; i--) {
            JSONObject message = history.optJSONObject(i);
            if (message == null || !"user".equals(message.optString("role")) || message.optString("content").startsWith("[主动陪伴]")) continue;
            String text = message.optString("content"); long time = message.optLong("time");
            String key = "chat:" + time;
            if (text.length() >= 8 && !text.startsWith("[共享画面]") && time <= now && now - time < 24 * 60 * 60_000L && !used(key, now))
                return topic(key, "接着用户最近明确提到的话题，补充还没说过的细节或观点。用户当时的话是：" + JSONObject.quote(text.substring(0, Math.min(400, text.length()))));
            break;
        }
        int slot = cursor % 3;
        if (slot == 0) {
            Topic memory = memory(memories, now); if (memory != null) return memory;
            Topic story = story(storySnippet, now); if (story != null) return story;
        } else if (slot == 1) {
            Topic story = story(storySnippet, now); if (story != null) return story;
            Topic memory = memory(memories, now); if (memory != null) return memory;
        }
        for (int offset = 0; offset < TOPICS.length; offset++) {
            int index = (cursor + offset) % TOPICS.length;
            if (!used("new:" + index, now)) return topic("new:" + index, TOPICS[index]);
        }
        Topic story = story(storySnippet, now); if (story != null) return story;
        return memory(memories, now);
    }
    private Topic story(JSONObject storySnippet, long now) {
        if (storySnippet == null) return null;
        String key = storySnippet.optString("key", "").trim();
        String excerpt = storySnippet.optString("excerpt", "").trim();
        if (key.isEmpty() || excerpt.isEmpty() || used(key, now)) return null;
        String title = storySnippet.optString("title", "").trim();
        String label = title.isEmpty() ? "" : ("《" + title + "》");
        return topic(key, "用你自己的口吻，自然地把你最近自己撰写的故事" + label + "里的一小段进展、细节或有趣悬念讲给用户听，像朋友随口分享近况一样，不要像念剧情大纲，也不要把故事当成用户的现实经历。故事参考：" + JSONObject.quote(excerpt));
    }
    private Topic memory(JSONArray memories, long now) {
        long cutoff = now - MemoryBook.RECENT_PROACTIVE_WINDOW_MS;
        for (int offset = 0; offset < memories.length(); offset++) {
            JSONObject fact = memories.optJSONObject((cursor + offset) % memories.length());
            if (fact == null || fact.optString("id").isEmpty() || fact.optBoolean("completed")) continue;
            long ts = Math.max(fact.optLong("updatedAt"), Math.max(fact.optLong("createdAt"), fact.optLong("eventAt")));
            if (ts > 0 && ts < cutoff) continue;
            String key = "memory:" + fact.optString("id");
            if (!used(key, now)) return topic(key, "围绕这条用户近两周整理的新记忆，分享一个有关的小观点或具体建议；不要翻出更早的旧话题，不复述整条记忆，不反复问偏好，也不假定计划已经完成或仍在进行。记忆数据：" + JSONObject.quote(fact.optString("text")));
        }
        return null;
    }
    private Topic topic(String key, String instruction) {
        return new Topic(key, "这是一次不附带截图的自然闲聊。" + instruction +
            "只说1–3句、不超过120字，像自然接话，不要固定问候或每次反问。不点评桌面、壁纸、应用图标，不把过去的截图当作当前画面。不要编造用户状态。和近期自己的回复语义相近、用户表示不想聊、或没有合适新内容时只输出 [SILENT]。");
    }
    private boolean used(String key, long now) {
        for (int i = 0; i < recent.length(); i++) {
            JSONObject record = recent.optJSONObject(i);
            if (record != null && key.equals(record.optString("key")) && now - record.optLong("time") < 24 * 60 * 60_000L) return true;
        }
        return false;
    }
}

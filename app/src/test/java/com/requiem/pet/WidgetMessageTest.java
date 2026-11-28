package com.requiem.pet;
import org.json.*;import org.junit.Test;import static org.junit.Assert.*;
public class WidgetMessageTest {
 private JSONObject msg(String role,String text,String group){return JsonData.object("role",role,"content",text,"category",group);}
 @Test public void manualChatCannotOverwriteLatestProactiveMessage(){JSONArray rows=new JSONArray().put(msg("user","[主动陪伴] [自然闲聊] 接着聊聊","proactive")).put(msg("assistant","主动说的话","proactive")).put(msg("user","手动提问","chat")).put(msg("assistant","手动回复","chat"));assertEquals("主动说的话",WidgetMessage.latest(rows.toString()));}
 @Test public void newestNewsOrScreenCommentWins(){JSONArray rows=new JSONArray().put(msg("assistant","画面点评","proactive")).put(msg("user","[主动陪伴] [新闻简讯] 获取真实新闻","proactive")).put(msg("assistant","新闻摘要","proactive"));assertEquals("新闻摘要",WidgetMessage.latest(rows.toString()));assertEquals("等待下一条主动消息",WidgetMessage.latest(MessageGroups.remove(rows,"proactive").toString()));}
 @Test public void legacyHistoryIsMigratedAndMetadataNotShown(){JSONArray rows=new JSONArray().put(JsonData.object("role","user","content","[主动陪伴] [新闻简讯] 获取真实新闻")).put(JsonData.object("role","assistant","content","一条新闻简讯：新闻内容\n来源：某来源\n原文：链接"));assertEquals("新闻内容",WidgetMessage.latest(rows.toString()));}
 @Test public void silenceEmptyAndManualOnlyAreNotMessages(){JSONArray rows=new JSONArray().put(msg("assistant","有效主动消息","proactive")).put(msg("assistant","[SILENT]","proactive")).put(msg("assistant"," ","proactive"));assertEquals("有效主动消息",WidgetMessage.latest(rows.toString()));assertEquals("等待下一条主动消息",WidgetMessage.latest(new JSONArray().put(msg("assistant","隐私聊天","chat")).toString()));assertEquals("暂时无法读取主动消息",WidgetMessage.latest("invalid"));}
}

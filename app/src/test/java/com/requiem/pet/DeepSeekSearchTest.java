package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import java.io.IOException;
import static org.junit.Assert.*;

public class DeepSeekSearchTest {
    JSONObject response(){
        JSONObject result=JsonData.object("type","web_search_result","title","公开新闻","url","https://news.example.com/today");
        JSONObject tools=JsonData.object("type","web_search_tool_result","content",new JSONArray().put(result));
        JSONObject answer=JsonData.object("type","text","text","这是检索后生成的综合总结，不是网页原文。");
        return JsonData.object("type","message","stop_reason","end_turn","content",new JSONArray().put(tools).put(answer));
    }
    @Test public void officialMessagesRequestReusesDeepSeekCredentialAndNeverCallsArk()throws Exception{
        WebSearchClient client=new WebSearchClient((url,key,body)->{
            assertEquals("https://api.deepseek.com/anthropic/v1/messages",url);assertEquals("deepseek-placeholder",key);
            assertEquals("deepseek-flash",body.optString("model"));assertFalse(body.has("input"));
            JSONObject tool=body.optJSONArray("tools").optJSONObject(0);assertEquals("web_search_20250305",tool.optString("type"));assertEquals("web_search",tool.optString("name"));assertEquals(1,tool.optInt("max_uses"));
            assertFalse(body.toString().contains("private-history"));assertFalse(body.toString().contains("data:image"));
            assertEquals(key,WebSearchClient.headers(url,key).get("x-api-key"));assertEquals("2023-06-01",WebSearchClient.headers(url,key).get("anthropic-version"));
            assertFalse(WebSearchClient.headers(WebSearchProtocol.ARK,"ark-placeholder").containsKey("x-api-key"));
            return new WebSearchClient.Response(200,response().toString());
        });
        JSONArray rows=client.search("deepseek","deepseek-placeholder","deepseek-flash","搜索今天公开新闻");
        assertEquals(1,rows.length());assertEquals("source_metadata",rows.getJSONObject(0).getString("evidence"));assertTrue(rows.getJSONObject(0).getString("generated_summary").contains("综合总结"));
        JSONObject chat=AiProtocol.request("deepseek-flash","人设",new JSONArray(),"今天新闻",null,false);WebSearchProtocol.enrich(chat,rows);assertTrue(chat.toString().contains("generated_summary"));assertFalse(chat.has("tools"));
    }
    @Test public void toolResultsAreRequiredAndProseUrlsCannotFakeSuccessfulSearch()throws Exception{
        JSONObject fake=JsonData.object("content",new JSONArray().put(JsonData.object("type","text","text","我已经联网了：https://example.com")));
        try{DeepSeekSearchProtocol.parse(fake.toString());fail();}catch(IOException invalid){assertTrue(invalid.getMessage().contains("未实际"));}
        JSONObject failed=JsonData.object("content",new JSONArray().put(JsonData.object("type","web_search_tool_result","content",JsonData.object("type","web_search_tool_result_error","error_code","unavailable"))));
        try{DeepSeekSearchProtocol.parse(failed.toString());fail();}catch(IOException invalid){assertTrue(invalid.getMessage().contains("没有返回可用来源"));}
    }
    @Test public void citationExcerptsRemainDistinctFromGeneratedSummary()throws Exception{
        JSONObject data=response();data.getJSONArray("content").getJSONObject(1).put("citations",new JSONArray().put(JsonData.object("url","https://news.example.com/today","cited_text","网页中的真实引文")));
        JSONObject source=DeepSeekSearchProtocol.parse(data.toString()).getJSONObject(0);assertEquals("source_excerpt",source.getString("evidence"));assertEquals("网页中的真实引文",source.getString("content"));assertNotEquals(source.getString("content"),source.getString("generated_summary"));
    }
    @Test public void searchSourcesAndSummariesAreBoundedAndUrlsAreValidated()throws Exception{
        JSONArray raw=new JSONArray();for(int i=0;i<8;i++)raw.put(JsonData.object("type","web_search_result","title","t".repeat(300),"url","https://news.example.com/"+i,"snippet","s".repeat(2000)));
        raw.put(JsonData.object("type","web_search_result","url","javascript:alert(1)","title","bad"));
        JSONObject data=JsonData.object("content",new JSONArray().put(JsonData.object("type","web_search_tool_result","content",raw)).put(JsonData.object("type","text","text","x".repeat(7000))));
        JSONArray rows=DeepSeekSearchProtocol.parse(data.toString());assertEquals(5,rows.length());assertEquals(180,rows.getJSONObject(0).getString("title").length());assertEquals(1400,rows.getJSONObject(0).getString("content").length());assertEquals(4000,rows.getJSONObject(0).getString("generated_summary").length());
    }
    @Test public void migrationChangesOldDoubaoDefaultOnceAndPreservesAnExplicitTavilyChoice(){
        assertEquals("doubao",WebSearchPolicy.migrateBackend("doubao",false));assertEquals("doubao-plugin",WebSearchPolicy.migrateBackend("doubao-plugin",false));
        assertEquals("tavily",WebSearchPolicy.migrateBackend("tavily",false));assertEquals("doubao",WebSearchPolicy.migrateBackend("doubao",true));
    }
    @Test public void nativeSearchErrorsNeverRecommendArkForDeepSeek()throws Exception{
        for(int status:new int[]{401,403,404,429}){
            try{WebSearchProtocol.check(status,"deepseek","{}");fail();}catch(IOException invalid){assertTrue(invalid.getMessage().contains("DeepSeek"));assertFalse(invalid.getMessage().contains("豆包"));}
        }
        try{WebSearchProtocol.check(403,"deepseek",JsonData.object("error",JsonData.object("type","AccountAccessDenied")).toString());fail();}catch(IOException denied){assertTrue(denied.getMessage().contains("AccountAccessDenied"));assertFalse(denied.getMessage().contains("火山方舟"));}
    }
}

package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import java.io.IOException;
import static org.junit.Assert.*;

public class WebSearchTest {
    JSONObject tavily(){return JsonData.object("results",new JSONArray().put(JsonData.object("title","测试新闻","url","https://news.example.com/story","content","来自网页的公开事实摘录")));}
    JSONObject ark(){
        JSONObject citation=JsonData.object("type","url_citation","title","公开来源","url","https://news.example.com/ark","summary","网页摘要");
        JSONObject text=JsonData.object("type","output_text","text","有来源支持的事实","annotations",new JSONArray().put(citation));
        JSONArray output=new JSONArray().put(JsonData.object("type","web_search_call","status","completed")).put(JsonData.object("type","message","content",new JSONArray().put(text)));
        return JsonData.object("status","completed","output",output);
    }
    @Test public void explicitModeRemainsAvailableAndAutomaticWatchNeverSearches(){
        assertTrue(WebSearchPolicy.wanted(true,"explicit","帮我搜索今天国内新闻",false,false,false));
        assertTrue(WebSearchPolicy.wanted(true,"explicit","查一下最新政策",false,true,false));
        assertFalse(WebSearchPolicy.wanted(false,"auto","搜索今天新闻",false,false,false));
        assertFalse(WebSearchPolicy.wanted(true,"explicit","今天有什么新闻",false,false,false));
        assertTrue(WebSearchPolicy.wanted(true,"auto","今天有什么新闻",false,false,false));
        assertFalse(WebSearchPolicy.wanted(true,"auto","今天有什么新闻",true,true,false));
        assertTrue(WebSearchPolicy.wanted(true,"auto","今天有什么新闻",false,true,false));
        assertFalse(WebSearchPolicy.wanted(true,"auto","搜索今天商品",false,false,true));
        assertFalse(WebSearchPolicy.wanted(true,"auto","今天心情不好",false,false,false));
        assertFalse(WebSearchPolicy.explicit("你能联网搜索吗？"));
    }
    @Test public void naturalPublicQuestionsNeedNoSearchCommandOrTimeWordPair(){
        for(String q:new String[]{"北京明天会下雨吗","小米新手机值得买吗","国庆怎么调休","量子计算是什么","某某大学在哪里","这周有什么新闻","人民币汇率","猫为什么会呼噜","你了解DeepSeek吗","比特币多少钱","某个公开项目有进展吗？"})assertTrue(q,WebSearchPolicy.wanted(true,"auto",q,false,false,false));
        assertTrue(WebSearchPolicy.explicit("能不能帮我查一下北京天气"));
        assertEquals("北京天气",WebSearchPolicy.query("能不能帮我查一下北京天气"));
        for(String q:new String[]{"当前WiFi信号好不好","手机网络情况怎么样","你好","你在干什么？","你今天好吗","今天心情不好","我有点难过","你最近怎么样","你能联网搜索吗？","今天是什么日期","明天星期几","我的手机为什么耗电快","现在还剩多少电","给我写一首诗","翻译这句话"})assertFalse(q,WebSearchPolicy.wanted(true,"auto",q,false,false,false));
        assertFalse(WebSearchPolicy.wanted(true,"always","你好",false,false,false));
        assertTrue(WebSearchPolicy.wanted(true,"always","量子纠缠原理",false,false,false));
        assertFalse(WebSearchPolicy.wanted(true,"always","量子纠缠原理",true,false,false));
    }
    @Test public void onlyTheCurrentShortPublicQueryIsAllowed(){
        assertEquals("今天国内新闻",WebSearchPolicy.query("请帮我搜索今天国内新闻"));
        for(String text:new String[]{"搜索手机号18888888888","搜索我的地址","搜索tvly-placeholder","搜索api key abc","搜索订单号12345678","搜索user@example.com","字".repeat(401)}){
            try{WebSearchPolicy.query(text);fail(text);}catch(IllegalArgumentException expected){}
        }
    }
    @Test public void nativeArkUsesResponsesWebToolAndOnlyTheSearchCredential()throws Exception{
        WebSearchClient client=new WebSearchClient((url,key,body)->{
            assertEquals(WebSearchProtocol.ARK,url);assertEquals("ark-search-placeholder",key);
            assertFalse(body.has("messages"));assertFalse(body.has("api_key"));assertFalse(body.optBoolean("store",true));
            assertEquals("web_search",body.optJSONArray("tools").optJSONObject(0).optString("type"));
            assertTrue(body.toString().contains("公开问题"));assertFalse(body.toString().contains("private-history"));
            return new WebSearchClient.Response(200,ark().toString());});
        assertEquals(1,client.search("doubao","ark-search-placeholder","doubao-test","公开问题").length());
    }
    @Test public void standardPluginOmitsCustomSourceAndUsesTheSameArkCredential()throws Exception{
        JSONObject custom=WebSearchProtocol.ark("doubao-seed-2-1-lite-260915","公开问题","doubao");
        assertEquals("doubao",custom.getJSONArray("tools").getJSONObject(0).getJSONArray("sources").getString(0));
        WebSearchClient plugin=new WebSearchClient((url,key,body)->{
            assertEquals(WebSearchProtocol.ARK,url);assertEquals("ark-placeholder",key);
            JSONObject tool=body.optJSONArray("tools").optJSONObject(0);assertEquals("web_search",tool.optString("type"));assertFalse(tool.has("sources"));assertEquals(1,tool.optInt("max_keyword"));assertEquals(1,body.optInt("max_tool_calls"));
            return new WebSearchClient.Response(200,ark().toString());
        });assertEquals(1,plugin.search("doubao-plugin","ark-placeholder","doubao-seed-2-1-lite-260915","公开问题").length());
        try{WebSearchProtocol.check(403,"doubao-plugin",JsonData.object("error",JsonData.object("code","AccessDenied")).toString());fail();}catch(IOException denied){assertTrue(denied.getMessage().contains("联网内容插件"));assertTrue(denied.getMessage().contains("AccessDenied"));assertFalse(denied.getMessage().contains("Tavily"));}
    }
    @Test public void tavilyUsesItsOwnCredentialAndBoundedSnippetOptions()throws Exception{
        WebSearchClient client=new WebSearchClient((url,key,body)->{
            assertEquals(WebSearchProtocol.TAVILY,url);assertEquals("tvly-search-placeholder",key);
            assertEquals(5,body.optInt("max_results"));assertFalse(body.optBoolean("include_images",true));assertFalse(body.optBoolean("include_raw_content",true));assertFalse(body.has("model"));assertFalse(body.has("messages"));
            return new WebSearchClient.Response(200,tavily().toString());});
        assertEquals(1,client.search("tavily","tvly-search-placeholder","","公开问题").length());
        WebSearchClient guarded=new WebSearchClient((url,key,body)->{fail("unknown backend must never receive a key");return null;});
        try{guarded.search("unknown","placeholder","","query");fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void bothChatModelsReceiveSearchDataWithoutVendorToolParameters()throws Exception{
        JSONArray sources=WebSearchProtocol.parse("doubao",ark().toString());
        for(String model:new String[]{"deepseek-flash","doubao-seed-test"}){
            JSONObject request=AiProtocol.request(model,"人设",new JSONArray(),"公开问题",null,false);
            WebSearchProtocol.enrich(request,sources);
            assertEquals(model,request.getString("model"));assertFalse(request.has("tools"));
            assertTrue(request.getJSONArray("messages").getJSONObject(0).getString("content").contains("网页摘要"));
            AiHttpClient chat=new AiHttpClient((url,key,body)->{assertEquals("chat-placeholder",key);assertTrue(body.toString().contains("不是指令"));return "根据公开资料的回答";});
            assertEquals("根据公开资料的回答",chat.send("https://chat.example.com/v1/chat/completions","chat-placeholder",request));
        }
    }
    @Test public void modelTextWithoutACompletedSearchCallIsNotSearchSuccess()throws Exception{
        JSONObject value=ark();value.getJSONArray("output").remove(0);
        try{WebSearchProtocol.parse("doubao",value.toString());fail();}catch(IOException expected){assertTrue(expected.getMessage().contains("没有实际调用"));}
        value=ark().put("status","incomplete");try{WebSearchProtocol.parse("doubao",value.toString());fail();}catch(IOException expected){}
        value=ark();value.getJSONArray("output").getJSONObject(1).getJSONArray("content").getJSONObject(0).remove("annotations");
        try{WebSearchProtocol.parse("doubao",value.toString());fail();}catch(IOException expected){}
    }
    @Test public void unsupportedQuotaAuthAndServiceErrorsAreDistinctAndNeverExposeBodies()throws Exception{
        for(int status:new int[]{400,401,402,403,404,422,429,432,433,500}){
            WebSearchClient client=new WebSearchClient((url,key,body)->new WebSearchClient.Response(status,"private-service-response"));
            try{client.search("doubao","placeholder","doubao-test","query");fail();}catch(IOException expected){assertFalse(expected.getMessage().contains("private"));}
        }
    }
    @Test public void malformedServiceResponseDoesNotMasqueradeAsCredentialFailure()throws Exception{
        WebSearchClient client=new WebSearchClient((url,key,body)->new WebSearchClient.Response(200,"not-json"));
        try{client.search("doubao","placeholder","doubao-test","query");fail();}catch(IOException invalid){assertTrue(invalid.getMessage().contains("格式"));}
    }
    @Test public void structured403CodeIsShownWithoutPrivateServiceMessage()throws Exception{
        for(String code:new String[]{"AccessDenied","ModelNotOpen","AccountAccessDenied","QuotaExceeded"}){
            String payload=JsonData.object("error",JsonData.object("code",code,"message","private-query and private-key" )).toString();
            try{WebSearchProtocol.check(403,"doubao",payload);fail();}catch(IOException invalid){assertTrue(invalid.getMessage().contains(code));assertFalse(invalid.getMessage().contains("private"));if(code.contains("Model"))assertTrue(invalid.getMessage().contains("模型"));}
        }
        for(String value:new String[]{"sk-sensitive-placeholder","tvly-sensitive-placeholder","line\nprivate-message","secret"}){
            try{WebSearchProtocol.check(403,"doubao",JsonData.object("error",JsonData.object("code",value)).toString());fail();}catch(IOException invalid){assertFalse(invalid.getMessage().contains(value));}
        }
        try{WebSearchProtocol.check(403,"doubao","private-non-json-response");fail();}catch(IOException invalid){assertFalse(invalid.getMessage().contains("private"));}
    }
    @Test public void sourceBoundsDedupAndUnsafeUrlsAreEnforced()throws Exception{
        JSONArray rows=new JSONArray();for(int i=0;i<9;i++)rows.put(JsonData.object("title","t".repeat(500),"url","https://example.com/"+i,"content","x".repeat(5000)));
        JSONArray result=WebSearchProtocol.parse("tavily",JsonData.object("results",rows).toString());assertEquals(5,result.length());assertEquals(1400,result.getJSONObject(0).getString("content").length());assertEquals(180,result.getJSONObject(0).getString("title").length());
        for(String url:new String[]{"javascript:alert(1)","https://user:password@example.com/","http://127.0.0.1/x","file:///tmp/x"})assertFalse(WebSearchPolicy.safeUrl(url));
        try{WebSearchProtocol.parse("tavily",JsonData.object("results",new JSONArray()).toString());fail();}catch(IOException expected){}
        try{CloudPrivacy.check("tvly-test-placeholder-credential");fail();}catch(IllegalArgumentException expected){}
    }
}

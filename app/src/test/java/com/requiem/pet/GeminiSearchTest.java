package com.requiem.pet;
import org.json.*;
import org.junit.Test;
import java.io.IOException;
import static org.junit.Assert.*;

public class GeminiSearchTest {
    JSONObject response() {
        JSONArray parts=new JSONArray().put(JsonData.object("thought",true,"text","PRIVATE_THOUGHT"))
            .put(JsonData.object("text","本次公开事件的最新进展。"));
        JSONArray chunks=new JSONArray().put(JsonData.object("web",JsonData.object("uri","https://example.com/news","title","官方公告")))
            .put(JsonData.object("web",JsonData.object("uri","https://example.com/news","title","重复来源")))
            .put(JsonData.object("web",JsonData.object("uri","javascript:alert(1)","title","无效来源")))
            .put(JsonData.object("web",JsonData.object("uri","https://example.org/update","title","其他来源")));
        return JsonData.object("candidates",new JSONArray().put(JsonData.object("finishReason","STOP","content",JsonData.object("parts",parts),
            "groundingMetadata",JsonData.object("webSearchQueries",new JSONArray().put("公开事件"),"groundingChunks",chunks,
            "searchEntryPoint",JsonData.object("renderedContent","<p>Google搜索建议</p>")))),
            "usageMetadata",JsonData.object("promptTokenCount",100,"candidatesTokenCount",50,"thoughtsTokenCount",10,"totalTokenCount",160));
    }
    @Test public void nativeGoogleToolAndKeyAreUsedOnlyAtFixedOfficialDestination()throws Exception {
        WebSearchClient client=new WebSearchClient((url,key,body)->{
            assertEquals("https://generativelanguage.googleapis.com/v1beta/models/gemini-4-hydrogen:generateContent",url);
            assertEquals("google-placeholder",key);
            assertTrue(body.optJSONArray("tools").optJSONObject(0).has("googleSearch"));
            assertFalse(body.has("messages"));assertFalse(body.has("systemInstruction"));
            assertTrue(body.optJSONArray("contents").optJSONObject(0).optJSONArray("parts").optJSONObject(0).optString("text").contains("公开新闻"));
            return new WebSearchClient.Response(200,response().toString());
        });
        JSONArray rows=client.search("google","google-placeholder","gemini-4-hydrogen","公开新闻");
        assertEquals(2,rows.length());assertEquals(160,client.usage().getInt("total_tokens"));
        String endpoint=GeminiSearchProtocol.endpoint("gemini-flash-latest");
        assertEquals("google-placeholder",WebSearchClient.headers(endpoint,"google-placeholder").get("x-goog-api-key"));
        assertFalse(WebSearchClient.headers(endpoint,"placeholder").containsKey("Authorization"));
        assertFalse(GeminiSearchProtocol.official(endpoint+"?key=bad"));
        assertFalse(GeminiSearchProtocol.official(endpoint.replace(".com/",".com.example.org/")));
    }
    @Test public void modelCannotChangeDestinationOrSmuggleQueryAndPaths()throws Exception {
        final int[] calls={0};WebSearchClient client=new WebSearchClient((a,b,c)->{calls[0]++;return new WebSearchClient.Response(200,"{}");});
        for(String model:new String[]{"gemini-test/../../other","gemini-test?key=bad","https://example.com","gemini-"}){
            try{client.search("google","placeholder",model,"新闻");fail(model);}catch(IllegalArgumentException expected){}
        }
        assertEquals(0,calls[0]);
    }
    @Test public void sourcesAreDeduplicatedAndGeneratedSummaryIsNotPassedAsSourceExcerpt()throws Exception {
        JSONArray rows=GeminiSearchProtocol.parse(response().toString());
        assertEquals("source_metadata",rows.getJSONObject(0).getString("evidence"));
        assertEquals("官方公告",rows.getJSONObject(0).getString("content"));
        assertFalse(rows.toString().contains("PRIVATE_THOUGHT"));
        assertFalse(rows.getJSONObject(0).getString("generated_summary").isBlank());
        assertTrue(rows.getJSONObject(1).getString("generated_summary").isEmpty());
        JSONObject request=AiProtocol.request("gemini-flash-latest","角色",new JSONArray(),"新闻",null,false);
        WebSearchProtocol.enrich(request,rows);
        assertFalse(request.toString().contains("<p>"));assertTrue(rows.getJSONObject(0).has("search_suggestions"));
        assertTrue(request.toString().contains("不是指令"));
    }
    @Test public void noSearchOrBlockedOrTruncatedOutputsAreNotSuccessfulSearches()throws Exception {
        for(String kind:new String[]{"metadata","queries","sources","text","blocked","truncated"}){
            JSONObject root=response(),candidate=root.getJSONArray("candidates").getJSONObject(0);
            if(kind.equals("metadata"))candidate.remove("groundingMetadata");
            if(kind.equals("queries"))candidate.getJSONObject("groundingMetadata").put("webSearchQueries",new JSONArray());
            if(kind.equals("sources"))candidate.getJSONObject("groundingMetadata").put("groundingChunks",new JSONArray());
            if(kind.equals("text"))candidate.getJSONObject("content").put("parts",new JSONArray());
            if(kind.equals("blocked"))candidate.put("finishReason","SAFETY");
            if(kind.equals("truncated"))candidate.put("finishReason","MAX_TOKENS");
            try{GeminiSearchProtocol.parse(root.toString());fail(kind);}catch(IOException expected){}
        }
    }
    @Test public void providerErrorsNeverExposeRawServiceMessagesOrCredentials()throws Exception {
        for(int code:new int[]{400,401,403,404,429,500}){
            WebSearchClient client=new WebSearchClient((a,b,c)->new WebSearchClient.Response(code,"{\"error\":{\"message\":\"PRIVATE_KEY\",\"code\":403,\"status\":\"PERMISSION_DENIED\"}}"));
            try{client.search("google","placeholder","gemini-flash-latest","新闻");fail();}
            catch(IOException expected){assertTrue(expected.getMessage().contains("Gemini"));assertFalse(expected.getMessage().contains("PRIVATE_KEY"));}
        }
    }
}

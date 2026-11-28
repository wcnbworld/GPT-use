package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;
public class SearchAnswerTest {
    @Test public void removeKnownCitationMarkersButRetainCodeArraysAndLinks(){
        assertEquals("今天有雨。带伞。",SearchAnswer.clean("今天有雨[1][2]。带伞[3]。",3));
        String literal="`x[1]`\n```java\na[2];\n```\n[1,2] [1](https://example.com) [1]: ref [99]";
        assertEquals(literal,SearchAnswer.clean(literal,3));
    }
    @Test public void finalSearchInstructionsRequestPlainAnswersNotWatchLength()throws Exception{
        JSONObject request=AiProtocol.request("deepseek-flash","人设",new JSONArray(),"搜索今天新闻",null,false);
        WebSearchProtocol.enrich(request,new JSONArray());
        String prompt=request.getJSONArray("messages").getJSONObject(0).getString("content");
        assertTrue(prompt.contains("不显示[1][2]"));assertTrue(prompt.contains("用户要求详细时充分回答"));
        assertTrue(prompt.contains("不套用一起看20到50字"));
    }
}

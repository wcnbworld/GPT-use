package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;
public class NewsContentTest {
 @Test public void chinaBodyExcludesRelatedStoriesAndEditor(){String html="<p>导航</p><div class='left_zw'><p>正文一&amp;细节。</p><p>正文二。</p><div class='adEditor'><p>编辑</p></div></div><p>相关推荐</p>";assertEquals("正文一&细节。 正文二。",NewsContent.article(html));}
 @Test public void bbcBodyUsesOnlyTextBlocks(){assertEquals("正文 内容",NewsContent.article("<p>导航</p><div data-component='text-block'><p>正文</p></div><div data-component='text-block'><p>内容</p></div><p>推荐</p>"));}
 @Test public void entitiesAndScriptsAreRemoved(){assertEquals("中文 & 好",NewsContent.clean("<script>bad</script>&#x4e2d;&#25991;&nbsp;&amp; <b>好</b>"));}
 @Test public void headlineAndEmptySummaryAreNotBroadcast(){assertFalse(NewsContent.substantive("标题","标题"));for(String s:new String[]{"","标题","x".repeat(1201)}){try{NewsContent.checkedSummary(s,"标题");fail();}catch(IllegalArgumentException expected){}}assertEquals("摘要".repeat(30),NewsContent.checkedSummary("摘要".repeat(30),"标题"));}
 @Test public void publicSummaryContainsNoPrivateHistory()throws Exception {org.json.JSONObject req=AiProtocol.request("deepseek-flash","总结新闻",new org.json.JSONArray(),"公开新闻正文",null,false,"",false);assertEquals(2,req.getJSONArray("messages").length());assertEquals("公开新闻正文",req.getJSONArray("messages").getJSONObject(1).getString("content"));}
 @Test public void summaryLengthBoundariesAreEnforced(){for(int n:new int[]{49,101,220}){try{NewsContent.checkedSummary("字".repeat(n),"标题");fail("length "+n);}catch(IllegalArgumentException expected){}}for(int n:new int[]{50,75,100})assertEquals(n,NewsContent.checkedSummary("字".repeat(n),"标题").length());}
 @Test public void countsUnicodeCharactersWithoutSplitting(){String summary="字".repeat(99)+"😀";assertEquals(summary,NewsContent.checkedSummary(summary,"标题"));}
}

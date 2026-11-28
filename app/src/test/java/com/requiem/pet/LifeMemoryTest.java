package com.requiem.pet;
import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;
public class LifeMemoryTest {
 @Test public void saveCurrentBypassesLiteralNoteAndPurchaseRoutes(){
  for(String s:new String[]{"帮我记一下这个","请帮我保存当前页","记住这个吧","帮我记下当前画面","帮我记一下这家店"}){assertTrue(s,LifeMemory.saveCurrent(s));assertFalse(s,TaskCommand.matches(s));assertEquals(LocalCommand.Kind.CHAT,LocalCommand.classify(s));}
  for(String s:new String[]{"能不能帮我记一下这个？","不要记住这个","我记住这个了","帮我记一下今天的想法","记录当前页购买的东西"})assertFalse(s,LifeMemory.saveCurrent(s));
  assertTrue(TaskCommand.matches("帮我记一下今天的想法"));assertTrue(ManualPurchase.matches("记录当前页购买的东西"));
 }
 @Test public void continuityIsBoundedFreshAndClearsWithoutPersistedImages(){
  LifeMemory book=new LifeMemory();book.add("看看这个","红色杯子","first","淘宝",100);book.add("另外一个","白色杯子","second","山姆",200);book.add("新页面","绿色杯子","third","浏览器",300);
  assertEquals("third",book.latestVisual(400).image);String text=book.context(400);assertFalse(text.contains("红色杯子"));assertTrue(text.contains("淘宝")==false);assertTrue(text.contains("不是当前画面"));
  assertNull(book.latestVisual(300+LifeMemory.TTL+1));assertEquals("",book.context(300+LifeMemory.TTL+1));book.add("x","okay","a","app",1000000);book.clear();assertNull(book.latestVisual(1000001));
 }
 @Test public void oldSceneIsExplicitHistoricalMessageAndDoesNotReplaceCurrentInput()throws Exception{
  LifeMemory book=new LifeMemory();book.add("杯子","玻璃杯","oldBase64","山姆",100);
  JSONObject request=AiProtocol.request("deepseek-flash","人设",new JSONArray(),"刚才那个呢","newBase64",false);
  LifeMemory.enrich(request,book.context(200),book.latestVisual(200),true);
  JSONArray messages=request.getJSONArray("messages");assertEquals(3,messages.length());assertTrue(messages.getJSONObject(1).getJSONArray("content").getJSONObject(0).getString("text").contains("历史截图"));assertTrue(messages.getJSONObject(1).toString().contains("oldBase64"));assertTrue(messages.getJSONObject(2).toString().contains("newBase64"));
 }
 @Test public void textOnlyProfileNeverReceivesHistoricalImage()throws Exception{
  LifeMemory book=new LifeMemory();book.add("a","b","secretImage","app",100);
  JSONObject request=AiProtocol.request("deepseek-chat","p",new JSONArray(),"刚才那个呢",null,false);LifeMemory.enrich(request,book.context(200),book.latestVisual(200),false);
  assertFalse(request.toString().contains("secretImage"));assertEquals(2,request.getJSONArray("messages").length());
 }
 @Test public void quietResponsesDoNotReplaceUsefulTopic(){LifeMemory book=new LifeMemory();book.add("商品","实用的杯子","i","shop",100);book.add("无变化","[SILENT]","j","shop",200);assertEquals("i",book.latestVisual(300).image);assertTrue(LifeMemory.recall("刚才记的是什么"));assertFalse(LifeMemory.recall("当前有什么"));}
}

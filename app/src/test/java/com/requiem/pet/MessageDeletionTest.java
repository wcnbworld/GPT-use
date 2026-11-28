package com.requiem.pet;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class MessageDeletionTest {
 private JSONObject row(String id,String role,String text)throws Exception{return new JSONObject().put("sync_id",id).put("role",role).put("content",text).put("time",123).put("category","chat");}
 @Test public void removesOnlyTheSelectedMessageDespiteIdenticalText()throws Exception{JSONArray a=new JSONArray().put(row("a","user","同样文字")).put(row("b","user","同样文字")).put(row("c","assistant","答复"));String before=a.toString();JSONArray b=MessageDeletion.remove(a,"b");assertEquals(2,b.length());assertEquals("a",b.getJSONObject(0).getString("sync_id"));assertEquals("c",b.getJSONObject(1).getString("sync_id"));assertEquals(before,a.toString());}
 @Test public void doesNotDeleteTheOtherHalfOfTheTurn()throws Exception{JSONArray a=new JSONArray().put(row("u","user","提问")).put(row("r","assistant","回复"));assertEquals("r",MessageDeletion.remove(a,"u").getJSONObject(0).getString("sync_id"));assertEquals("u",MessageDeletion.remove(a,"r").getJSONObject(0).getString("sync_id"));}
 @Test public void staleIdDoesNotDeleteAnyOtherMessage()throws Exception{JSONArray a=new JSONArray().put(row("a","user","原文"));try{MessageDeletion.remove(a,"missing");fail();}catch(IllegalArgumentException expected){}assertEquals(1,a.length());}
 @Test public void duplicateIdsFailClosed()throws Exception{JSONArray a=new JSONArray().put(row("same","user","一")).put(row("same","assistant","二"));try{MessageDeletion.remove(a,"same");fail();}catch(IllegalArgumentException expected){}assertEquals(2,a.length());}
 @Test public void invalidIdCannotMeanClearAll()throws Exception{JSONArray a=new JSONArray().put(row("a","user","原文"));for(String id:new String[]{null,"","x".repeat(129)})try{MessageDeletion.remove(a,id);fail();}catch(IllegalArgumentException expected){}assertEquals(1,a.length());}
 @Test public void removesOnlyTopicsFromThatMessage()throws Exception{JSONArray a=new JSONArray().put(new JSONObject().put("message_id","a").put("title","一")).put(new JSONObject().put("message_id","b").put("title","二"));assertEquals("二",MessageDeletion.removeTopics(a,"a").getJSONObject(0).getString("title"));assertEquals(2,a.length());}
 @Test public void latestAssistantIsIdentifiedByIdNotRepeatedText()throws Exception{JSONArray a=new JSONArray().put(row("old","assistant","相同回复")).put(row("new","assistant","相同回复")).put(row("user","user","追问"));assertFalse(MessageDeletion.lastAssistant(a,"old"));assertTrue(MessageDeletion.lastAssistant(a,"new"));assertFalse(MessageDeletion.lastAssistant(a,"user"));}
}

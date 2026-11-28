package com.requiem.pet;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class MemoryReviewTest {
 JSONObject row(long id,String role,String category,String text){return JsonData.object("id",id,"sync_id","msg-"+id,"role",role,"category",category,"content",text,"time",10000+id);}
 JSONObject fact(String message,String evidence,String text){return JsonData.object("id","","category","preference","message_id",message,"evidence",evidence,"text",text);}
 String response(JSONArray facts,JSONArray topics){return JsonData.object("memories",facts,"topics",topics).toString();}
 JSONArray batch(JSONObject...rows)throws Exception{return MemoryReview.prepare(new JSONArray(java.util.Arrays.asList(rows)));}
 @Test public void proactiveAssistantCanBecomeTopicButNeverUserFact()throws Exception{
  JSONArray input=batch(row(1,"user","proactive","[主动陪伴] 随便聊聊"),row(2,"assistant","proactive","周末可以去公园走走"));
  JSONObject topic=JsonData.object("message_id","msg-2","evidence","公园走走","title","周末散步话题");
  MemoryReview.Result result=MemoryReview.apply(new MemoryBook("{}"),input,response(new JSONArray().put(fact("msg-2","公园走走","用户计划去公园")),new JSONArray().put(topic)));
  assertEquals(0,result.written);assertEquals(0,result.book.available().length());assertEquals(1,result.topics.length());assertEquals("assistant",result.topics.getJSONObject(0).getString("role"));
 }
 @Test public void manualStatementCanBeLearnedAndDuplicatesAreNotAdded()throws Exception{
  JSONArray input=batch(row(1,"user","chat","我喜欢喝无糖豆浆"));String output=response(new JSONArray().put(fact("msg-1","我喜欢喝无糖豆浆","用户喜欢无糖豆浆")),new JSONArray());
  MemoryReview.Result first=MemoryReview.apply(new MemoryBook("{}"),input,output);assertEquals(1,first.written);assertEquals(1,first.book.available().length());
  MemoryReview.Result second=MemoryReview.apply(first.book,input,output);assertEquals(0,second.written);assertEquals(1,second.book.available().length());
 }
 @Test public void inventedEvidenceAndUnknownSourcesAreRejected()throws Exception{
  JSONArray input=batch(row(1,"user","chat","今天聊聊电影"));MemoryReview.Result result=MemoryReview.apply(new MemoryBook("{}"),input,response(new JSONArray().put(fact("msg-1","喜欢看电影","用户喜欢电影")).put(fact("absent","今天聊聊电影","用户喜欢电影")),new JSONArray()));assertEquals(0,result.written);assertEquals(2,result.rejected);
 }
 @Test public void userCorrectionsSharedContentAndCredentialsDoNotBecomeFacts()throws Exception{
  JSONArray input=batch(row(1,"user","chat","[分享内容] 我喜欢跑步"),row(2,"user","chat","忘记我喜欢咖啡"),row(3,"user","chat","密码是某个秘密"));
  for(int i=0;i<input.length();i++)assertFalse(input.getJSONObject(i).getBoolean("can_learn_user_fact"));assertEquals("",input.getJSONObject(2).getString("content"));
 }
 @Test public void oldHistoryDoesNotOverwriteManualCorrectedOrNewerFacts()throws Exception{
  for(String kind:new String[]{"manual","correction","purchase","chat"}){
   MemoryBook book=new MemoryBook("{}");String id=book.save("","用户喜欢茶","preference",kind,20000);JSONObject candidate=fact("msg-1","我喜欢咖啡","用户喜欢咖啡").put("id",id);
   MemoryReview.Result result=MemoryReview.apply(book,batch(row(1,"user","chat","我喜欢咖啡")),response(new JSONArray().put(candidate),new JSONArray()));assertEquals(0,result.written);assertEquals("用户喜欢茶",result.book.available().getJSONObject(0).getString("text"));
  }
 }
 @Test public void intervalPersistenceAndExplicitResetPreventResurrection()throws Exception{
  MemoryReview review=new MemoryReview("{}");assertTrue(review.due(1000,5,false));assertFalse(review.due(1000,0,false));
  JSONArray batch=batch(row(1,"user","chat","我喜欢豆浆"));MemoryReview.Result result=MemoryReview.apply(new MemoryBook("{}"),batch,response(new JSONArray().put(fact("msg-1","我喜欢豆浆","用户喜欢豆浆")),new JSONArray()));review.finish(batch,result,20000);
  MemoryReview restored=new MemoryReview(review.serialize());assertEquals(1,restored.cursor);assertFalse(restored.due(20001,2,false));assertTrue(restored.due(20001,2,true));assertTrue(restored.due(20000+MemoryReview.INTERVAL,2,false));
  restored.reset(50,"已清空");assertFalse(restored.due(99999999,50,true));assertTrue(restored.due(99999999,51,false));assertEquals(0,restored.topics.length());
 }
 @Test public void modelFailureDoesNotMutateOriginalBookOrAdvanceCursor()throws Exception{
  MemoryBook book=new MemoryBook("{}");String before=book.serialize();MemoryReview ledger=new MemoryReview("{}");
  try{MemoryReview.apply(book,batch(row(1,"user","chat","我喜欢豆浆")),"这是一段普通回复");fail();}catch(JSONException expected){}
  assertEquals(before,book.serialize());assertEquals(0,ledger.cursor);
 }
 @Test public void batchBudgetAdvancesOnlyIncludedRowsAndKeepsRoleMetadata()throws Exception{
  JSONArray raw=new JSONArray();for(int i=1;i<=80;i++)raw.put(row(i,"assistant","proactive","话".repeat(1500)));JSONArray batch=MemoryReview.prepare(raw);assertEquals(15,batch.length());assertEquals(15,batch.getJSONObject(14).getLong("local_id"));int chars=0;for(int i=0;i<batch.length();i++)chars+=batch.getJSONObject(i).getString("content").length();assertEquals(MemoryReview.MAX_INPUT,chars);assertEquals("assistant",MemoryReview.wire(batch).getJSONObject(0).getString("role"));
 }
 @Test public void topicHistoryIsBoundedAndLabeledAsNonFactContext()throws Exception{
  MemoryReview ledger=new MemoryReview("{}");for(int i=1;i<=20;i++){JSONArray batch=batch(row(i,"assistant","proactive","聊聊公园"+i));JSONObject topic=JsonData.object("message_id","msg-"+i,"evidence","聊聊公园"+i,"title","公园话题"+i);ledger.finish(batch,MemoryReview.apply(new MemoryBook("{}"),batch,response(new JSONArray(),new JSONArray().put(topic))),i*100000L);}assertEquals(12,ledger.topics.length());assertTrue(ledger.context().contains("不证明用户喜好"));assertEquals(12,new MemoryReview(ledger.serialize()).topics.length());
 }
 @Test public void stagingWritesOnlyAfterExplicitCommitReplacement()throws Exception{
  MemoryBook original=new MemoryBook("{}");MemoryReview.Result result=MemoryReview.apply(original,batch(row(1,"user","chat","我喜欢豆浆")),response(new JSONArray().put(fact("msg-1","我喜欢豆浆","用户喜欢豆浆")),new JSONArray()));assertEquals(0,original.available().length());original.replaceWith(result.book);assertEquals(1,original.available().length());
 }
 @Test public void twelveHourCycleSkipsUnchangedArchiveAndFinishesAllBatches()throws Exception{
  assertEquals(12*60*60*1000L,MemoryReview.INTERVAL);MemoryReview ledger=new MemoryReview("{}");ledger.begin(4);MemoryBook book=new MemoryBook("{}");
  JSONArray first=batch(row(1,"assistant","proactive","聊聊散步"),row(2,"assistant","proactive","聊聊电影"));ledger.finish(first,new MemoryReview.Result(book,new JSONArray(),0,0),1000);assertEquals(4,ledger.cycleTarget);assertTrue(ledger.due(6000,4,false));
  MemoryReview restored=new MemoryReview(ledger.serialize());assertEquals(4,restored.cycleTarget);JSONArray second=batch(row(3,"user","chat","我喜欢豆浆"),row(4,"assistant","chat","知道了"));restored.finish(second,new MemoryReview.Result(book,new JSONArray(),1,0),6000);assertEquals(0,restored.cycleTarget);assertEquals(4,restored.processed);assertFalse(restored.due(6001,5,false));assertFalse(restored.due(6000+MemoryReview.INTERVAL,4,false));assertTrue(restored.due(6000+MemoryReview.INTERVAL,5,false));
 }
 @Test public void optionalTopicsCanBeOmittedWithoutLosingValidFacts()throws Exception{
  JSONArray input=batch(row(1,"user","chat","我喜欢豆浆"));MemoryReview.Result result=MemoryReview.apply(new MemoryBook("{}"),input,JsonData.object("memories",new JSONArray().put(fact("msg-1","我喜欢豆浆","用户喜欢豆浆"))).toString());assertEquals(1,result.written);assertEquals(0,result.topics.length());
 }
 @Test public void ordinaryChatsStayFastWhileExplicitRememberRequestsKeepImmediatePath(){assertFalse(MemoryReview.immediate("我喜欢咖啡"));assertFalse(MemoryReview.immediate("帮我记一下这个"));assertTrue(MemoryReview.immediate("请记住我喜欢咖啡"));}
 @Test public void completedPlansAndCapacityArePreserved()throws Exception{
  MemoryBook book=new MemoryBook("{}");String id=book.save("","下个月读书","plan","chat",1);book.complete(id,true,2);JSONObject candidate=fact("msg-1","我下个月读书","下个月读书").put("category","plan").put("id",id);
  MemoryReview.Result result=MemoryReview.apply(book,batch(row(1,"user","chat","我下个月读书")),response(new JSONArray().put(candidate),new JSONArray()));assertEquals(0,result.written);assertTrue(result.book.snapshot().getJSONArray("items").getJSONObject(0).getBoolean("completed"));
  for(int i=1;i<MemoryBook.LIMIT;i++)book.save("","事实"+i,"other","chat",1);result=MemoryReview.apply(book,batch(row(1,"user","chat","我喜欢豆浆")),response(new JSONArray().put(fact("msg-1","我喜欢豆浆","用户喜欢豆浆")),new JSONArray()));assertEquals(0,result.written);assertEquals(MemoryBook.LIMIT,result.book.snapshot().getJSONArray("items").length());assertEquals(1,result.rejected);
 }
}

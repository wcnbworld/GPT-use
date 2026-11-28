package com.requiem.pet;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class PhoneOfferStateTest {
 @Test public void noCommandIsExposedAndOneClickConsumesAllAlternatives()throws Exception{
  PhoneOfferState state=new PhoneOfferState();state.offer(PhoneIntent.suggest("微信太吵了"),10);JSONArray actions=state.snapshot(11);assertEquals(2,actions.length());assertFalse(actions.toString().contains("command"));assertEquals(0,state.forReply("自动新闻",11).length());assertEquals(2,state.forReply(PhoneIntent.suggest("微信太吵了").reply,11).length());
  assertEquals("打开声音设置",state.take(actions.getJSONObject(1).getString("id"),12));assertEquals(0,state.snapshot(13).length());
  try{state.take(actions.getJSONObject(0).getString("id"),14);fail();}catch(IllegalArgumentException expected){}
 }
 @Test public void expiryReplacementAndNewMessageClearPreventStaleExecution()throws Exception{
  PhoneOfferState state=new PhoneOfferState();state.offer(PhoneIntent.suggest("微信通知好烦"),100);String first=state.snapshot(100).getJSONObject(0).getString("id");
  state.offer(PhoneIntent.suggest("屏幕太亮了"),200);try{state.take(first,201);fail();}catch(IllegalArgumentException expected){}
  String current=state.snapshot(201).getJSONObject(0).getString("id");state.clear();try{state.take(current,202);fail();}catch(IllegalArgumentException expected){}
  state.offer(PhoneIntent.suggest("屏幕太亮了"),300);assertEquals(0,state.snapshot(300+5*60*1000).length());
 }
 @Test public void arbitraryOrReplayedTokensCannotBecomeCommands()throws Exception{
  PhoneOfferState state=new PhoneOfferState();state.offer(PhoneIntent.suggest("微信通知好烦"),5);try{state.take("打开微信",6);fail();}catch(IllegalArgumentException expected){}
  String id=state.snapshot(6).getJSONObject(0).getString("id");assertEquals("打开微信的通知设置",state.take(id,7));try{state.take(id,8);fail();}catch(IllegalArgumentException expected){}
 }
}

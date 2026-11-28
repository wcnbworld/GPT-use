package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class PhoneIntentTest {
 @Test public void explicitRequestsStillExecuteThroughTheLocalPhoneRoute(){
  for(String q:new String[]{"帮我关闭微信通知","请帮我打开B站","设置静音","把手机调成静音","把微信关掉","给桌宠开悬浮窗","点击“搜索”"})assertEquals(q,LocalCommand.Kind.PHONE,LocalCommand.classify(q));
 }
 @Test public void questionsNegationQuotesAndHypotheticalsNeverExecute(){
  for(String q:new String[]{"打开微信吗","关闭微信呢","打开系统设置安全吗","设置静音会不会漏电话","如果打开微信","假如关闭微信","比如打开微信","不要打开微信","别关闭微信","“打开微信”","我昨天打开微信了","微信通知好烦","静音"})assertEquals(q,LocalCommand.Kind.CHAT,LocalCommand.classify(q));
  for(String q:new String[]{"如果打开微信","不要打开微信","打开微信吗"})try{PhoneCommand.parse(q);fail(q);}catch(IllegalArgumentException expected){}
 }
 @Test public void notificationComplaintOnlyOffersNavigation(){
  PhoneIntent.Proposal p=PhoneIntent.suggest("微信通知好烦");assertNotNull(p);assertEquals(1,p.actions.size());assertEquals("打开微信的通知设置",p.actions.get(0).command);assertTrue(p.reply.contains("还没有"));
  assertEquals("settings",PhoneCommand.parse(p.actions.get(0).command).kind);assertNotNull(PhoneIntent.suggest("B站通知怎么关闭"));assertEquals("打开通知设置",PhoneIntent.suggest("通知太多了").actions.get(0).command);
 }
 @Test public void ambiguousNoiseDoesNotAssumeWhetherItIsNotificationsOrMedia(){
  PhoneIntent.Proposal p=PhoneIntent.suggest("微信太吵了");assertNotNull(p);assertEquals(2,p.actions.size());assertEquals("打开声音设置",p.actions.get(1).command);
 }
 @Test public void displayAndVolumeComplaintsOfferSettingsRatherThanDirectChange(){
  for(String q:new String[]{"屏幕太亮了","手机音量太小","手机怎么静音","静音"}){PhoneIntent.Proposal p=PhoneIntent.suggest(q);assertNotNull(q,p);for(PhoneIntent.Action a:p.actions)assertEquals(q,"settings",PhoneCommand.parse(a.command).kind);}
 }
 @Test public void unrelatedHistoricalNegatedAndExplanatoryTextHasNoActionButtons(){
  for(String q:new String[]{"你好","昨天微信通知好烦","如果微信通知很多怎么办","不要调整微信通知","微信通知为什么一直响","微信通知不烦了","之前微信通知好烦","微信通知怎么关，我的笔记里有记录","微信没那么吵了","这段笔记写着“微信通知好烦”"})assertNull(q,PhoneIntent.suggest(q));
 }
}

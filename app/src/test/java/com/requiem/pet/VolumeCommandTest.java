package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class VolumeCommandTest {
 private VolumeCommand command(String q){assertEquals(q,LocalCommand.Kind.PHONE,LocalCommand.classify(q));PhoneCommand c=PhoneCommand.parse(q);assertEquals(q,"volume",c.kind);return VolumeCommand.decode(c.argument);}
 @Test public void commonWordOrdersReachLocalAudioRatherThanTheModel(){
  for(String q:new String[]{"调大媒体音量","帮我提高媒体音量","把媒体音量调高一点","媒体音量大一点","增加手机音量两格","音量增加一格","大点声","再调大媒体音量一点点","声音再大一点","调大一点媒体音量","把手机的音量调大一点"})assertTrue(q,command(q).value>0);
  for(String q:new String[]{"调低媒体音量","把声音调小一点","声音小点","降低音乐音量两格"})assertTrue(q,command(q).value<0);
 }
 @Test public void explicitTargetsNeverFallBackToMediaStream(){
  assertEquals("ring",command("把铃声音量调小一点").stream);assertEquals("notification",command("调高通知音量").stream);assertEquals("alarm",command("闹钟音量调到50%").stream);assertEquals("media",command("手机音量调到一半").stream);
 }
 @Test public void percentagesChineseNumbersAndLevelsAreDifferent(){
  for(String q:new String[]{"媒体音量调到50%","把媒体音量设置成百分之五十","音量调到一半"}){VolumeCommand c=command(q);assertEquals("percent",c.mode);assertEquals(50,c.value,0);}
  assertEquals(50.5,command("音量调到50.5%").value,0);assertEquals("level",command("音量调到五格").mode);assertEquals(0,command("音量调到零").value,0);assertEquals(0,command("关闭媒体声音").value,0);assertEquals(100,command("音量调到最大").value,0);
 }
 @Test public void invalidExplicitRequestsGetLocalErrorsInsteadOfModelPromises(){
  for(String q:new String[]{"音量调到150%","音量调到-1%","音量调到50","音量调到2.5格","调大媒体音量然后打开微信"}){assertEquals(q,LocalCommand.Kind.PHONE,LocalCommand.classify(q));try{PhoneCommand.parse(q);fail(q);}catch(IllegalArgumentException expected){}}
 }
 @Test public void questionsNegationAndComplaintsKeepTheirExistingBehavior(){
  for(String q:new String[]{"媒体音量太小","怎么调大媒体音量","不要调大媒体音量","如果调小媒体音量","调大媒体音量吗"})assertEquals(q,LocalCommand.Kind.CHAT,LocalCommand.classify(q));
  assertNotNull(PhoneIntent.suggest("媒体音量太小"));
 }
}

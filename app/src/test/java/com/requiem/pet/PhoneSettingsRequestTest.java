package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class PhoneSettingsRequestTest {
 private void expect(String q,String page,String app){PhoneCommand c=PhoneCommand.parse(q);assertEquals(q,"settings",c.kind);assertEquals(q,page,c.argument);assertEquals(q,app,c.appName);assertEquals(q,LocalCommand.Kind.PHONE,LocalCommand.classify(q));}
 @Test public void specificInstalledAppSettingsUseSameAliasTarget(){
  expect("帮我打开B站的通知设置","app_notifications","B站");expect("打开bilibili通知设置","app_notifications","bilibili");expect("设置微信的通知","app_notifications","微信");
  expect("打开微信的权限管理页面","app_info","微信");expect("管理淘宝的权限","app_info","淘宝");expect("打开B站的应用详情","app_info","B站");expect("打开B站的麦克风权限设置","app_info","B站");expect("给桌宠开启相机权限","app_info","桌宠");
 }
 @Test public void explicitPermissionRequestsNavigateRatherThanGrant(){
  expect("给B站开通知","app_notifications","B站");expect("我想给B站开启通知","app_notifications","B站");expect("把微信的通知关掉","app_notifications","微信");expect("关闭B站通知","app_notifications","B站");
  expect("给桌宠开悬浮窗","app_overlay","桌宠");expect("给桌宠取消电池优化","app_battery","桌宠");expect("允许桌宠后台运行","app_battery","桌宠");expect("打开微信的自启动设置","app_battery","微信");
 }
 @Test public void genericSystemNotificationsDoNotSilentlyTargetThePet(){
  expect("打开通知设置","notifications","");expect("打开通知使用权限","notification_access","");expect("打开应用权限管理","apps","");expect("打开悬浮窗权限","overlay","");expect("打开桌宠的通知设置","app_notifications","桌宠");
 }
 @Test public void detailedCommonSystemPagesAreAvailable(){
  expect("打开输入法设置","keyboard","");expect("进入日期和时间设置","datetime","");expect("打开默认应用设置","default_apps","");expect("打开流量使用情况","data_usage","");expect("打开热点设置","hotspot","");expect("打开VPN设置","vpn","");expect("打开存储空间","storage","");expect("打开无障碍权限","accessibility","");
  expect("设置自动锁屏时间为30秒","display","");expect("把屏幕亮度调到50%","display","");expect("前往电池优化设置","battery_optimization","");
 }
 @Test public void questionsStoriesNegationAndMultiStepInstructionsNeverBecomeSettingsRequests(){
  for(String q:new String[]{"怎么给B站开通知","为什么打开通知设置","我昨天打开B站通知设置了","如果打开微信的权限设置","不要打开微信的通知设置","打开微信通知设置然后关闭蓝牙","同时打开B站的通知设置和权限设置"}){assertNull(q,PhoneSettingsRequest.parse(q));}
  for(String q:new String[]{"怎么给B站开通知","我昨天打开B站通知设置了","不要打开微信的通知设置"})assertEquals(q,LocalCommand.Kind.CHAT,LocalCommand.classify(q));
 }
 @Test public void applicationLaunchAndAudioKeepTheirOwnRoutes(){
  assertEquals("open",PhoneCommand.parse("麻烦打开B站").kind);assertEquals("B站",PhoneCommand.parse("打开一下B站").argument);assertEquals("ringer",PhoneCommand.parse("设置静音").kind);assertEquals("volume",PhoneCommand.parse("把音量调小一点").kind);
 }
}

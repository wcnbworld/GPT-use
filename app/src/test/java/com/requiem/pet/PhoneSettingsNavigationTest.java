package com.requiem.pet;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class PhoneSettingsNavigationTest {
 @Test public void notificationTargetIsPassedAsPackageExtraNotThePetsPackage(){
  List<PhoneSettingsNavigation.Destination> routes=PhoneSettingsNavigation.destinations("app_notifications","tv.danmaku.bili");
  assertEquals("android.settings.APP_NOTIFICATION_SETTINGS",routes.get(0).action);assertEquals("tv.danmaku.bili",routes.get(0).extraPackage);assertEquals("",routes.get(0).uriPackage);
  assertEquals("tv.danmaku.bili",routes.get(1).uriPackage);assertEquals("android.settings.APPLICATION_DETAILS_SETTINGS",routes.get(1).action);assertEquals("android.settings.SETTINGS",routes.get(2).action);
 }
 @Test public void perAppPermissionsAndSpecialAccessUseItsPackageUri(){
  for(String page:new String[]{"app_info","app_overlay","app_write_settings","app_battery"})assertEquals("com.tencent.mm",PhoneSettingsNavigation.destinations(page,"com.tencent.mm").get(0).uriPackage);
  assertTrue(AppAlias.self("桌宠"));assertTrue(AppAlias.self("你自己"));assertFalse(AppAlias.self("B站"));
 }
 @Test public void globalNotificationsAndOtherPagesContainNoImplicitAppTarget(){
  for(String key:new String[]{"notifications","overlay","wifi","display","accessibility","notification_access","default_apps","datetime","storage","battery_optimization"})for(PhoneSettingsNavigation.Destination route:PhoneSettingsNavigation.destinations(key,"")){assertEquals("",route.uriPackage);assertEquals("",route.extraPackage);}
  assertEquals("android.settings.ALL_APPS_NOTIFICATION_SETTINGS",PhoneSettingsNavigation.destinations("notifications","").get(0).action);
 }
 @Test public void oemDependentPagesHaveAnExplicitParentFallback(){
  assertEquals("android.settings.WIRELESS_SETTINGS",PhoneSettingsNavigation.destinations("hotspot","").get(1).action);
  assertEquals("android.settings.APPLICATION_DETAILS_SETTINGS",PhoneSettingsNavigation.destinations("app_battery","com.tencent.mm").get(1).action);
 }
 @Test public void unknownPagesAndMissingOrInjectedPackageNeverProduceIntents(){
  for(String page:new String[]{"arbitrary","app_arbitrary","app_notifications"})try{PhoneSettingsNavigation.destinations(page,"");fail(page);}catch(IllegalArgumentException expected){}
  for(String pkg:new String[]{"","package:com.example.app","com.example.app/path","com.example.app?x=y"})try{PhoneSettingsNavigation.destinations("app_info",pkg);fail(pkg);}catch(IllegalArgumentException expected){}
 }
}

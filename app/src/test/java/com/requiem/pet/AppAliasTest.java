package com.requiem.pet;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class AppAliasTest {
 private AppAlias.Entry app(String label,String pkg){return new AppAlias.Entry(label,pkg);}
 @Test public void bStationAliasesResolveTheInstalledOfficialAppEvenWhenLabelDiffers(){
  List<AppAlias.Entry> installed=Arrays.asList(app("bilibili","tv.danmaku.bili"),app("微信","com.tencent.mm"));
  for(String q:new String[]{"B站","b站","Ｂ站","b 站","BILIBILI","哔哩哔哩","小破站"})assertEquals(q,"tv.danmaku.bili",AppAlias.matches(installed,q).get(0).packageName);
  assertEquals(1,AppAlias.matches(Arrays.asList(app("哔哩哔哩HD","tv.danmaku.bilibilihd")),"B站").size());
 }
 @Test public void sameAliasResolvesAcrossLaunchCloseAndAppSettingsCommands(){
  List<AppAlias.Entry> installed=Arrays.asList(app("bilibili","tv.danmaku.bili"));
  for(String q:new String[]{"打开B站","把B站关掉","打开B站的通知设置","打开B站的相机权限设置"}){
   PhoneCommand command=PhoneCommand.parse(q);String target=command.appName.isEmpty()?command.argument:command.appName;
   assertEquals(q,"tv.danmaku.bili",AppAlias.matches(installed,target).get(0).packageName);
  }
 }
 @Test public void aliasesNeverLaunchAnUninstalledOrSubstringApp(){
  List<AppAlias.Entry> installed=Arrays.asList(app("微信读书","com.tencent.weread"),app("B站视频下载工具","com.example.downloader"));
  assertTrue(AppAlias.matches(installed,"微信").isEmpty());assertTrue(AppAlias.matches(installed,"B站").isEmpty());assertTrue(AppAlias.matches(installed,"").isEmpty());
 }
 @Test public void multipleEditionsRemainAmbiguousAndExactPackageCanSelectOne(){
  List<AppAlias.Entry> installed=Arrays.asList(app("bilibili","tv.danmaku.bili"),app("哔哩哔哩HD","tv.danmaku.bilibilihd"));
  assertEquals(2,AppAlias.matches(installed,"B站").size());assertEquals(1,AppAlias.matches(installed,"tv.danmaku.bili").size());
 }
 @Test public void duplicateLabelsRemainAmbiguousAndDuplicateActivitiesAreDeduplicated(){
  List<AppAlias.Entry> installed=Arrays.asList(app("浏览器","com.example.one"),app("浏览器","com.example.two"),app("浏览器","com.example.two"));
  assertEquals(2,AppAlias.matches(installed,"浏览器").size());
 }
 @Test public void commonEnglishAndChineseNamesShareOnlyTheirOwnAppGroup(){
  List<AppAlias.Entry> installed=Arrays.asList(app("WeChat","com.tencent.mm"),app("山姆会员商店","cn.samsclub.app"),app("美团外卖","com.sankuai.meituan.takeoutnew"));
  assertEquals("com.tencent.mm",AppAlias.matches(installed,"微信").get(0).packageName);assertEquals("cn.samsclub.app",AppAlias.matches(installed,"山姆").get(0).packageName);
  assertTrue(AppAlias.matches(installed,"美团").isEmpty());assertEquals(1,AppAlias.matches(installed,"美团外卖").size());
 }
}

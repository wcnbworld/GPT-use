package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class CommonDeviceCommandTest {
 @Test public void torchRequestsAreLocalAndQuestionsNeverSwitchTheLight(){for(String q:new String[]{"打开手电筒","开启手机手电筒","关闭手电筒","关掉闪光灯"})assertEquals(q,"torch",PhoneCommand.parse(q).kind);for(String q:new String[]{"手电筒怎么开","不要打开手电筒","如果打开手电筒"})assertEquals(q,LocalCommand.Kind.CHAT,LocalCommand.classify(q));}
 @Test public void screenOrientationCommandsAreDirectAndUnambiguous(){for(String q:new String[]{"开启自动旋转","关闭屏幕自动旋转","锁定屏幕方向","把屏幕方向锁定","取消方向锁定","关闭旋转锁定","锁定横屏","把屏幕设为竖屏"}){assertEquals(q,LocalCommand.Kind.PHONE,LocalCommand.classify(q));assertEquals(q,"rotation",PhoneCommand.parse(q).kind);}}
 @Test public void phoneAndTabletNaturalOrientationsAreBothHandled(){assertEquals(0,RotationCommand.target("portrait",1,2400,1080));assertEquals(1,RotationCommand.target("landscape",0,1080,2400));assertEquals(3,RotationCommand.target("landscape",3,2400,1080));assertEquals(1,RotationCommand.target("portrait",0,2400,1600));assertEquals(0,RotationCommand.target("landscape",1,1600,2400));assertEquals(2,RotationCommand.target("lock",2,1080,2400));}
 @Test public void restrictedNetworkTogglesOpenSettingsInsteadOfClosingAnApp(){for(String q:new String[]{"把WiFi关掉","把蓝牙打开","开启Wi-Fi","关闭蓝牙","把热点打开"})assertEquals(q,"settings",PhoneCommand.parse(q).kind);}
 @Test public void closingAppsKeepsTheExistingSafeTaskRemoval(){assertEquals("remove_task",PhoneCommand.parse("关闭当前APP").kind);assertEquals("",PhoneCommand.parse("把这个app关掉").argument);assertEquals("B站",PhoneCommand.parse("关掉B站").argument);}
}

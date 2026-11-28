package com.requiem.pet;
import org.junit.Test;
import static org.junit.Assert.*;
public class PhotoQueryTest {
 @Test public void chineseCatCommand(){PhotoQuery q=PhotoQuery.parse("帮我找有猫的照片");assertTrue(q.supported);assertEquals("Cat",q.label);}
 @Test public void aliases(){assertEquals("Cat",PhotoQuery.parse("找一下猫咪的图片").label);assertEquals("Dog",PhotoQuery.parse("请找狗狗的照片").label);assertEquals("Bird",PhotoQuery.parse("在相册里找小鸟的照片").label);assertEquals("Flower",PhotoQuery.parse("找花的图片").label);assertEquals("Car",PhotoQuery.parse("搜索汽车照片").label);}
 @Test public void englishCategory(){assertEquals("Cat",PhotoQuery.parse("找cats的照片").label);}
 @Test public void unsupportedConditionsAreNotSilentlyDropped(){for(String s:new String[]{"找上个月有猫的照片","找黑猫的照片","找不是猫的照片","找猫和狗的照片","找沙发上睡觉的猫的照片","找风景照片"})assertFalse(s,PhotoQuery.parse(s).supported);}
 @Test public void normalConversationDoesNotSearch(){for(String s:new String[]{"你好","我刚才找猫的照片了","如何找有猫的照片","找照片怎么实现","不要找有猫的照片","找猫的照片并上传","找猫的照片并删除","我想养猫","找一个故事","看看这张照片里有什么","看一下身份证上的文字"})assertNull(s,PhotoQuery.parse(s));}
 @Test public void conversationalCommands(){for(String s:new String[]{"帮我找一下相册里的猫照片","我想看看有猫的照片","能不能帮我找猫的照片","相册里有没有猫的照片吗","找猫的照片给我看看","帮我把相册里的猫照片找出来","有猫的照片在哪里"}){PhotoQuery q=PhotoQuery.parse(s);assertNotNull(s,q);assertEquals(s,"Cat",q.label);}}
 @Test public void portraitAndId(){for(String s:new String[]{"帮我找人像照片","我想看看自拍","查找合照"})assertEquals(s,PhotoQuery.PORTRAIT,PhotoQuery.parse(s).label);for(String s:new String[]{"找身份证照片","帮我看看身份证","相册里有没有身份证","身份证在哪"})assertEquals(s,PhotoQuery.ID_CARD,PhotoQuery.parse(s).label);}
 @Test public void unsupportedOwnerAndDateAreNotDropped(){assertFalse(PhotoQuery.parse("找我的身份证照片").supported);assertFalse(PhotoQuery.parse("找昨天的人像照片").supported);}
 @Test(timeout=1000) public void longPoliteTextDoesNotBacktrack(){assertNull(PhotoQuery.parse("能帮我".repeat(300)));}
 @Test public void nullAndEmpty(){assertNull(PhotoQuery.parse(null));assertNull(PhotoQuery.parse(""));}
 @Test public void scoreRequiresExactLabel(){assertEquals(0f,PhotoQuery.score("Cat","Pet",0.99f),0);assertEquals(0f,PhotoQuery.score("Cat","Dog",0.99f),0);assertEquals(0.85f,PhotoQuery.score("Cat","cat",0.85f),0);}
 @Test public void scoreRejectsUncertainAndInvalid(){assertEquals(0f,PhotoQuery.score("Cat","Cat",0.59f),0);assertEquals(0f,PhotoQuery.score("Cat","Cat",Float.NaN),0);assertEquals(0f,PhotoQuery.score("Cat","Cat",Float.POSITIVE_INFINITY),0);}
}

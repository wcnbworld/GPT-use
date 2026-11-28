package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;
public class WidgetModelTest {
 @Test public void shortcutsOnlyOpenKnownPages(){for(String p:new String[]{"chat","notes","clock","home"})assertEquals(p,WidgetModel.page(p));assertEquals("home",WidgetModel.page("settings');alert(1)"));assertEquals("home",WidgetModel.page(null));}
 @Test public void nameIsCustomOrMigratedDefault(){assertEquals("小绿",WidgetModel.name(" 小绿 "));assertEquals("桌宠",WidgetModel.name("安魂曲"));assertEquals("桌宠",WidgetModel.name(null));}
 @Test public void representativeFrameProbesIncludeLaterFramesWhenBeginningIsTransparent(){assertArrayEquals(new int[]{0,1,2,3,4,5,6,7,42,83},WidgetModel.previewIndices(84));assertArrayEquals(new int[]{0},WidgetModel.previewIndices(1));assertArrayEquals(new int[]{},WidgetModel.previewIndices(0));}
 @Test public void registrationFailuresAreDistinguishedFromLauncherPinLimit(){assertTrue(WidgetModel.supportStatus(false,false,true,true,true).contains("未提供"));assertTrue(WidgetModel.supportStatus(true,true,true,false,true).contains("外部存储"));assertTrue(WidgetModel.supportStatus(true,false,false,false,true).contains("未启用"));assertTrue(WidgetModel.supportStatus(true,false,true,false,true).contains("尚未识别"));assertTrue(WidgetModel.supportStatus(true,false,true,true,false).contains("不支持直接添加"));assertTrue(WidgetModel.supportStatus(true,false,true,true,true).contains("支持直接添加"));}
 @Test public void messagePreviewFitsResizingAndLargeSystemFonts(){assertEquals(3,WidgetModel.messageLines(140,1));assertEquals(8,WidgetModel.messageLines(220,1));assertEquals(1,WidgetModel.messageLines(140,2));assertEquals(1,WidgetModel.messageLines(0,1));assertEquals(16,WidgetModel.messageLines(1000,1));}
}

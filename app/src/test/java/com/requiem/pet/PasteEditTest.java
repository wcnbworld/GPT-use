package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;
public class PasteEditTest {
 private String apply(String value,int a,int b,String added,int max){PasteEdit e=PasteEdit.prepare(value.length(),a,b,added,max);return value.substring(0,e.start)+e.text+value.substring(e.end);}
 @Test public void insertAtCursorWithoutReplacingOtherText(){assertEquals("早上好呀",apply("早呀",1,1,"上好",2000));}
 @Test public void replacesSelectionInEitherDirection(){assertEquals("abXYef",apply("abcdef",2,4,"XY",2000));assertEquals("abXYef",apply("abcdef",4,2,"XY",2000));}
 @Test public void missingSelectionAppends(){assertEquals("原文新内容",apply("原文",-1,-1,"新内容",2000));}
 @Test public void selectedLengthIsAvailableCapacity(){assertEquals("123456",apply("123456",1,6,"23456",6));}
 @Test public void oversizedPasteIsRejectedWithoutTruncation(){try{PasteEdit.prepare(1999,1999,1999,"😀",2000);fail();}catch(IllegalArgumentException expected){assertTrue(expected.getMessage().contains("原内容未改动"));}}
 @Test public void keepsEmojiAndMultilineText(){assertEquals("问😀\nhello",apply("问",1,1,"😀\nhello",2000));}
 @Test public void emptyClipboardNeverDeletesSelection(){for(String text:new String[]{null,""})try{PasteEdit.prepare(5,0,5,text,2000);fail();}catch(IllegalArgumentException expected){assertTrue(expected.getMessage().contains("没有"));}}
 @Test public void outOfBoundsSelectionIsClamped(){assertEquals("xyz",apply("old",0,999,"xyz",2000));}
}

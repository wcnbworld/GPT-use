package com.requiem.pet;
import org.junit.Test;import static org.junit.Assert.*;
public class CrashRecordTest {
 @Test public void exceptionMessagesAreNotStored(){RuntimeException error=new RuntimeException("API_KEY_secret private payment amount",new IllegalArgumentException("private conversation"));error.setStackTrace(new StackTraceElement[]{new StackTraceElement("com.requiem.pet.PetService","positionBubble","PetService.java",42)});String result=CrashRecord.describe(error).toString();assertTrue(result.contains("positionBubble"));assertTrue(result.contains("RuntimeException"));assertFalse(result.contains("API_KEY"));assertFalse(result.contains("private conversation"));assertFalse(result.contains("payment amount"));}
 @Test public void outputIsBounded(){RuntimeException error=new RuntimeException();StackTraceElement[] frames=new StackTraceElement[100];java.util.Arrays.fill(frames,new StackTraceElement("Code","method","Code.java",1));error.setStackTrace(frames);assertEquals(12,CrashRecord.describe(error).optJSONArray("causes").optJSONObject(0).optJSONArray("frames").length());}
}
